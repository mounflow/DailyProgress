package com.dailyprogress.app.ui.settings

import com.dailyprogress.app.data.export.BackupCodec
import com.dailyprogress.app.data.export.BackupStoreImpl
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.BackupStore
import com.dailyprogress.app.domain.usecase.settings.BackupUseCases
import com.dailyprogress.app.domain.usecase.workspace.ExportWorkspace
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class DataViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer
    private lateinit var store: BackupStore

    @Before fun setUp() {
        container = createTestContainer(clock)
        store = BackupStoreImpl(container.database, clock)
    }
    @After fun tearDown() { container.close() }

    private fun vm(backing: BackupStore = store) =
        DataViewModel(BackupUseCases(backing, BackupCodec), ExportWorkspace(container.workspaceRepository, container.artifactRepository))

    private suspend fun seedEntry(title: String): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = "正文", tags = listOf("a"), createdAt = now, updatedAt = now))
    }

    private suspend fun titles(): List<String> = container.workspaceRepository.observeEntries().first().map { it.title!! }

    @Test fun `export writes a json file to the stream`() = runTest(main.dispatcher) {
        seedEntry("C语言笔记")
        val out = ByteArrayOutputStream()
        vm().exportJsonTo(out)
        val text = out.toString("UTF-8")
        assertTrue(text.trimStart().startsWith("{"))
        assertTrue(text.contains("\"app\": \"DailyProgress\""))
        assertTrue(text.contains("\"schemaVersion\": 1"))
        assertEquals(listOf("C语言笔记"), BackupCodec.decode(text)!!.entries.map { it.title })
        assertNull(vm().uiState.value.message)                                  // 导出本身不弹提示，写完文件才算
    }

    @Test fun `exporting markdown writes a zip with one file per entry`() = runTest(main.dispatcher) {
        val first = seedEntry("C语言笔记")
        seedEntry("周末爬山")
        val now = clock.instant()
        container.artifactRepository.save(
            com.dailyprogress.app.domain.model.Artifact(title = "输入框的取舍", content = "# 正文", type = com.dailyprogress.app.domain.model.ArtifactType.TECH_NOTE, sourceEntryIds = listOf(first), createdAt = now, updatedAt = now),
        )
        val out = ByteArrayOutputStream()
        vm().exportMarkdownTo(out)
        val files = LinkedHashMap<String, String>()
        java.util.zip.ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                files[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        assertEquals(2, files.size)
        assertEquals("周末爬山", files["${clock.instant().atZone(java.time.ZoneId.systemDefault()).toLocalDate()} 周末爬山.md"]!!.lines().first().removePrefix("# "))
        assertTrue(files.values.first { "C语言笔记" in it }.contains("# C语言笔记"))
        assertTrue(files.values.first { "C语言笔记" in it }.contains("## 技术笔记：输入框的取舍"))
    }

    @Test fun `a good file imports and says so`() = runTest(main.dispatcher) {
        val old = listOf(seedEntry("旧一"), seedEntry("旧二"))
        val out = ByteArrayOutputStream()
        vm().exportJsonTo(out)
        container.workspaceRepository.destroyAllTrash()
        listOf(old).flatten().forEach { container.workspaceRepository.destroy(it) }
        seedEntry("后来加的")

        val vm = vm()
        vm.importFrom { ByteArrayInputStream(out.toByteArray()) }
        assertEquals(DataMessage.IMPORTED, vm.uiState.first { it.message != null }.message)
        assertEquals(listOf("旧二", "旧一"), titles())                      // 列表是新的在前
        assertFalse(vm.uiState.value.busy)
    }

    @Test fun `an unrecognised file says so and changes nothing`() = runTest(main.dispatcher) {
        seedEntry("还在的")
        val vm = vm()
        vm.importFrom { ByteArrayInputStream("这不是备份".toByteArray()) }
        assertEquals(DataMessage.UNRECOGNISED, vm.uiState.first { it.message != null }.message)
        assertEquals(listOf("还在的"), titles())
    }

    @Test fun `a file with a broken schema version is unrecognised`() = runTest(main.dispatcher) {
        seedEntry("还在的")
        val vm = vm()
        vm.importFrom { ByteArrayInputStream("""{"app":"DailyProgress","schemaVersion":2,"exportedAt":"x"}""".toByteArray()) }
        assertEquals(DataMessage.UNRECOGNISED, vm.uiState.first { it.message != null }.message)
        assertEquals(listOf("还在的"), titles())
    }

    @Test fun `a failed import says to retry`() = runTest(main.dispatcher) {
        seedEntry("还在的")
        val out = ByteArrayOutputStream()
        vm().exportJsonTo(out)
        val failing = object : BackupStore by store {
            override suspend fun replaceAll(data: com.dailyprogress.app.model.BackupData) = throw IOException("磁盘满了")
        }
        val vm = vm(failing)
        vm.importFrom { ByteArrayInputStream(out.toByteArray()) }
        assertEquals(DataMessage.IMPORT_FAILED, vm.uiState.first { it.message != null }.message)
        assertEquals(listOf("还在的"), titles())
    }

    @Test fun `a file that cannot be opened says to retry`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.importFrom { null }
        assertEquals(DataMessage.IMPORT_FAILED, vm.uiState.first { it.message != null }.message)
    }

    @Test fun `import asks first and cancelling does nothing`() = runTest(main.dispatcher) {
        val vm = vm()
        assertFalse(vm.uiState.value.confirmImport)
        vm.requestImport()
        assertTrue(vm.uiState.value.confirmImport)
        vm.cancelImport()
        assertFalse(vm.uiState.value.confirmImport)
        assertNull(vm.uiState.value.message)
    }

    @Test fun `the import question goes away once the import starts`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.requestImport()
        vm.importFrom { ByteArrayInputStream("{".toByteArray()) }
        assertFalse(vm.uiState.value.confirmImport)
    }

    @Test fun `exported says so and the message can be dismissed`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.exported()
        assertEquals(DataMessage.EXPORTED, vm.uiState.value.message)
        vm.messageShown()
        assertNull(vm.uiState.value.message)
    }
}
