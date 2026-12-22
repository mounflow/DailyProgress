package com.dailyprogress.app.ui.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.ContextItem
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
        val slow = ChatUseCases(SlowFirstRead(container.conversationRepository), container.aiConfigRepository, container.attachmentSource, ai, clock)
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
        vm.newConversation()
        val fresh = until(vm.uiState) { !it.loading && it.conversation?.id != first.conversation?.id }
        assertEquals("还没发的草稿", fresh.input)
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
        assertNull("复制的提示写在按钮上，不在输入框上面", vm.uiState.value.flash)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals("两秒以内还写着", ids.last(), vm.uiState.value.copied)
        advanceTimeBy(1_500)
        runCurrent()
        assertNull(vm.uiState.value.copied)
        // 两秒内又复制了另一条：从头再数两秒
        vm.copied(ids.last())
        advanceTimeBy(1_500)
        runCurrent()
        vm.copied(ids.first())
        advanceTimeBy(700)
        runCurrent()
        assertEquals("第一条的两秒到了也不该把第二条的擦掉", ids.first(), vm.uiState.value.copied)
        advanceTimeBy(1_500)
        runCurrent()
        assertNull(vm.uiState.value.copied)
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
}
