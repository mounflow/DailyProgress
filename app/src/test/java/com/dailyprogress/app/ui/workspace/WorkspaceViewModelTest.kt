package com.dailyprogress.app.ui.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.ObserveWorkspace
import com.dailyprogress.app.domain.workspace.EntryFilters
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class WorkspaceViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private val entries get() = container.workspaceRepository
    private val artifacts get() = container.artifactRepository

    private suspend fun entry(title: String, content: String, category: String? = null, tags: List<String> = emptyList()): Long {
        val at = clock.instant()
        return entries.save(WorkspaceEntry(title = title, content = content, category = category, tags = tags, createdAt = at, updatedAt = at))
    }

    private suspend fun artifact(title: String, type: ArtifactType = ArtifactType.TECH_NOTE): Long {
        val now = clock.instant()
        return artifacts.save(Artifact(title = title, content = "正文", type = type, createdAt = now, updatedAt = now))
    }

    private fun vm() = WorkspaceViewModel(ObserveWorkspace(entries, artifacts, main.dispatcher), clock, computeDispatcher = main.dispatcher)
    private val names get() = { vm: WorkspaceViewModel -> vm.uiState.value.rows.map { it.name } }

    @Test fun `without a query every entry is listed newest first`() = runTest(main.dispatcher) {
        entry("旧", "第一")
        entry("新", "第二")
        val vm = vm()
        advanceUntilIdle()
        assertEquals(listOf("新", "旧"), names(vm))
        assertEquals(2, vm.uiState.value.total)
        assertEquals(WorkspaceTab.ENTRIES, vm.uiState.value.tab)

    }

    @Test fun `the list follows a change in the database`() = runTest(main.dispatcher) {
        entry("旧", "第一")
        val vm = vm()
        advanceUntilIdle()
        val added = entry("新加的", "第二")
        advanceUntilIdle()
        assertEquals(listOf("新加的", "旧"), names(vm))
        assertEquals(2, vm.uiState.value.total)
        entries.moveToTrash(added)
        advanceUntilIdle()
        assertEquals(listOf("旧"), names(vm))
        assertEquals(1, vm.uiState.value.total)
    }

    @Test fun `searching waits 200 milliseconds`() = runTest(main.dispatcher) {
        entry("Compose 笔记", "一")
        entry("别的", "二")
        val vm = vm()
        advanceUntilIdle()
        vm.onQueryChange("compose")
        // 输入框里的字先出来（不花时间），列表还没动。
        // 这里不能用 advanceUntilIdle：它会把时间推到没有任务为止，200 毫秒的等待就过去了
        runCurrent()
        assertEquals("compose", vm.uiState.value.query)
        assertEquals(2, vm.uiState.value.rows.size)
        advanceTimeBy(100)
        runCurrent()
        assertEquals(2, vm.uiState.value.rows.size)
        advanceTimeBy(101)
        runCurrent()
        assertEquals(listOf("Compose 笔记"), names(vm))
    }

    @Test fun `clearing the search brings everything back at once`() = runTest(main.dispatcher) {
        entry("Compose 笔记", "一")
        entry("别的", "二")
        val vm = vm()
        advanceUntilIdle()
        vm.onQueryChange("compose")
        advanceTimeBy(250)
        runCurrent()
        assertEquals(1, vm.uiState.value.rows.size)
        vm.onQueryChange("")
        runCurrent()                                    // 不等 200 毫秒
        assertEquals(2, vm.uiState.value.rows.size)
    }

    @Test fun `nothing is filtered while the user keeps typing`() = runTest(main.dispatcher) {
        entry("Compose 笔记", "一")
        entry("别的", "二")
        val vm = vm()
        advanceUntilIdle()
        vm.onQueryChange("c")
        advanceTimeBy(150)
        vm.onQueryChange("co")
        advanceTimeBy(150)
        vm.onQueryChange("compose")
        advanceTimeBy(150)
        runCurrent()
        assertEquals(2, vm.uiState.value.rows.size)
        advanceTimeBy(51)
        runCurrent()
        assertEquals(listOf("Compose 笔记"), names(vm))
    }

    @Test fun `filters and clear filters work`() = runTest(main.dispatcher) {
        entry("a", "一", category = "技术")
        entry("b", "二", category = "生活")
        val vm = vm()
        advanceUntilIdle()
        assertEquals(listOf("技术", "生活"), vm.uiState.value.categories)
        vm.setFilter(EntryFilters(category = "技术"))
        advanceUntilIdle()
        assertEquals(listOf("a"), names(vm))
        assertFalse(vm.uiState.value.filters.isEmpty)
        vm.onQueryChange("不存在的词")
        advanceTimeBy(250)
        runCurrent()
        assertTrue(vm.uiState.value.rows.isEmpty())
        assertEquals(2, vm.uiState.value.total)          // 搜不到时总数还是那么多：空状态才知道该说“没有找到”
        vm.clearFilters()
        advanceUntilIdle()
        assertEquals(listOf("b", "a"), names(vm))            // 新的在前：b 是后建的
        assertEquals("", vm.uiState.value.query)
        assertTrue(vm.uiState.value.filters.isEmpty)
    }

    @Test fun `the filter sheet opens and closes`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.openFilter()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.filterOpen)
        vm.closeFilter()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.filterOpen)
    }

    @Test fun `switching tabs shows artifacts and searching them waits too`() = runTest(main.dispatcher) {
        val source = entry("a", "一")
        artifact("每日复盘", ArtifactType.DAILY_REVIEW)
        artifact("Compose 笔记")
        val vm = vm()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.artifacts.isEmpty())      // 不在当前分页上的那一页不搜
        vm.onTabChange(WorkspaceTab.ARTIFACTS)
        advanceUntilIdle()
        assertEquals(listOf("Compose 笔记", "每日复盘"), vm.uiState.value.artifacts.map { it.artifact.title })   // 新的在前
        assertTrue(vm.uiState.value.rows.isEmpty())
        vm.onQueryChange("复盘")
        advanceTimeBy(100)
        runCurrent()
        assertEquals(2, vm.uiState.value.artifacts.size)
        advanceTimeBy(101)
        runCurrent()
        assertEquals(listOf("每日复盘"), vm.uiState.value.artifacts.map { it.artifact.title })
    }

    @Test fun `the type filter keeps one type and going back to entries keeps the list`() = runTest(main.dispatcher) {
        entry("a", "一")
        artifact("每日复盘", ArtifactType.DAILY_REVIEW)
        artifact("Compose 笔记")
        val vm = vm()
        advanceUntilIdle()
        vm.onTabChange(WorkspaceTab.ARTIFACTS)
        advanceUntilIdle()
        vm.setType(ArtifactType.DAILY_REVIEW)
        advanceUntilIdle()
        assertEquals(listOf("每日复盘"), vm.uiState.value.artifacts.map { it.artifact.title })
        vm.setType(null)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.artifacts.size)
        vm.onTabChange(WorkspaceTab.ENTRIES)
        advanceUntilIdle()
        assertEquals(listOf("a"), names(vm))
        assertEquals(WorkspaceTab.ENTRIES, vm.uiState.value.tab)
    }

    @Test fun `today is taken from the clock and follows a refresh`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        assertEquals(LocalDate.of(2026, 12, 21), vm.uiState.value.today)
        clock.advance(Duration.ofDays(1))
        assertEquals(LocalDate.of(2026, 12, 21), vm.uiState.value.today)
        vm.refreshToday()
        advanceUntilIdle()
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.today)
    }

    @Test fun `nothing counts as loaded until the first data arrives`() = runTest(main.dispatcher) {
        val vm = vm()
        // 还没读到数据库：不能先把“还没有记录”亮出来
        assertFalse(vm.uiState.value.loaded)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.loaded)
    }

    @Test fun `the artifact total does not change with the type filter`() = runTest(main.dispatcher) {
        entry("a", "一")
        artifact("每日复盘", ArtifactType.DAILY_REVIEW)
        val vm = vm()
        advanceUntilIdle()
        vm.onTabChange(WorkspaceTab.ARTIFACTS)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.artifactTotal)
        vm.setType(ArtifactType.TECH_NOTE)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.artifacts.isEmpty())
        assertEquals(1, vm.uiState.value.artifactTotal)         // 成果分页才知道该说“还没有成果”还是“没有找到”
        vm.setType(null)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.artifacts.size)
    }

    @Test fun `a filter set while the sheet is open stays after the sheet closes`() = runTest(main.dispatcher) {
        entry("a", "一", category = "技术")
        entry("b", "二", category = "生活")
        val vm = vm()
        advanceUntilIdle()
        vm.openFilter()
        advanceUntilIdle()
        vm.setFilter(EntryFilters(category = "生活"))
        vm.closeFilter()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.filterOpen)
        assertEquals(listOf("b"), names(vm))
        assertEquals(EntryFilters(category = "生活"), vm.uiState.value.filters)
    }
}
