package com.dailyprogress.app.ui.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.FindRelated
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class RelatedViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun save(title: String?, content: String, category: String? = null, tags: List<String> = emptyList()): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, category = category, tags = tags, createdAt = now, updatedAt = now))
    }

    private fun vm(id: Long) = RelatedViewModel(id, FindRelated(container.workspaceRepository, main.dispatcher))

    @Test fun `candidates come from the local match without the entry itself`() = runTest(main.dispatcher) {
        val current = save("C语言笔记", "malloc 和 free 的用法", category = "技术", tags = listOf("C语言"))
        val friend = save("内存泄漏", "free 之后别再用", category = "技术", tags = listOf("C语言"))
        save("周末爬山", "天气很好")
        val gone = save("回收站里的", "malloc free", tags = listOf("C语言"))
        container.workspaceRepository.moveToTrash(gone)
        val vm = vm(current)
        assertTrue(vm.uiState.value.loading)
        assertNull(vm.uiState.value.result)
        advanceUntilIdle()
        val result = vm.uiState.value.result!!
        assertFalse(vm.uiState.value.loading)
        assertEquals(current, result.current.id)
        assertEquals(listOf(friend), result.candidates.map { it.entry.id })
        assertEquals(listOf("C语言"), result.candidates.single().hits.tags)
        assertEquals("技术", result.candidates.single().hits.category)
        // 一条都没先替用户勾上
        assertTrue(vm.uiState.value.checked.isEmpty())
    }

    @Test fun `candidates are at most eight and the best come first`() = runTest(main.dispatcher) {
        // 当前这条有“C语言”“内存”两个标签：同时有这两个标签的那条分最高
        val current = save("C语言笔记", "malloc free", tags = listOf("C语言", "内存"))
        val best = save("最相关", "malloc free", tags = listOf("C语言", "内存"))
        val rest = (1..10).map { save("相关 $it", "malloc free", tags = listOf("C语言")) }
        val vm = vm(current)
        advanceUntilIdle()
        val ids = vm.uiState.value.result!!.candidates.map { it.entry.id }
        assertEquals(8, ids.size)
        assertEquals(best, ids.first())
        assertTrue(ids.drop(1).all { it in rest })           // 其余的按分数、新旧排，凑满 8 条
    }

    @Test fun `at most four can be checked`() = runTest(main.dispatcher) {
        val current = save("C语言笔记", "malloc", tags = listOf("C语言"))
        val ids = (1..6).map { save("相关 $it", "free", tags = listOf("C语言")) }
        val vm = vm(current)
        advanceUntilIdle()
        ids.take(4).forEach(vm::toggle)
        assertEquals(ids.take(4).toSet(), vm.uiState.value.checked)
        assertTrue(vm.uiState.value.full)
        vm.toggle(ids[4])                                   // 勾满了，第五个勾不上
        assertEquals(ids.take(4).toSet(), vm.uiState.value.checked)
        vm.toggle(ids[0])                                   // 取消一个
        assertEquals(ids.take(4).drop(1).toSet(), vm.uiState.value.checked)
        vm.toggle(ids[4])
        assertEquals((ids.take(4).drop(1) + ids[4]).toSet(), vm.uiState.value.checked)
        vm.toggle(999L)                                     // 不在候选里的勾不上
        vm.toggle(current)
        assertFalse(999L in vm.uiState.value.checked)
        assertFalse(current in vm.uiState.value.checked)
    }

    @Test fun `an entry that is gone finds nothing`() = runTest(main.dispatcher) {
        val id = save("C语言笔记", "malloc", tags = listOf("C语言"))
        container.workspaceRepository.moveToTrash(id)
        for (gone in listOf(id, 99L)) {
            val vm = vm(gone)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.loading)
            assertNull(vm.uiState.value.result)
        }
    }
}
