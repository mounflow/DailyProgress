package com.dailyprogress.app.ui.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ArtifactEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    /** 读写数据库是真的 IO：放一轮出来、等一小会儿真实时间，来回几轮 */
    private suspend fun <T> TestScope.until(flow: StateFlow<T>, ready: (T) -> Boolean): T {
        repeat(50) {
            advanceUntilIdle()
            flow.value.let { if (ready(it)) return it }
            withContext(Dispatchers.Default) { delay(100) }
        }
        throw AssertionError("等不到要的样子，现在是：${flow.value}")
    }

    private suspend fun artifact(
        title: String = "输入框的取舍",
        content: String = "成果正文",
        sources: List<Long> = listOf(5L, 3L),
        at: Instant = Instant.parse("2026-12-20T09:00:00Z"),
    ): Long {
        // 成果的 conversation_id 是指向对话的外键：先建一个对话
        val conversation = container.conversationRepository.create(
            Conversation(kind = ConversationKind.ORGANIZE, title = "输入框的取舍", createdAt = at, updatedAt = at),
        )
        return container.artifactRepository.save(
            Artifact(
                title = title, content = content, type = ArtifactType.PROBLEM_ANALYSIS, sourceEntryIds = sources,
                sourceStart = LocalDate.of(2026, 12, 14), sourceEnd = LocalDate.of(2026, 12, 20), conversationId = conversation, createdAt = at, updatedAt = at,
            ),
        )
    }

    private fun vm(id: Long) = ArtifactEditorViewModel(id, container.artifactRepository, clock)

    @Test fun `title and content are loaded and can be changed`() = runTest(main.dispatcher) {
        val id = artifact()
        val vm = vm(id)
        assertTrue(vm.uiState.value.loading)
        val opened = until(vm.uiState) { !it.loading }
        assertFalse(opened.notFound)
        assertEquals("输入框的取舍", opened.title)
        assertEquals("成果正文", opened.content)
        assertFalse(opened.changed)
        assertFalse(opened.done)
        vm.onTitleChange("新的标题")
        assertTrue(vm.uiState.value.changed)
        vm.onContentChange("新的正文")
        assertEquals("新的标题", vm.uiState.value.title)
        assertEquals("新的正文", vm.uiState.value.content)
        // 改回原样就不算改过
        vm.onTitleChange("输入框的取舍")
        vm.onContentChange("成果正文")
        assertFalse(vm.uiState.value.changed)
        // 标题最多 100 个字
        vm.onTitleChange("字".repeat(120))
        assertEquals(100, vm.uiState.value.title.codePointCount(0, vm.uiState.value.title.length))
    }

    @Test fun `saving keeps the sources and the type`() = runTest(main.dispatcher) {
        val id = artifact(sources = listOf(5L, 3L))
        val before = container.artifactRepository.get(id)!!
        val vm = vm(id)
        until(vm.uiState) { !it.loading }
        clock.advance(Duration.ofMinutes(5))
        // 标题首尾的空白由仓库去掉
        vm.onTitleChange("  新标题  ")
        vm.onContentChange("# 新正文")
        vm.save()
        val state = until(vm.uiState) { it.done }
        assertTrue(state.saved)
        assertFalse(state.notFound)
        assertFalse(state.confirmLeave)
        val after = container.artifactRepository.get(id)!!
        assertEquals("新标题", after.title)
        assertEquals("# 新正文", after.content)
        assertEquals(before.type, after.type)
        assertEquals(before.sourceEntryIds, after.sourceEntryIds)
        assertEquals(before.sourceStart, after.sourceStart)
        assertEquals(before.sourceEnd, after.sourceEnd)
        assertEquals(before.conversationId, after.conversationId)
        assertEquals(before.createdAt, after.createdAt)
        assertEquals("更新时间跟着改", clock.instant(), after.updatedAt)
    }

    @Test fun `a blank title is not saved`() = runTest(main.dispatcher) {
        val id = artifact()
        val vm = vm(id)
        until(vm.uiState) { !it.loading }
        vm.onContentChange("只改了正文")
        vm.onTitleChange("   ")
        vm.save()
        // 给它几轮真实的时间：什么都没发生
        repeat(4) {
            advanceUntilIdle()
            runCurrent()
            withContext(Dispatchers.Default) { delay(100) }
        }
        val state = vm.uiState.value
        assertFalse(state.done)
        assertFalse(state.saved)
        val after = container.artifactRepository.get(id)!!
        assertEquals("输入框的取舍", after.title)
        assertEquals("成果正文", after.content)
        assertEquals("没碰更新时间", clock.instant(), after.updatedAt)                 // 存进库的时候就是这一刻
    }

    @Test fun `leaving with changes asks first`() = runTest(main.dispatcher) {
        val id = artifact()
        // 没改过：直接关
        val untouched = vm(id)
        until(untouched.uiState) { !it.loading }
        untouched.onBack()
        assertTrue(untouched.uiState.value.done)
        assertFalse(untouched.uiState.value.confirmLeave)
        // 改过：先问一句
        val edited = vm(id)
        until(edited.uiState) { !it.loading }
        edited.onContentChange("改了一点")
        edited.onBack()
        assertTrue(edited.uiState.value.confirmLeave)
        assertFalse(edited.uiState.value.done)
        // “继续编辑”：留着字，接着改
        edited.cancelLeave()
        assertFalse(edited.uiState.value.confirmLeave)
        assertFalse(edited.uiState.value.done)
        assertEquals("改了一点", edited.uiState.value.content)
        // 再返回、确认“放弃”：关掉页面，一个字也没存
        edited.onBack()
        edited.confirmLeave()
        assertTrue(edited.uiState.value.done)
        assertFalse(edited.uiState.value.confirmLeave)
        assertEquals("成果正文", container.artifactRepository.get(id)!!.content)
    }

    @Test fun `an artifact that is not there any more closes the page`() = runTest(main.dispatcher) {
        val id = artifact()
        container.artifactRepository.moveToTrash(id)
        val vm = vm(id)
        val state = until(vm.uiState) { it.done }
        assertTrue("进了回收站的和删掉的一样", state.notFound)
        assertFalse(state.loading)
        // 打开以后才被删掉：存不进去，关掉页面
        val alive = artifact(title = "另一个")
        val vm2 = vm(alive)
        until(vm2.uiState) { !it.loading }
        container.artifactRepository.moveToTrash(alive)
        vm2.onTitleChange("想改")
        vm2.save()
        val gone = until(vm2.uiState) { it.done }
        assertTrue(gone.notFound)
        assertFalse(gone.saved)
        assertEquals("另一个", container.artifactRepository.get(alive)!!.title)
    }
}
