package com.dailyprogress.app.ui.ai

import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.prompt.PromptManager
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationDetail
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.ConversationRepository
import com.dailyprogress.app.domain.usecase.ai.ChatUseCases
import com.dailyprogress.app.domain.usecase.ai.ConversationStart
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.Duration
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-22T08:00:00Z"))
    private val ai = FakeAiService()
    private lateinit var container: AppContainer

    @After fun tearDown() { container.close() }

    /**
     * 等界面变成这样。读写数据库、设置文件是真的 IO，做完 IO 以后协程要回到测试的调度器上才接着走：
     * 所以是“放一轮出来、等一小会儿真实时间”，来回几轮
     */
    private suspend fun <T> TestScope.until(flow: StateFlow<T>, ready: (T) -> Boolean): T {
        repeat(50) {
            advanceUntilIdle()
            flow.value.let { if (ready(it)) return it }
            withContext(Dispatchers.Default) { delay(100) }
        }
        throw AssertionError("等不到要的样子，现在是：${flow.value}")
    }

    /**
     * 和 [until] 一样，但不停在原地等：只放出现在这一刻该做的事，不让虚拟时钟往前走
     * （提示两秒后收起这种有时限的状态，要用它才看得到）
     */
    private suspend fun <T> TestScope.untilNow(flow: StateFlow<T>, ready: (T) -> Boolean): T {
        repeat(50) {
            runCurrent()
            flow.value.let { if (ready(it)) return it }
            withContext(Dispatchers.Default) { delay(100) }
        }
        throw AssertionError("等不到要的样子，现在是：${flow.value}")
    }

    /** 确认“后来什么也没发生”：给它几轮真实的时间 */
    private suspend fun TestScope.settle() = repeat(4) {
        advanceUntilIdle()
        withContext(Dispatchers.Default) { delay(150) }
    }

    private suspend fun ready(withProvider: Boolean = true) {
        container = createAiContainer(clock, ai, withProvider)
    }

    private suspend fun entry(title: String, content: String = "正文"): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, createdAt = now, updatedAt = now))
    }

    /** 对话里的一条消息（测试里先写进库的） */
    private data class Line(val role: MessageRole, val text: String, val attachments: List<Attachment> = emptyList(), val status: MessageStatus = MessageStatus.OK)

    private fun said(text: String, vararg attachments: Attachment) = Line(MessageRole.USER, text, attachments.toList())
    private fun replied(text: String, vararg attachments: Attachment) = Line(MessageRole.ASSISTANT, text, attachments.toList())
    private fun cutOff(text: String) = Line(MessageRole.ASSISTANT, text, status = MessageStatus.INTERRUPTED)

    /** 建一次教练对话（问教练用的那种），按顺序写进这些话 */
    private suspend fun conversation(vararg lines: Line) = talk(ConversationKind.COACH, null, *lines)

    /** 建一次对话，按顺序写进这些话。第一个是它的 id，第二个是每条消息的 id */
    private suspend fun talk(kind: ConversationKind, entryId: Long?, vararg lines: Line): Pair<Long, List<Long>> {
        val now = clock.instant()
        val repo = container.conversationRepository
        val title = when (kind) {
            ConversationKind.ENTRY_DISCUSSION -> "C语言笔记"
            ConversationKind.ORGANIZE -> "C语言笔记"
            else -> "教练"
        }
        val id = repo.create(Conversation(kind = kind, title = title, entryId = entryId, createdAt = now, updatedAt = now))
        return id to lines.map { line ->
            repo.append(ChatMessage(conversationId = id, role = line.role, content = line.text, attachments = line.attachments, status = line.status, createdAt = now))
        }
    }

    private fun record(id: Long, title: String = "C语言笔记", chars: Int = 10) = Attachment("entry", id = id, title = title, chars = chars)

    private fun vm(conversationId: Long? = null, start: ConversationStart? = null) = ChatViewModel(
        conversationId, start, container.chatUseCases, container.startConversation, container.saveArtifact, container.attachmentSource, container.aiConfigRepository, clock,
    )

    private fun ask(mode: AiMode, type: String? = null) = PromptManager.firstMessage(mode, type)

    private fun contents(state: ChatUiState) = state.messages.map { it.content }

    @Test fun `the conversation and its messages are shown with a title and the number of attachments`() = runTest(main.dispatcher) {
        ready()
        val first = entry("C语言笔记", "malloc 的用法")
        val second = entry("指针", "二级指针")
        val mine = record(first, "C语言笔记", 12)
        val yours = record(second, "指针", 8)
        val (id, ids) = talk(
            ConversationKind.ENTRY_DISCUSSION, first,
            said(ask(AiMode.DISCUSS), mine), replied("这条记录讲的是 malloc。", mine, yours), said("那 free 呢？", mine, yours), replied("记得 free。", mine, yours),
        )
        val vm = vm(conversationId = id)
        val state = until(vm.uiState) { !it.loading }
        assertEquals("讨论：C语言笔记", state.title)
        assertEquals("附带的是两家不同的记录", 2, state.attachedCount)
        assertEquals(listOf("请和我讨论这条记录。", "这条记录讲的是 malloc。", "那 free 呢？", "记得 free。"), contents(state))
        // 第一句这一轮新附带的是这条记录；后面那句没有新的，就不列
        assertEquals(mapOf(ids[0] to listOf(mine)), state.added)
        assertTrue(state.canSave)
        assertTrue(state.aiConfigured)
        assertNull(state.organizeType)
        assertNull(state.error)
        assertFalse(state.regenerate)
    }

    @Test fun `an organizing conversation remembers its type and a review counts only records`() = runTest(main.dispatcher) {
        ready()
        val id = entry("C语言笔记", "malloc 的用法")
        val (organizing, _) = talk(ConversationKind.ORGANIZE, id, said(ask(AiMode.ORGANIZE, "学习总结"), record(id)), replied("总结在这里。", record(id)))
        val (review, _) = talk(
            ConversationKind.DAILY_REVIEW, null,
            said(ask(AiMode.DAILY_REVIEW), Attachment("dayStats", date = "2026-12-22", title = "今天的执行统计", chars = 300)),
        )
        val organized = until(vm(conversationId = organizing).uiState) { !it.loading }
        assertEquals("整理：C语言笔记", organized.title)
        assertEquals(ArtifactType.LEARNING_SUMMARY, organized.organizeType)
        assertEquals(1, organized.attachedCount)
        val reviewed = until(vm(conversationId = review).uiState) { !it.loading }
        assertEquals("教练", reviewed.title)
        assertEquals("执行统计不算记录", 0, reviewed.attachedCount)
        assertEquals(listOf("今天的执行统计"), reviewed.added[reviewed.messages.single().id]!!.map { it.title })
        assertTrue(reviewed.canSave)
    }

    @Test fun `an empty discussion starts by itself once`() = runTest(main.dispatcher) {
        ready()
        val id = entry("C语言笔记", "malloc 的用法")
        ai.text("好的，我们聊聊。")
        val vm = vm(start = ConversationStart.Discuss(id))
        val state = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        assertEquals(listOf(ask(AiMode.DISCUSS), "好的，我们聊聊。"), contents(state))
        assertEquals(MessageStatus.OK, state.messages.last().status)
        assertEquals("讨论：C语言笔记", state.title)
        assertEquals("", state.input)
        assertEquals(1, state.attachedCount)
        // 请求的资料里有这条记录
        val (request, _) = ai.calls.single()
        assertEquals(AiMode.DISCUSS, request.mode)
        assertEquals(listOf(id), request.context.map { (it as ContextItem.Entry).id })
        // 同样的入口再进一次是接着这个对话，不再发
        val again = vm(start = ConversationStart.Discuss(id))
        val reopened = until(again.uiState) { !it.loading }
        assertEquals(2, reopened.messages.size)
        assertEquals(state.conversation, reopened.conversation)
        settle()
        assertEquals(1, ai.calls.size)
    }

    /** 第一次读这个对话要等一会儿（真机上数据库慢的时候） */
    private class SlowFirstRead(private val real: ConversationRepository) : ConversationRepository by real {
        private var readers = 0
        override fun observe(id: Long): Flow<ConversationDetail?> = flow {
            if (readers++ == 0) delay(400)
            emitAll(real.observe(id))
        }
    }

    @Test fun `the first message waits until the conversation is on the page`() = runTest(main.dispatcher) {
        ready()
        val id = entry("C语言笔记", "malloc 的用法")
        ai.text("好的，我们聊聊。")
        val slow = ChatUseCases(SlowFirstRead(container.conversationRepository), container.aiConfigRepository, container.attachmentSource, ai, clock, container.dataEngine)
        val vm = ChatViewModel(
            null, ConversationStart.Discuss(id), slow, container.startConversation, container.saveArtifact, container.attachmentSource, container.aiConfigRepository, clock,
        )
        val state = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        assertEquals(listOf(ask(AiMode.DISCUSS), "好的，我们聊聊。"), contents(state))
        assertEquals(1, ai.calls.size)
    }

    @Test fun `the coach conversation never starts by itself`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(start = ConversationStart.Coach)
        val state = until(vm.uiState) { !it.loading }
        assertEquals("教练", state.title)
        assertTrue(state.messages.isEmpty())
        settle()
        assertTrue(ai.calls.isEmpty())
        // 自己发一句才有
        vm.onInputChange("我最近坚持不下来")
        vm.send()
        val talked = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        assertEquals(listOf("我最近坚持不下来", "好的"), contents(talked))
        assertEquals("发出去以后输入框就空了", "", talked.input)
        assertEquals(AiMode.COACH, ai.calls.single().first.mode)
        // 再进教练还是这一个对话
        val again = until(vm(start = ConversationStart.Coach).uiState) { !it.loading }
        assertEquals(2, again.messages.size)
        assertEquals(1, ai.calls.size)
    }

    @Test fun `leaving while a reply is being generated keeps what was written`() = runTest(main.dispatcher) {
        // Review Focus 4
        ready()
        val (id, _) = conversation()
        ai.hang("半截")
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        val mid = until(vm.uiState) { it.streaming == "半截" }
        assertTrue(mid.generating)
        assertEquals("半截", mid.streaming)
        // 等同离开页面：页面没了，视图模型的作用域被取消
        vm.viewModelScope.cancel()
        // 已经写出来的字留着，标“生成中断”
        val saved = withContext(Dispatchers.Default) {
            withTimeoutOrNull(5_000) { container.conversationRepository.observe(id).first { (it?.messages?.size ?: 0) >= 2 } }
        }!!
        assertEquals(MessageRole.USER, saved.messages[0].role)
        assertEquals(MessageRole.ASSISTANT, saved.messages[1].role)
        assertEquals("半截", saved.messages[1].content)
        assertEquals(MessageStatus.INTERRUPTED, saved.messages[1].status)
        // 重新打开同一个对话：有“重新生成”
        val reopened = until(vm(conversationId = id).uiState) { !it.loading }
        assertTrue(reopened.regenerate)
        assertFalse(reopened.generating)
        assertEquals("", reopened.streaming)
    }

    @Test fun `leaving before the first character writes nothing`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.hang("")
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        until(vm.uiState) { it.generating }
        vm.viewModelScope.cancel()
        withContext(Dispatchers.Default) { delay(600) }
        advanceUntilIdle()
        val saved = container.conversationRepository.observe(id).first()!!
        assertEquals("只留了用户的话", 1, saved.messages.size)
    }

    @Test fun `a conversation whose reply never arrived offers regenerate`() = runTest(main.dispatcher) {
        // Review Focus 4：生成时应用被系统关掉了，只写了用户的话
        ready()
        val (id, _) = conversation(said("问一句"))
        val vm = vm(conversationId = id)
        val state = until(vm.uiState) { !it.loading }
        assertTrue(state.regenerate)
        assertNull(state.error)
        // 完整的一问一答就不显示
        val (done, _) = conversation(said("问一句"), replied("答一句"))
        assertFalse(until(vm(conversationId = done).uiState) { !it.loading }.regenerate)
    }

    @Test fun `a failure with partial text keeps it and explains why`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.cut("前半句", AiException(AiErrorKind.AUTH))
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        val state = until(vm.uiState) { it.error != null && !it.generating }
        assertEquals(ChatError("API Key 无效", retry = false, settings = true), state.error)
        val last = state.messages.last()
        assertEquals(MessageRole.ASSISTANT, last.role)
        assertEquals("前半句", last.content)
        assertEquals(MessageStatus.INTERRUPTED, last.status)
        assertEquals("", state.streaming)
        // 出错行自己有“去设置”，不再显示“重新生成”
        assertFalse(state.regenerate)
    }

    @Test fun `a failure without any text writes nothing and offers a retry`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.fail(AiException(AiErrorKind.NETWORK))
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        val state = until(vm.uiState) { it.error != null && !it.generating }
        assertEquals(ChatError("网络连接失败", retry = true, settings = false), state.error)
        assertEquals("只写了用户的话", listOf(MessageRole.USER), state.messages.map { it.role })
        assertFalse("出错行自己有重试", state.regenerate)
        assertEquals("", state.input)
    }

    @Test fun `retry after a cut-off reply regenerates without repeating the user's message`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.cut("半截", AiException(AiErrorKind.NETWORK))
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        until(vm.uiState) { it.error != null }
        // 半截的那条被换掉，不是再加一条
        ai.text("重新生成的完整回复")
        vm.retry()
        val state = until(vm.uiState) { it.error == null && it.messages.size == 2 && !it.generating }
        assertEquals(listOf("问一句", "重新生成的完整回复"), contents(state))
        assertEquals(MessageStatus.OK, state.messages.last().status)
        assertFalse(state.regenerate)
        assertEquals(2, ai.calls.size)
        // 用的是上一条用户消息附带的资料，没有再写一遍用户的话
        assertEquals("问一句", ai.calls.last().first.userText)
        // 换上去的那条以后照常显示：再发一句，生成的时候它不用再让位
        ai.hang("")
        vm.onInputChange("再问一句")
        vm.send()
        val again = until(vm.uiState) { it.generating }
        assertEquals(listOf("问一句", "重新生成的完整回复", "再问一句"), contents(again))
        vm.viewModelScope.cancel()
    }

    @Test fun `while a cut-off reply is being replaced it steps aside`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.cut("半截", AiException(AiErrorKind.NETWORK))
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        val failedState = until(vm.uiState) { it.error != null && !it.generating }
        assertEquals(listOf("问一句", "半截"), contents(failedState))
        // 重新生成的时候，那条半截的先不显示，新的一边生成一边长
        ai.hang("新的半截")
        vm.retry()
        val mid = until(vm.uiState) { it.streaming == "新的半截" }
        assertEquals(listOf("问一句"), contents(mid))
        assertTrue(mid.generating)
        assertFalse(mid.regenerate)
        assertNull(mid.error)
        vm.viewModelScope.cancel()
    }

    @Test fun `a reply that never came can be regenerated too`() = runTest(main.dispatcher) {
        ready()
        val (id, ids) = conversation(said("问一句"))
        val vm = vm(conversationId = id)
        val before = until(vm.uiState) { !it.loading }
        assertTrue(before.regenerate)
        ai.text("补上的回复")
        vm.regenerate()
        val state = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        assertEquals(listOf("问一句", "补上的回复"), contents(state))
        assertEquals("用户的那条还是原来那条", ids.single(), state.messages.first().id)
        assertEquals(1, ai.calls.size)
        assertEquals("问一句", ai.calls.single().first.userText)
    }

    @Test fun `sending is refused while a reply is being generated`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.hang("")
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("第一句")
        vm.send()
        val mid = until(vm.uiState) { it.generating }
        assertEquals("", mid.streaming)
        vm.onInputChange("第二句")
        vm.send()
        vm.retry()
        vm.regenerate()
        settle()
        assertEquals(1, ai.calls.size)
        assertEquals("第二句", vm.uiState.value.input)
        assertEquals(1, vm.uiState.value.messages.size)
    }

    @Test fun `blank input is not sent`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("   ")
        vm.send()
        settle()
        assertTrue(ai.calls.isEmpty())
        assertTrue(vm.uiState.value.messages.isEmpty())
    }

    @Test fun `without ai nothing is written and the input stays`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val (id, _) = conversation()
        val vm = vm(conversationId = id)
        // 有没有配置 AI 是另一个来源读来的，和对话不是同时到
        val before = until(vm.uiState) { !it.loading && !it.aiConfigured }
        vm.onInputChange("问一句")
        vm.send()
        val state = until(vm.uiState) { it.error != null }
        assertEquals(ChatError("还没有配置 AI 服务", retry = false, settings = true), state.error)
        assertEquals("问一句", state.input)
        assertTrue("什么也没写", state.messages.isEmpty())
        assertTrue(ai.calls.isEmpty())
    }

    @Test fun `a new conversation starts a fresh one like its entry`() = runTest(main.dispatcher) {
        ready()
        val id = entry("C语言笔记", "malloc 的用法")
        val vm = vm(start = ConversationStart.Discuss(id))
        val first = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        vm.openMenu()
        ai.text("新一次的回复")
        vm.newConversation()
        assertFalse("菜单马上收起来，不等新的对话读出来", vm.uiState.value.menu)
        val fresh = until(vm.uiState) { it.messages.size == 2 && !it.generating && it.conversation?.id != first.conversation?.id }
        assertEquals(listOf(ask(AiMode.DISCUSS), "新一次的回复"), contents(fresh))
        assertEquals("讨论：C语言笔记", fresh.title)
        assertFalse(fresh.menu)
        assertEquals(2, ai.calls.size)
        assertEquals(2, container.conversationRepository.observeAll().first().size)
    }

    @Test fun `a new conversation keeps the unsent draft and the ai setting`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val id = entry("C语言笔记", "malloc 的用法")
        val vm = vm(start = ConversationStart.Discuss(id))
        val first = until(vm.uiState) { it.error != null && !it.loading && !it.aiConfigured }
        assertTrue("什么也没写", first.messages.isEmpty())
        vm.openMenu()
        vm.onInputChange("还没发的草稿")
        vm.openAttach()
        vm.toggleStats(vm.uiState.value.attach!!.options[0].item)
        vm.doneAttach()
        vm.newConversation()
        val fresh = until(vm.uiState) { !it.loading && it.conversation?.id != first.conversation?.id }
        assertEquals("还没发的草稿", fresh.input)
        assertEquals("待发的附带也跟着", 1, fresh.pending.size)
        assertFalse(fresh.aiConfigured)
        assertTrue(fresh.messages.isEmpty())
        assertEquals(2, container.conversationRepository.observeAll().first().size)
        assertTrue(ai.calls.isEmpty())
    }

    @Test fun `deleting the conversation asks first and closes the page`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation(said("问一句"))
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.openMenu()
        assertTrue(vm.uiState.value.menu)
        vm.closeMenu()
        assertFalse(vm.uiState.value.menu)
        vm.delete()
        settle()
        assertFalse("没先问过，什么也不发生", vm.uiState.value.done)
        assertEquals(1, vm.uiState.value.messages.size)
        vm.requestDelete()
        assertTrue(vm.uiState.value.confirmDelete)
        vm.cancelDelete()
        assertFalse(vm.uiState.value.confirmDelete)
        vm.requestDelete()
        vm.delete()
        assertTrue(until(vm.uiState) { it.done }.done)
        assertNull(container.conversationRepository.observe(id).first())
    }

    @Test fun `a conversation deleted elsewhere closes the page`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        container.conversationRepository.delete(id)
        assertTrue(until(vm.uiState) { it.done }.done)
    }

    @Test fun `saving a reply as an artifact uses the defaults and says so`() = runTest(main.dispatcher) {
        ready()
        val (id, ids) = conversation(said("问一句"), replied("## 要点\n- 第一点"))
        val vm = vm(conversationId = id)
        val state = until(vm.uiState) { !it.loading }
        vm.requestSave(state.messages.last())
        assertEquals(ChatSave(state.messages.last(), "要点", ArtifactType.KEY_POINTS), vm.uiState.value.save)
        // 标题空白不能存
        vm.onSaveTitleChange("   ")
        vm.confirmSave()
        settle()
        assertTrue("问话还开着", vm.uiState.value.save != null)
        assertTrue(container.artifactRepository.observeArtifacts().first().isEmpty())
        vm.onSaveTitleChange(" 我的标题 ")
        vm.onSaveType(ArtifactType.LEARNING_SUMMARY)
        vm.confirmSave()
        val saved = untilNow(vm.uiState) { it.save == null }
        assertEquals("已保存为成果", saved.flash)
        val artifact = container.artifactRepository.observeArtifacts().first().single()
        assertEquals("我的标题", artifact.title)
        assertEquals(ArtifactType.LEARNING_SUMMARY, artifact.type)
        assertEquals("## 要点\n- 第一点", artifact.content)
        assertEquals(id, artifact.conversationId)
        assertEquals(ids.last(), state.messages.last().id)
    }

    @Test fun `copied marks that reply for a moment`() = runTest(main.dispatcher) {
        ready()
        val (id, ids) = conversation(said("问一句"), replied("答一句"))
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        assertNull(vm.uiState.value.copied)
        vm.copied(ids.last())
        assertEquals(ids.last(), vm.uiState.value.copied)
        assertEquals("复制后在输入框上方提示", "已复制", vm.uiState.value.flash)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals("两秒以内还写着", ids.last(), vm.uiState.value.copied)
        assertEquals("已复制", vm.uiState.value.flash)
        advanceTimeBy(1_500)
        runCurrent()
        assertNull(vm.uiState.value.copied)
        assertNull(vm.uiState.value.flash)
        // 两秒内又复制了另一条：从头再数两秒
        vm.copied(ids.last())
        advanceTimeBy(1_500)
        runCurrent()
        vm.copied(ids.first())
        advanceTimeBy(700)
        runCurrent()
        assertEquals("第一条的两秒到了也不该把第二条的擦掉", ids.first(), vm.uiState.value.copied)
        assertEquals("已复制", vm.uiState.value.flash)
        advanceTimeBy(1_500)
        runCurrent()
        assertNull(vm.uiState.value.copied)
        assertNull(vm.uiState.value.flash)
    }

    @Test fun `an entry whose conversation is gone closes the page`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(conversationId = 999)
        assertTrue(until(vm.uiState) { it.done }.done)
        // 入口那条记录删掉了、进了回收站，也一样
        val gone = entry("要删的")
        container.workspaceRepository.moveToTrash(gone)
        assertTrue(until(vm(start = ConversationStart.Discuss(gone)).uiState) { it.done }.done)
        assertTrue(ai.calls.isEmpty())
    }

    // ---------- 附带（任务 12） ----------

    private val today: LocalDate get() = LocalDate.now(clock)

    private fun ContextItem.key() = ChatUseCases.itemKey(this)

    private suspend fun TestScope.openSheet(vm: ChatViewModel, query: String? = null): AttachState {
        until(vm.uiState) { !it.loading }
        vm.openAttach()
        if (query == null) return until(vm.uiState) { it.attach != null }.attach!!
        vm.onSearch(query)
        return until(vm.uiState) { state ->
            val sheet = state.attach
            sheet != null && sheet.query == query && (sheet.results.isNotEmpty() || query.isBlank())
        }.attach!!
    }

    @Test fun `today, this week and this month can be attached`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.openAttach()
        val sheet = until(vm.uiState) { it.attach != null }.attach!!
        assertEquals(listOf("今天的执行统计", "本周的执行统计", "本月的执行统计"), sheet.options.map { it.label })
        assertTrue("一样都没勾，一样都没附带过", sheet.options.none { it.picked || it.attached })
        assertFalse(sheet.full)
        val (day, week, month) = sheet.options
        // 今天就是 clock 的今天；本周从周一算起；本月从 1 日算起
        assertEquals(today, (day.item as ContextItem.DayStats).date)
        assertEquals(LocalDate.of(2026, 12, 21) to today, (week.item as ContextItem.PeriodStats).let { it.from to it.to })
        assertEquals(LocalDate.of(2026, 12, 1) to today, (month.item as ContextItem.PeriodStats).let { it.from to it.to })
        // 不是这三样的点了没反应
        vm.toggleStats(ContextItem.DayStats(today.minusDays(1), emptyList()))
        assertTrue(vm.uiState.value.pending.isEmpty())
        vm.toggleStats(day.item)
        // 再点一次是取消（待发的没了、弹层里的勾也没了），再点又勾上
        vm.toggleStats(day.item)
        assertTrue(vm.uiState.value.pending.isEmpty())
        assertEquals(listOf(false, false, false), vm.uiState.value.attach!!.options.map { it.picked })
        vm.toggleStats(day.item)
        vm.toggleStats(month.item)
        val picked = vm.uiState.value.attach!!
        assertEquals(listOf(true, false, true), picked.options.map { it.picked })
        assertEquals(listOf(day.item, month.item), picked.pending)
        vm.doneAttach()
        assertNull(vm.uiState.value.attach)
        // 发出去以后：请求的资料里有这两样，消息的清单里有，待发的没了
        vm.onInputChange("看看这些")
        vm.send()
        val state = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        assertTrue(state.pending.isEmpty())
        val (request, _) = ai.calls.single()
        val sent = request.context
        assertEquals((day.item as ContextItem.DayStats).date, sent.filterIsInstance<ContextItem.DayStats>().single().date)
        assertEquals((month.item as ContextItem.PeriodStats).from, sent.filterIsInstance<ContextItem.PeriodStats>().single().from)
        assertTrue("统计的文字是发的时候现算的", sent.filterIsInstance<ContextItem.DayStats>().single().lines.isNotEmpty())
        assertEquals(listOf(day.item, month.item).map { it.key() }, state.messages[0].attachments.map(ChatUseCases::attachmentKey))
        // 这次对话已经附带过今天和这个月：弹层里标成已附带，点了没反应
        vm.openAttach()
        val again = until(vm.uiState) { it.attach != null }.attach!!
        assertEquals(listOf(true, false, true), again.options.map { it.attached })
        vm.toggleStats(day.item)
        assertTrue(vm.uiState.value.pending.isEmpty())
    }

    @Test fun `pending attachments ride along with the next message and then leave`() = runTest(main.dispatcher) {
        ready()
        val id = entry("C语言笔记", "malloc 的用法")
        val (conversationId, _) = conversation()
        val vm = vm(conversationId = conversationId)
        until(vm.uiState) { !it.loading }
        vm.openAttach()
        vm.onSearch("malloc")
        val sheet = until(vm.uiState) { it.attach?.results?.size == 1 }.attach!!
        vm.toggleEntry(id)
        vm.doneAttach()
        assertEquals(listOf(ContextItem.Entry(id, "C语言笔记", today, "malloc 的用法")), vm.uiState.value.pending)
        vm.onInputChange("讲讲")
        vm.send()
        val state = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        assertTrue(state.pending.isEmpty())
        val (request, _) = ai.calls.single()
        assertEquals(listOf(ContextItem.Entry(id, "C语言笔记", today, "malloc 的用法")), request.context)
        assertEquals(setOf(id), state.messages[0].attachments.map { it.id }.toSet())
        assertEquals(listOf(id), state.added[state.messages[0].id]!!.map { it.id })
    }

    @Test fun `an entry found by search can be attached once`() = runTest(main.dispatcher) {
        ready()
        entry("C语言笔记", "malloc 的用法")
        val second = entry("指针", "二级指针")
        val (conversationId, _) = conversation()
        val vm = vm(conversationId = conversationId)
        val sheet = openSheet(vm, "指针")
        assertEquals(listOf(second), sheet.results.map { it.id })
        vm.toggleEntry(second)
        assertEquals(listOf(second), vm.uiState.value.pending.filterIsInstance<ContextItem.Entry>().map { it.id })
        // 再点一次是取消；不在搜索结果里的 id 不理
        vm.toggleEntry(second)
        assertTrue(vm.uiState.value.pending.isEmpty())
        vm.toggleEntry(second + 100)
        assertTrue(vm.uiState.value.pending.isEmpty())
        vm.toggleEntry(second)
        vm.doneAttach()
        vm.onInputChange("讲讲")
        vm.send()
        val state = until(vm.uiState) { it.messages.size == 2 && !it.generating }
        val (request, _) = ai.calls.single()
        assertEquals(listOf(second), request.context.filterIsInstance<ContextItem.Entry>().map { it.id })
        // 对话里已经附带过这条记录：再打开弹层，它写着已附带，点了没反应
        val again = openSheet(vm, "指针")
        assertEquals(setOf(second), again.attachedEntries)
        assertEquals(listOf(second), again.results.map { it.id })
        vm.toggleEntry(second)
        assertTrue(vm.uiState.value.pending.isEmpty())
    }

    @Test fun `at most five entries can be attached`() = runTest(main.dispatcher) {
        ready()
        val ids = (1..6).map { entry("记录 $it") }
        val (conversationId, _) = conversation(said("问一句", record(ids[0]), record(ids[1]), record(ids[2])), replied("答一句"))
        val vm = vm(conversationId = conversationId)
        val sheet = openSheet(vm, "记录")
        assertEquals(ids.toSet(), sheet.results.map { it.id }.toSet())
        assertFalse(sheet.full)
        vm.toggleEntry(ids[3])
        vm.toggleEntry(ids[4])
        val full = vm.uiState.value.attach!!
        assertEquals(setOf(ids[0], ids[1], ids[2]), full.attachedEntries)
        assertTrue(full.full)
        vm.toggleEntry(ids[5])
        assertEquals(listOf(ids[3], ids[4]), vm.uiState.value.pending.filterIsInstance<ContextItem.Entry>().map { it.id })
        // 记录满了，执行统计还能附带
        vm.toggleStats(vm.uiState.value.attach!!.options[1].item)
        assertEquals(3, vm.uiState.value.pending.size)
        // 去掉一个待发的记录，又能勾了
        vm.removePending(0)
        assertFalse(vm.uiState.value.attach!!.full)
        vm.removePending(9)
        assertEquals(2, vm.uiState.value.pending.size)
        vm.toggleEntry(ids[5])
        assertEquals(listOf(ids[4], ids[5]), vm.uiState.value.pending.filterIsInstance<ContextItem.Entry>().map { it.id })
    }

    @Test fun `the manifest lists everything ever attached with its size and notes`() = runTest(main.dispatcher) {
        ready()
        val a = Attachment("entry", id = 1, title = "C语言笔记", chars = 3000, truncated = true, note = "已截断，共 4200 字")
        val b = Attachment("dayStats", date = "2026-12-21")
        val c = Attachment("entry", id = 2, title = "指针", chars = 800)
        val (conversationId, _) = conversation(said("问一句", a), replied("答", a, b), said("再问", c, a), replied("答二", a, c))
        val vm = vm(conversationId = conversationId)
        until(vm.uiState) { !it.loading }
        assertFalse(vm.uiState.value.manifestOpen)
        vm.openManifest()
        val state = vm.uiState.value
        assertTrue(state.manifestOpen)
        assertEquals("按第一次出现的先后，重复的只留一份", listOf(a, b, c), state.manifest)
        vm.closeManifest()
        assertFalse(vm.uiState.value.manifestOpen)
        // 什么都没附带过的对话：清单是空的
        val (empty, _) = conversation()
        val other = vm(conversationId = empty)
        until(other.uiState) { !it.loading }
        other.openManifest()
        assertTrue(other.uiState.value.manifest.isEmpty())
    }

    @Test fun `search waits 200 milliseconds`() = runTest(main.dispatcher) {
        ready()
        entry("C语言笔记", "malloc 的用法")
        val (conversationId, _) = conversation()
        val vm = vm(conversationId = conversationId)
        // 没输入时立刻列出全部
        val opened = openSheet(vm)
        assertEquals("", opened.query)
        val all = until(vm.uiState) { it.attach?.results?.size == 1 }.attach!!
        assertEquals(listOf("C语言笔记"), all.results.map { it.title })
        vm.onSearch("zzz")
        assertEquals("zzz", vm.uiState.value.attach!!.query)
        advanceTimeBy(199)
        runCurrent()
        // 让真实线程上可能已经开始搜的那边把结果送上来（Thread.sleep 不让虚拟时钟往前走；挂起等待会让 runTest 把时钟推到下一个定时任务）
        Thread.sleep(300)
        runCurrent()
        assertEquals("还没到 200 毫秒，没有搜", 1, vm.uiState.value.attach!!.results.size)
        advanceTimeBy(1)
        runCurrent()
        // 正好到 200 毫秒就搜（不是 300 毫秒、也不更晚）：虚拟时钟停在 200 毫秒，只给它真实的时间
        repeat(3) {
            Thread.sleep(150)
            runCurrent()
        }
        val searched = vm.uiState.value
        assertEquals("zzz", searched.attach!!.query)
        assertEquals("正好到 200 毫秒就搜了", 0, searched.attach!!.results.size)
        // 改回空的也是立刻搜：等结果的时候虚拟时钟没往前走
        val before = main.dispatcher.scheduler.currentTime
        vm.onSearch("")
        val back = untilNow(vm.uiState) { it.attach?.query == "" && it.attach.results.isNotEmpty() }
        assertEquals(listOf("C语言笔记"), back.attach!!.results.map { it.title })
        assertEquals("一秒都没等", before, main.dispatcher.scheduler.currentTime)
    }

    @Test fun `closing the sheet keeps what was picked and stops the search`() = runTest(main.dispatcher) {
        ready()
        val id = entry("C语言笔记", "malloc 的用法")
        val (conversationId, _) = conversation()
        val vm = vm(conversationId = conversationId)
        openSheet(vm, "malloc")
        vm.toggleEntry(id)
        vm.closeAttach()
        val closed = vm.uiState.value
        assertNull(closed.attach)
        assertEquals(listOf(id), closed.pending.filterIsInstance<ContextItem.Entry>().map { it.id })
        vm.onSearch("别的")
        assertNull("弹层关了，搜索词不进任何地方", vm.uiState.value.attach)
        // 再打开：搜索词从头来，勾过的还在
        vm.openAttach()
        val again = until(vm.uiState) { it.attach?.results?.size == 1 }.attach!!
        assertEquals("", again.query)
        assertEquals(listOf(id), again.pending.filterIsInstance<ContextItem.Entry>().map { it.id })
        assertEquals(listOf(id), again.results.map { it.id })
        vm.doneAttach()
        assertNull(vm.uiState.value.attach)
    }

    @Test fun `tapping send twice quickly sends only once`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.text("好的")
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        vm.send()
        val done = until(vm.uiState) { !it.loading && !it.generating && it.messages.size >= 2 && !it.regenerate }
        settle()
        assertEquals(1, ai.calls.size)
        assertEquals(listOf("问一句", "好的"), contents(done))
        assertEquals(2, container.conversationRepository.observe(id).first()!!.messages.size)
    }

    @Test fun `tapping regenerate twice quickly regenerates only once`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation(said("问一句"))
        ai.text("好的")
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.regenerate()
        vm.retry()
        val done = until(vm.uiState) { !it.loading && !it.generating && it.messages.size >= 2 && !it.regenerate }
        settle()
        assertEquals(1, ai.calls.size)
        assertEquals(listOf("问一句", "好的"), contents(done))
        assertEquals(2, container.conversationRepository.observe(id).first()!!.messages.size)
    }

    @Test fun `deleting the conversation while a reply is being generated stops it`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        ai.hang("半截")
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        until(vm.uiState) { it.streaming == "半截" }
        vm.requestDelete()
        vm.delete()
        assertTrue(until(vm.uiState) { it.done }.done)
        settle()
        assertNull(container.conversationRepository.observe(id).first())
        assertEquals("生成已经停了", 0, ai.hanging.value)
    }

    @Test fun `a reply whose conversation disappears mid-stream does not stay generating`() = runTest(main.dispatcher) {
        ready()
        val (id, _) = conversation()
        // 回完一段字对话就没了（在别处被删掉了）：写回回复的时候写不进去
        val vanishing = object : AiService {
            override fun chat(request: AiRequest, config: ProviderConfig): Flow<AiEvent> = flow {
                emit(AiEvent.Start)
                emit(AiEvent.Delta("半截"))
                container.conversationRepository.delete(id)
                emit(AiEvent.Complete)
            }
            override suspend fun completeText(request: AiRequest, config: ProviderConfig): String = error("用不到")
            override suspend fun ping(config: ProviderConfig): Duration = error("用不到")
            override suspend fun listModels(config: ProviderConfig): List<String> = error("用不到")
        }
        val chats = ChatUseCases(container.conversationRepository, container.aiConfigRepository, container.attachmentSource, vanishing, clock, container.dataEngine)
        val vm = ChatViewModel(id, null, chats, container.startConversation, container.saveArtifact, container.attachmentSource, container.aiConfigRepository, clock)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("问一句")
        vm.send()
        val end = until(vm.uiState) { it.done && !it.generating }
        assertEquals("", end.streaming)
        assertNull(container.conversationRepository.observe(id).first())
    }

    @Test fun `an ai write needs the user's confirmation and a refusal changes nothing`() = runTest(main.dispatcher) {
        ready()
        ai.toolRun = { _, execute, out ->
            val result = execute(ToolCall("c1", "save_entry", """{"content":"AI 写的记录"}"""))
            out += AiEvent.Start
            out += AiEvent.Delta(result)
            out += AiEvent.Complete
        }
        val (id, _) = conversation()
        val vm = vm(conversationId = id)
        until(vm.uiState) { !it.loading }
        vm.onInputChange("帮我记一下")
        vm.send()
        val asking = until(vm.uiState) { it.pendingConfirm != null }
        assertTrue(asking.pendingConfirm!!.contains("AI 写的记录"))
        assertTrue(container.workspaceRepository.observeEntries().first().isEmpty())
        vm.declineModification()
        val refused = until(vm.uiState) { !it.generating && it.messages.size == 2 && it.pendingConfirm == null }
        assertTrue(refused.messages.last().content.contains("没有允许"))
        assertTrue(container.workspaceRepository.observeEntries().first().isEmpty())

        ai.toolRun = { _, execute, out ->
            val result = execute(ToolCall("c2", "save_entry", """{"content":"AI 写的记录"}"""))
            out += AiEvent.Start
            out += AiEvent.Delta(result)
            out += AiEvent.Complete
        }
        vm.onInputChange("还是记一下吧")
        vm.send()
        until(vm.uiState) { it.pendingConfirm != null }
        vm.allowModification()
        val allowed = until(vm.uiState) { !it.generating && it.messages.size == 4 }
        assertTrue(allowed.messages.last().content.contains("已新建记录"))
        assertEquals("AI 写的记录", container.workspaceRepository.observeEntries().first().single().content)
    }
}
