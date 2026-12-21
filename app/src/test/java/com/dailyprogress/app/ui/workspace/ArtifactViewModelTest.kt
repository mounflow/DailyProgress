package com.dailyprogress.app.ui.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.ObserveArtifactDetail
import com.dailyprogress.app.domain.workspace.WorkspaceMarkdown
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class ArtifactViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun entry(title: String?, content: String): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, createdAt = now, updatedAt = now))
    }

    private suspend fun artifact(title: String, sources: List<Long>): Long {
        val now = clock.instant()
        return container.artifactRepository.save(Artifact(title = title, content = "成果正文", type = ArtifactType.TECH_NOTE, sourceEntryIds = sources, createdAt = now, updatedAt = now))
    }

    private fun vm(id: Long) = ArtifactViewModel(id, ObserveArtifactDetail(container.artifactRepository, container.workspaceRepository), container.artifactRepository, clock)

    @Test fun `sources resolve to their current titles`() = runTest(main.dispatcher) {
        val first = entry("原标题", "正文")
        val second = entry(null, "第一行是名字\n第二行")
        val id = artifact("成果", listOf(first, second, 99))
        val vm = vm(id)
        assertTrue(vm.uiState.value.loading)
        assertNull(vm.uiState.value.detail)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.loading)
        assertEquals("成果", vm.uiState.value.detail!!.artifact.title)
        // 没有标题的记录用正文的第一行当名字；彻底删了的记录是 null
        assertEquals(listOf(first to "原标题", second to "第一行是名字", 99L to null), vm.uiState.value.detail!!.sources)

        container.workspaceRepository.save(container.workspaceRepository.get(first)!!.copy(title = "改过的标题"))   // 来源改了名字，跟着变
        advanceUntilIdle()
        assertEquals(first to "改过的标题", vm.uiState.value.detail!!.sources[0])

        container.workspaceRepository.destroy(second)
        advanceUntilIdle()
        assertNull(vm.uiState.value.detail!!.sources[1].second)

        container.workspaceRepository.moveToTrash(first)                                                      // 进了回收站的也打不开，当没有
        advanceUntilIdle()
        assertNull(vm.uiState.value.detail!!.sources[0].second)
    }

    @Test fun `delete moves the artifact to the trash and closes the page`() = runTest(main.dispatcher) {
        val id = artifact("成果", emptyList())
        val vm = vm(id)
        advanceUntilIdle()
        vm.requestDelete()
        assertTrue(vm.uiState.value.confirmDelete)
        vm.cancelDelete()
        assertFalse(vm.uiState.value.confirmDelete)
        assertEquals(1, container.artifactRepository.observeArtifacts().first().size)

        vm.requestDelete()
        vm.delete()
        assertFalse(vm.uiState.value.confirmDelete)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.done)
        assertTrue(container.artifactRepository.observeArtifacts().first().isEmpty())
        assertEquals("成果", container.artifactRepository.observeTrash().first().single().title)
    }

    @Test fun `export writes the artifact file`() = runTest(main.dispatcher) {
        val id = artifact("成果", emptyList())
        val vm = vm(id)
        advanceUntilIdle()
        val out = ByteArrayOutputStream()
        vm.exportTo(out)
        assertEquals(WorkspaceMarkdown.artifact(vm.uiState.value.detail!!.artifact), out.toString("UTF-8"))
    }

    @Test fun `an artifact that is not there says so`() = runTest(main.dispatcher) {
        for (gone in listOf(artifact("成果", emptyList()).also { container.artifactRepository.moveToTrash(it) }, 99L)) {
            val vm = vm(gone)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.loading)
            assertNull(vm.uiState.value.detail)
            assertFalse(vm.uiState.value.done)
            assertFalse("没有东西可写", vm.exportTo(ByteArrayOutputStream()))
        }
    }
}
