package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.prompt.PromptManager
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.TurnRole
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class ChatUseCasesTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer
    private val ai = FakeAiService()

    @Before fun setUp() { container = runBlocking { createAiContainer(clock, ai) } }
    @After fun tearDown() { container.close() }

    private val chats get() = container.chatUseCases
    private val source get() = container.attachmentSource
    private val today = d("2026-12-21")

    private suspend fun entry(content: String, title: String): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, createdAt = now, updatedAt = now))
    }

    private suspend fun open(start: ConversationStart): Long = container.startConversation.open(start)!!.conversationId

    private suspend fun messages(id: Long) = container.conversationRepository.observe(id).first()!!.messages

    private suspend fun item(id: Long) = source.entry(id)!!

    private suspend fun send(conversationId: Long, text: String, added: List<ContextItem> = emptyList()) = chats.prepareSend(conversationId, text, added)

    @Test fun `sending writes the user's message at once and sends the conversation's data`() = runTest(main.dispatcher) {
        val e = entry("malloc 的用法", "C 语言笔记")
        val conversation = open(ConversationStart.Discuss(e))
        val first = send(conversation, "这里有什么坑？", listOf(item(e)))
        // 用户的话已经写进去了，带着这次附带的清单
        val written = messages(conversation).single()
        assertEquals(first.userMessageId, written.id)
        assertEquals(MessageRole.USER, written.role)
        assertEquals("这里有什么坑？", written.content)
        assertEquals(first.manifest, written.attachments)
        assertEquals(listOf(Attachment("entry", id = e, title = "C 语言笔记", chars = 10, truncated = false, note = null)), first.manifest)
        assertEquals(ProviderConfig("https://ai.example/v1", "sk-test-123", "m1"), first.config)
        assertEquals(AiMode.DISCUSS, first.request.mode)
        assertEquals("这里有什么坑？", first.request.userText)
        assertEquals(listOf(ContextItem.Entry(e, "C 语言笔记", today, "malloc 的用法")), first.request.context)
        assertEquals(emptyList<ChatTurn>(), first.request.history)
        assertNull(first.request.organizeType)
        // 发出去的就是准备好的这个请求
        ai.text("回答")
        chats.stream(first).toList()
        assertEquals(first.request, ai.calls.single().first)
        assertEquals(first.config, ai.calls.single().second)
        // 回复保存下来，清单和这次发的一样
        val reply = chats.finishReply(first, "回答", MessageStatus.OK)
        val after = messages(conversation)
        assertEquals(listOf(written.id, reply), after.map { it.id })
        assertEquals(MessageRole.ASSISTANT, after[1].role)
        assertEquals("回答", after[1].content)
        assertEquals(first.manifest, after[1].attachments)
        // 第二轮：不带新的资料，发的还是这条对话附带过的；历史带上了前面的问答
        val second = send(conversation, "再说说 free")
        assertEquals(listOf(ChatTurn(TurnRole.USER, "这里有什么坑？"), ChatTurn(TurnRole.ASSISTANT, "回答")), second.request.history)
        assertEquals(listOf(ContextItem.Entry(e, "C 语言笔记", today, "malloc 的用法")), second.request.context)
        assertEquals(first.manifest, second.manifest)
    }

    @Test fun `the same entry is sent once however many times it is attached`() = runTest(main.dispatcher) {
        val e = entry("一", "一")
        val other = entry("二", "二")
        val conversation = open(ConversationStart.Coach)
        val first = send(conversation, "看看", listOf(item(e), item(other), item(e)))
        assertEquals(listOf(e, other), first.request.context.filterIsInstance<ContextItem.Entry>().map { it.id })
        assertEquals(listOf(e, other), first.manifest.map { it.id })
        // 上一轮已经带过的，这一轮再附带也不重复
        chats.finishReply(first, "好", MessageStatus.OK)
        val second = send(conversation, "再看看", listOf(item(e), item(other)))
        assertEquals(listOf(e, other), second.manifest.map { it.id })
        assertEquals(listOf(e, other), second.request.context.filterIsInstance<ContextItem.Entry>().map { it.id })
        // 去重的规则：记录按 id、一天按日期、一段时间按起止；先附带的在前
        val monday = d("2026-12-14")
        val week = ContextItem.PeriodStats(monday, d("2026-12-20"), listOf("上周"))
        val merged = ChatUseCases.merge(
            listOf(item(other), ContextItem.DayStats(today, listOf("旧的数字")), week),
            listOf(item(e), item(other), ContextItem.DayStats(today, listOf("新的数字")), ContextItem.PeriodStats(monday, d("2026-12-20"), listOf("还是上周"))),
        )
        assertEquals(listOf("二", today.toString(), "2026-12-14至2026-12-20", "一"), merged.map {
            when (it) {
                is ContextItem.Entry -> it.title!!
                is ContextItem.DayStats -> it.date.toString()
                is ContextItem.PeriodStats -> "${it.from}至${it.to}"
            }
        })
        assertEquals(listOf("旧的数字"), (merged[1] as ContextItem.DayStats).lines)
        // 清单变回资料：只有标题这些，正文留给 AttachmentSource 重新取
        val back = ChatUseCases.itemsOf(first.manifest + Attachment("dayStats", date = "2026-12-20") + Attachment("periodStats", from = "2026-12-14", to = "2026-12-20") + Attachment("unknown", id = 5L) + Attachment("entry", title = "没有 id"))
        assertEquals(listOf("一", "二", "2026-12-20", "2026-12-14"), back.map {
            when (it) {
                is ContextItem.Entry -> it.title
                is ContextItem.DayStats -> it.date.toString()
                is ContextItem.PeriodStats -> it.from.toString()
            }
        })
        assertTrue(back.filterIsInstance<ContextItem.Entry>().all { it.content.isEmpty() })
        assertTrue(back.filterIsInstance<ContextItem.DayStats>().single().lines.isEmpty())
    }

    @Test fun `data is sent as it is now and what is gone is not sent`() = runTest(main.dispatcher) {
        // Review Focus 3
        val e = entry("原来的正文", "记录")
        val conversation = open(ConversationStart.Discuss(e))
        val first = send(conversation, "一", listOf(item(e)))
        assertEquals("原来的正文", (first.request.context.single() as ContextItem.Entry).content)
        chats.finishReply(first, "好", MessageStatus.OK)
        // 记录改了：下一次发的是现在的内容
        container.workspaceRepository.save(container.workspaceRepository.get(e)!!.copy(content = "改过的正文"))
        val second = send(conversation, "二")
        assertEquals("改过的正文", (second.request.context.single() as ContextItem.Entry).content)
        assertEquals(listOf(e), second.manifest.map { it.id })
        // 记录删掉了：不发；清单里留着这一项，写着“已删除，未发送”
        container.workspaceRepository.destroy(e)
        val third = send(conversation, "三")
        assertTrue(third.request.context.isEmpty())
        assertEquals(listOf(Attachment("entry", id = e, title = "记录", note = "已删除，未发送")), third.manifest)
        assertEquals(third.manifest, messages(conversation).last().attachments)
        // 进了回收站的同样
        val trashed = entry("要删的", "回收站")
        val fourth = send(conversation, "四", listOf(item(trashed)))
        assertEquals(listOf(trashed), fourth.request.context.filterIsInstance<ContextItem.Entry>().map { it.id })
        assertEquals(listOf("已删除，未发送", null), fourth.manifest.map { it.note })
        container.workspaceRepository.moveToTrash(trashed)
        val fifth = send(conversation, "五")
        assertTrue(fifth.request.context.isEmpty())
        assertEquals(listOf("已删除，未发送", "已删除，未发送"), fifth.manifest.map { it.note })
        assertEquals(listOf(e, trashed), fifth.manifest.map { it.id })
    }

    @Test fun `a discussion carries its entry even when the first message is not the preset one`() = runTest(main.dispatcher) {
        // 自动开口的那句没发出去（比如当时还没配置好 AI），后来用户自己写了一句：这条记录照样带上
        val e = entry("正文", "记录")
        val conversation = open(ConversationStart.Discuss(e))
        val first = send(conversation, "我自己想问的")
        assertEquals(listOf(e), first.request.context.filterIsInstance<ContextItem.Entry>().map { it.id })
        assertEquals(listOf(e), first.manifest.map { it.id })
        // 教练对话没有记录：还是什么都不带
        val coach = send(open(ConversationStart.Coach), "你好")
        assertTrue(coach.request.context.isEmpty())
        assertTrue(coach.manifest.isEmpty())
    }

    @Test fun `a review carries the stats of its day or week even when it opens by itself`() = runTest(main.dispatcher) {
        val words = container.planRepository.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-01"))
        for (date in listOf("14", "15", "16", "18")) container.progressRepository.save(words, d("2026-12-$date"), 50.0)
        // 每日复盘：自动开口的这一句就带着 12-18 那天的执行统计
        val day = open(ConversationStart.DayReview(d("2026-12-18")))
        val daily = send(day, PromptManager.firstMessage(AiMode.DAILY_REVIEW))
        val dayStats = daily.request.context.single() as ContextItem.DayStats
        assertEquals(d("2026-12-18"), dayStats.date)
        assertEquals(listOf("应做 1，已完成 1", "背单词：已完成，记录 50/50 个"), dayStats.lines)
        assertEquals(listOf(Attachment("dayStats", date = "2026-12-18")), daily.manifest)
        assertEquals(daily.manifest, messages(day).single().attachments)
        // 第二轮：统计按现在库里的数字重新算，不重复列
        chats.finishReply(daily, "好", MessageStatus.OK)
        container.taskRepository.add("取快递", d("2026-12-18"), done = true)
        val second = send(day, "再细一点")
        val again = second.request.context.single() as ContextItem.DayStats
        assertEquals(listOf("应做 2，已完成 2", "背单词：已完成，记录 50/50 个", "临时任务「取快递」：已完成"), again.lines)
        assertEquals(daily.manifest, second.manifest)
        // 每周复盘：12-14 到 12-20 整周，加上上一周（12-07 到 12-13）的总体完成率
        val week = open(ConversationStart.WeekReview(d("2026-12-14")))
        val weekly = send(week, PromptManager.firstMessage(AiMode.WEEKLY_REVIEW))
        val period = weekly.request.context.single() as ContextItem.PeriodStats
        assertEquals(d("2026-12-14") to d("2026-12-20"), period.from to period.to)
        assertEquals(listOf("整体：应做 8，已完成 5，完成率 63%", "背单词（每天 · 50 个）：应做 7，完成 4，累计 200 个", "临时任务：应做 1，完成 1"), period.lines)
        assertEquals(0, period.previousRate)
        assertEquals(listOf(Attachment("periodStats", from = "2026-12-14", to = "2026-12-20")), weekly.manifest)
        assertEquals(weekly.manifest, messages(week).single().attachments)
    }

    @Test fun `a trashed entry cannot be attached`() = runTest(main.dispatcher) {
        val trashed = entry("要删的", "回收站")
        container.workspaceRepository.moveToTrash(trashed)
        val live = entry("还在", "活着的")
        val handed = item(trashed)      // AttachmentSource 照给；去不去掉由这里决定
        assertNotNull(handed)
        val first = send(open(ConversationStart.Coach), "看看", listOf(handed, item(live)))
        assertEquals(listOf(live), first.request.context.filterIsInstance<ContextItem.Entry>().map { it.id })
        assertEquals(listOf(live), first.manifest.map { it.id })
        assertEquals(first.manifest, messages(first.conversationId).single().attachments)
    }

    @Test fun `history leaves out a reply that was cut off`() = runTest(main.dispatcher) {
        val conversation = open(ConversationStart.Coach)
        val first = send(conversation, "一")
        val cut = chats.finishReply(first, "半截", MessageStatus.INTERRUPTED)
        assertEquals(listOf(ChatTurn(TurnRole.USER, "一")), send(conversation, "二").request.history)
        fun said(role: MessageRole, content: String, status: MessageStatus = MessageStatus.OK) =
            com.dailyprogress.app.domain.model.ChatMessage(id = 1L, conversationId = conversation, role = role, content = content, status = status, createdAt = clock.instant())
        assertEquals(listOf(ChatTurn(TurnRole.USER, "问"), ChatTurn(TurnRole.ASSISTANT, "答")), ChatUseCases.historyBefore(listOf(said(MessageRole.USER, "问"), said(MessageRole.ASSISTANT, "答"))))
        assertEquals(listOf(ChatTurn(TurnRole.ASSISTANT, "半截"), ChatTurn(TurnRole.USER, "问")), ChatUseCases.historyBefore(listOf(said(MessageRole.ASSISTANT, "半截", MessageStatus.INTERRUPTED), said(MessageRole.USER, "问"))))
        assertEquals(listOf(ChatTurn(TurnRole.USER, "问")), ChatUseCases.historyBefore(listOf(said(MessageRole.USER, "问"), said(MessageRole.ASSISTANT, "  "))))
        // 模式和类型
        assertEquals(AiMode.DISCUSS, ChatUseCases.modeOf(com.dailyprogress.app.domain.model.ConversationKind.ENTRY_DISCUSSION))
        assertEquals(AiMode.COACH, ChatUseCases.modeOf(com.dailyprogress.app.domain.model.ConversationKind.COACH))
        // 那条半截的回复还留在对话里
        val stored = messages(conversation)
        assertEquals(cut, stored[1].id)
        assertEquals(MessageStatus.INTERRUPTED, stored[1].status)
    }

    @Test fun `more than five entries are listed but only five are sent`() = runTest(main.dispatcher) {
        val ids = (1..6).map { entry("正文 $it", "记录 $it") }
        val first = send(open(ConversationStart.Coach), "一起看看", ids.map { item(it) })
        assertEquals(ids.take(5), first.request.context.filterIsInstance<ContextItem.Entry>().map { it.id })
        assertEquals(ids, first.manifest.map { it.id })
        assertEquals(null, first.manifest[4].note)
        assertEquals("超出 5 条，未发送", first.manifest[5].note)
    }

    @Test fun `a reply is saved whole or cut off`() = runTest(main.dispatcher) {
        val e = entry("正文", "记录")
        val conversation = open(ConversationStart.Discuss(e))
        val first = send(conversation, "一", listOf(item(e)))
        val whole = chats.finishReply(first, "完整的回答", MessageStatus.OK)
        val second = send(conversation, "二")
        val cut = chats.finishReply(second, "说了一半", MessageStatus.INTERRUPTED)
        val all = messages(conversation)
        assertEquals(listOf(first.userMessageId, whole, second.userMessageId, cut), all.map { it.id })
        assertEquals(listOf(MessageStatus.OK, MessageStatus.OK, MessageStatus.OK, MessageStatus.INTERRUPTED), all.map { it.status })
        assertEquals("完整的回答", all[1].content)
        assertEquals("说了一半", all[3].content)
        assertEquals(first.manifest, all[1].attachments)
        assertEquals(second.manifest, all[3].attachments)
        assertEquals(listOf(e), all[3].attachments.map { it.id })
        // 删掉对话
        chats.delete(conversation)
        assertNull(container.conversationRepository.observe(conversation).first())
    }

    @Test fun `regenerating reuses the user's message and replaces the cut-off reply`() = runTest(main.dispatcher) {
        val e = entry("正文", "记录")
        val conversation = open(ConversationStart.Discuss(e))
        val first = send(conversation, "请和我讨论这条记录。", listOf(item(e)))
        val cut = chats.finishReply(first, "半截", MessageStatus.INTERRUPTED)
        val resend = chats.prepareResend(conversation, first.userMessageId)
        assertEquals(first.userMessageId, resend.userMessageId)
        assertEquals(first.request, resend.request)
        assertEquals(first.manifest, resend.manifest)
        assertEquals(2, messages(conversation).size)      // 没有多出一条用户消息
        assertEquals(cut, chats.finishReply(resend, "完整的回答", MessageStatus.OK, replaceMessageId = cut))
        val after = messages(conversation)
        assertEquals(listOf(first.userMessageId, cut), after.map { it.id })
        assertEquals("完整的回答", after[1].content)
        assertEquals(MessageStatus.OK, after[1].status)
        assertEquals(first.manifest, after[1].attachments)
        // 记录改过以后重新生成：发的是现在的内容
        container.workspaceRepository.save(container.workspaceRepository.get(e)!!.copy(content = "新正文"))
        assertEquals("新正文", (chats.prepareResend(conversation, first.userMessageId).request.context.single() as ContextItem.Entry).content)
    }

    @Test fun `nothing is written when ai is not configured`() = runTest(main.dispatcher) {
        val bare = createAiContainer(clock, ai, withProvider = false)
        try {
            val now = clock.instant()
            val e = bare.workspaceRepository.save(WorkspaceEntry(title = "记录", content = "正文", createdAt = now, updatedAt = now))
            val conversation = bare.startConversation.open(ConversationStart.Discuss(e))!!.conversationId
            for (attempt in listOf<suspend () -> Unit>({ bare.chatUseCases.prepareSend(conversation, "你好", emptyList()) }, { bare.chatUseCases.prepareResend(conversation, 1L) })) {
                try {
                    attempt()
                    fail("应该先说没配置好")
                } catch (error: AiException) {
                    assertEquals(AiErrorKind.NOT_CONFIGURED, error.kind)
                }
            }
            assertTrue(bare.conversationRepository.observe(conversation).first()!!.messages.isEmpty())
            assertTrue(ai.calls.isEmpty())
        } finally {
            bare.close()
        }
    }

    @Test fun `an organize conversation asks for the type of its first message`() = runTest(main.dispatcher) {
        val e = entry("正文", "记录")
        val conversation = open(ConversationStart.Organize(e, ArtifactType.STAGE_REFLECTION))
        val first = send(conversation, "请把这条记录整理成“阶段性思考总结”。")
        assertEquals(AiMode.ORGANIZE, first.request.mode)
        assertEquals("阶段性思考总结", first.request.organizeType)
        assertEquals(ArtifactType.STAGE_REFLECTION, ChatUseCases.organizeTypeOf(container.conversationRepository.observe(conversation).first()!!))
        // 不是整理的对话、认不出来的类型：都是 null
        val plain = open(ConversationStart.Coach)
        send(plain, "请把这条记录整理成“学习总结”。")
        assertEquals(null, ChatUseCases.organizeTypeOf(container.conversationRepository.observe(plain).first()!!))
        assertEquals(null, send(plain, "再说一句").request.organizeType)
        val detail = container.conversationRepository.observe(conversation).first()!!
        fun asked(text: String) = ChatUseCases.organizeTypeOf(detail.copy(messages = listOf(detail.messages.first().copy(content = text))))
        assertEquals(null, asked("请把这条记录整理成“不存在的类型”。"))
        assertEquals(null, asked("随便聊聊"))
        // 模式：讨论是 DISCUSS，其余同名
        for (kind in ConversationKind.entries) {
            val expected = if (kind == ConversationKind.ENTRY_DISCUSSION) AiMode.DISCUSS else AiMode.valueOf(kind.name)
            assertEquals(expected, ChatUseCases.modeOf(kind))
        }
    }
}
