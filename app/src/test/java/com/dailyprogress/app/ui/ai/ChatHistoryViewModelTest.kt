package com.dailyprogress.app.ui.ai

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatHistoryViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-22T08:00:00Z"))
    private lateinit var container: AppContainer

    @After fun tearDown() { container.close() }

    /** 和 ChatViewModelTest 一样：读库是真的 IO，放一轮出来、等一小会儿真实时间，来回几轮 */
    private suspend fun <T> TestScope.until(flow: StateFlow<T>, ready: (T) -> Boolean): T {
        repeat(50) {
            advanceUntilIdle()
            flow.value.let { if (ready(it)) return it }
            withContext(Dispatchers.Default) { delay(100) }
        }
        throw AssertionError("等不到要的样子，现在是：${flow.value}")
    }

    /** 在 [at] 建一个对话，写进去 [messages] 条消息（消息的时间和它一样，所以它的更新时间就是这个时间） */
    private suspend fun talk(kind: ConversationKind, title: String, at: String, messages: Int = 0): Long {
        val time = Instant.parse(at)
        val id = container.conversationRepository.create(Conversation(kind = kind, title = title, createdAt = time, updatedAt = time))
        repeat(messages) { index ->
            container.conversationRepository.append(
                ChatMessage(conversationId = id, role = if (index % 2 == 0) MessageRole.USER else MessageRole.ASSISTANT, content = "第 ${index + 1} 句", createdAt = time),
            )
        }
        return id
    }

    private fun vm() = ChatHistoryViewModel(container.conversationRepository, clock)

    @Test fun `conversations are listed newest first with message counts`() = runTest(main.dispatcher) {
        container = createAiContainer(clock)
        val old = talk(ConversationKind.DAILY_REVIEW, "12月19日 复盘", "2025-12-19T21:04:00Z", messages = 2)
        val discussed = talk(ConversationKind.ENTRY_DISCUSSION, "C语言笔记", "2026-12-21T13:04:00Z", messages = 6)
        val coach = talk(ConversationKind.COACH, "教练", "2026-12-20T09:05:00Z", messages = 1)
        val state = until(vm().uiState) { it.loaded }
        assertTrue(state.loaded)
        assertEquals("最后更新的在前", listOf(discussed, coach, old), state.rows.map { it.conversation.id })
        assertEquals(listOf("讨论：C语言笔记", "教练", "12月19日 复盘"), state.rows.map { it.title })
        // 不是同一年的带上年份
        assertEquals(listOf("12月21日 13:04", "12月20日 09:05", "2025年12月19日 21:04"), state.rows.map { it.date })
        assertEquals(listOf(6, 1, 2), state.rows.map { it.messageCount })
    }

    @Test fun `a conversation with no messages is still listed`() = runTest(main.dispatcher) {
        container = createAiContainer(clock)
        val empty = talk(ConversationKind.ORGANIZE, "C语言笔记", "2026-12-22T07:30:00Z", messages = 0)
        val state = until(vm().uiState) { it.loaded }
        val row = state.rows.single()
        assertEquals(empty, row.conversation.id)
        assertEquals("整理：C语言笔记", row.title)
        assertEquals("12月22日 07:30", row.date)
        assertEquals(0, row.messageCount)
    }

    @Test fun `a conversation that was just written to moves up`() = runTest(main.dispatcher) {
        container = createAiContainer(clock)
        val first = talk(ConversationKind.COACH, "教练", "2026-12-20T09:05:00Z", messages = 1)
        val second = talk(ConversationKind.DAILY_REVIEW, "12月21日 复盘", "2026-12-21T10:00:00Z", messages = 1)
        val vm = vm()
        assertEquals(listOf(second, first), until(vm.uiState) { it.rows.size == 2 }.rows.map { it.conversation.id })
        // 教练那个对话又来了一句：它排到前面，条数跟着变
        container.conversationRepository.append(
            ChatMessage(conversationId = first, role = MessageRole.USER, content = "再问一句", createdAt = Instant.parse("2026-12-22T07:59:00Z")),
        )
        val state = until(vm.uiState) { it.rows.first().conversation.id == first }
        assertEquals(listOf(first, second), state.rows.map { it.conversation.id })
        assertEquals(listOf(2, 1), state.rows.map { it.messageCount })
        assertEquals("12月22日 07:59", state.rows.first().date)
    }
}
