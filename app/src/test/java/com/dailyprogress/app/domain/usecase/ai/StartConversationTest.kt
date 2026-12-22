package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class StartConversationTest {
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private val conversations get() = container.conversationRepository
    private val start get() = container.startConversation

    private suspend fun entry(title: String?, content: String, titleName: String = title ?: content): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, createdAt = now, updatedAt = now))
    }

    private suspend fun say(conversationId: Long) {
        conversations.append(ChatMessage(conversationId = conversationId, role = MessageRole.USER, content = "你好", createdAt = clock.instant()))
    }

    private suspend fun stored(id: Long) = conversations.observe(id).first()!!.conversation

    @Test fun `discussing opens the latest discussion of the entry or creates one`() = runTest {
        val e = entry(null, "第一行是正文\n第二行")
        val opened = start.open(ConversationStart.Discuss(e))!!
        assertEquals(StartConversation.Opened(opened.conversationId, "请和我讨论这条记录。", listOf(e)), opened)
        val conversation = stored(opened.conversationId)
        assertEquals(ConversationKind.ENTRY_DISCUSSION, conversation.kind)
        assertEquals("第一行是正文", conversation.title)
        assertEquals(e, conversation.entryId)
        // 还没有消息：再打开还是它，还是会自动开口
        assertEquals(opened, start.open(ConversationStart.Discuss(e)))
        clock.advance(java.time.Duration.ofSeconds(1))
        conversations.append(ChatMessage(conversationId = opened.conversationId, role = MessageRole.USER, content = "我自己想问的", createdAt = clock.instant()))
        val again = start.open(ConversationStart.Discuss(e))!!
        assertEquals(opened.conversationId, again.conversationId)
        assertNull("已经有消息了，不再自动开口", again.first)
        assertEquals(emptyList<Long>(), again.entryIds)
        // “一起讨论”开的对话更近，也不算这条记录的讨论：还是开回原来那个
        val together = start.open(ConversationStart.DiscussTogether(e, emptyList()))!!
        clock.advance(java.time.Duration.ofSeconds(1))
        conversations.append(ChatMessage(conversationId = together.conversationId, role = MessageRole.USER, content = "请分析这几条记录之间的联系。", createdAt = clock.instant()))
        assertEquals(opened.conversationId, start.open(ConversationStart.Discuss(e))!!.conversationId)
        assertNotEquals(together.conversationId, start.open(ConversationStart.DiscussTogether(e, emptyList()))!!.conversationId)
    }

    @Test fun `discussing together always starts a new conversation with every entry attached`() = runTest {
        val a = entry("当前这条", "内容甲")
        val b = entry("相关一", "内容乙")
        val c = entry("相关二", "内容丙")
        val first = start.open(ConversationStart.DiscussTogether(a, listOf(b, c)))!!
        val second = start.open(ConversationStart.DiscussTogether(a, listOf(b, c)))!!
        assertNotEquals(first.conversationId, second.conversationId)
        for (opened in listOf(first, second)) {
            assertEquals("请分析这几条记录之间的联系。", opened.first)
            assertEquals(listOf(a, b, c), opened.entryIds)
            val conversation = stored(opened.conversationId)
            assertEquals(ConversationKind.ENTRY_DISCUSSION, conversation.kind)
            assertEquals("当前这条", conversation.title)
            assertEquals(a, conversation.entryId)
        }
        // 没了的、进了回收站的那条不附带；当前这条重复出现也只算一次
        container.workspaceRepository.moveToTrash(c)
        val third = start.open(ConversationStart.DiscussTogether(a, listOf(a, 99L, c, b)))!!
        assertEquals(listOf(a, b), third.entryIds)
    }

    @Test fun `organizing always starts a new conversation with the type in the first message`() = runTest {
        val e = entry("记录", "内容")
        val first = start.open(ConversationStart.Organize(e, ArtifactType.LEARNING_SUMMARY))!!
        val second = start.open(ConversationStart.Organize(e, ArtifactType.PROBLEM_ANALYSIS))!!
        assertNotEquals(first.conversationId, second.conversationId)
        assertEquals("请把这条记录整理成“学习总结”。", first.first)
        assertEquals("请把这条记录整理成“问题分析与解决方案”。", second.first)
        assertEquals(listOf(e), first.entryIds)
        val conversation = stored(first.conversationId)
        assertEquals(ConversationKind.ORGANIZE, conversation.kind)
        assertEquals("记录", conversation.title)
        assertEquals(e, conversation.entryId)
    }

    @Test fun `reviews are reused per day and per week`() = runTest {
        val day = start.open(ConversationStart.DayReview(d("2026-12-19")))!!
        assertEquals("12月19日 复盘", stored(day.conversationId).title)
        assertEquals("请根据今天的执行情况生成每日复盘。", day.first)
        assertEquals(emptyList<Long>(), day.entryIds)
        assertEquals(ConversationKind.DAILY_REVIEW, stored(day.conversationId).kind)
        assertEquals(d("2026-12-19"), stored(day.conversationId).refDate)
        assertEquals(day, start.open(ConversationStart.DayReview(d("2026-12-19"))))
        assertNotEquals(day.conversationId, start.open(ConversationStart.DayReview(d("2026-12-20")))!!.conversationId)

        val week = start.open(ConversationStart.WeekReview(d("2026-12-14")))!!
        assertEquals("12月14日–12月20日 复盘", stored(week.conversationId).title)
        assertEquals("请根据这一周的执行情况生成每周复盘。", week.first)
        assertEquals(ConversationKind.WEEKLY_REVIEW, stored(week.conversationId).kind)
        assertEquals(d("2026-12-14"), stored(week.conversationId).refDate)
        assertEquals(week, start.open(ConversationStart.WeekReview(d("2026-12-14"))))
        assertNotEquals(week.conversationId, start.open(ConversationStart.WeekReview(d("2026-12-21")))!!.conversationId)
    }

    @Test fun `the coach conversation is reused and never starts by itself`() = runTest {
        val coach = start.open(ConversationStart.Coach)!!
        assertNull(coach.first)
        assertEquals(emptyList<Long>(), coach.entryIds)
        assertEquals("教练", stored(coach.conversationId).title)
        assertEquals(ConversationKind.COACH, stored(coach.conversationId).kind)
        say(coach.conversationId)
        assertEquals(coach.conversationId, start.open(ConversationStart.Coach)!!.conversationId)
        val fresh = start.open(ConversationStart.Coach, fresh = true)!!
        assertNotEquals(coach.conversationId, fresh.conversationId)
        assertNull(fresh.first)
    }

    @Test fun `a fresh conversation starts again with the first message`() = runTest {
        val e = entry("记录", "内容")
        val first = start.open(ConversationStart.Discuss(e))!!
        say(first.conversationId)
        clock.advance(java.time.Duration.ofSeconds(1))
        val fresh = start.open(ConversationStart.Discuss(e), fresh = true)!!
        assertNotEquals(first.conversationId, fresh.conversationId)
        assertEquals("请和我讨论这条记录。", fresh.first)
        assertEquals(listOf(e), fresh.entryIds)
        // 复盘也一样
        val day = start.open(ConversationStart.DayReview(d("2026-12-19")))!!
        say(day.conversationId)
        clock.advance(java.time.Duration.ofSeconds(1))
        val freshReview = start.open(ConversationStart.DayReview(d("2026-12-19")), fresh = true)!!
        assertNotEquals(day.conversationId, freshReview.conversationId)
        assertEquals("请根据今天的执行情况生成每日复盘。", freshReview.first)
        // 不指定“新对话”时，取最近的那一个：就是刚新开的这个（它自动开口的那句还没发出去）
        assertEquals(fresh, start.open(ConversationStart.Discuss(e)))
    }

    @Test fun `a conversation that already has messages does not start again`() = runTest {
        val day = start.open(ConversationStart.DayReview(d("2026-12-19")))!!
        say(day.conversationId)
        val again = start.open(ConversationStart.DayReview(d("2026-12-19")))!!
        assertEquals(day.conversationId, again.conversationId)
        assertNull(again.first)
        val week = start.open(ConversationStart.WeekReview(d("2026-12-14")))!!
        say(week.conversationId)
        assertNull(start.open(ConversationStart.WeekReview(d("2026-12-14")))!!.first)
    }

    @Test fun `titles follow the rules`() = runTest {
        val e = entry("malloc 笔记", "内容")
        fun at(kind: ConversationKind, title: String) = Conversation(kind = kind, title = title, createdAt = clock.instant(), updatedAt = clock.instant())
        assertEquals("讨论：malloc 笔记", ConversationTitles.display(stored(start.open(ConversationStart.Discuss(e))!!.conversationId)))
        assertEquals("整理：malloc 笔记", ConversationTitles.display(stored(start.open(ConversationStart.Organize(e, ArtifactType.TECH_NOTE))!!.conversationId)))
        assertEquals("12月19日 复盘", ConversationTitles.display(stored(start.open(ConversationStart.DayReview(d("2026-12-19")))!!.conversationId)))
        assertEquals("12月14日–12月20日 复盘", ConversationTitles.display(stored(start.open(ConversationStart.WeekReview(d("2026-12-14")))!!.conversationId)))
        assertEquals("教练", ConversationTitles.display(stored(start.open(ConversationStart.Coach)!!.conversationId)))
        assertEquals("讨论：标题", ConversationTitles.display(at(ConversationKind.ENTRY_DISCUSSION, "标题")))
        assertEquals("整理：标题", ConversationTitles.display(at(ConversationKind.ORGANIZE, "标题")))
        assertEquals("原样", ConversationTitles.display(at(ConversationKind.COACH, "原样")))
        assertEquals("原样", ConversationTitles.display(at(ConversationKind.DAILY_REVIEW, "原样")))
        assertEquals("原样", ConversationTitles.display(at(ConversationKind.WEEKLY_REVIEW, "原样")))
    }

    @Test fun `a missing entry opens nothing`() = runTest {
        assertNull(start.open(ConversationStart.Discuss(99)))
        assertNull(start.open(ConversationStart.Organize(99, ArtifactType.TECH_NOTE)))
        assertNull(start.open(ConversationStart.DiscussTogether(99, emptyList())))
        val trashed = entry("回收站", "内容")
        container.workspaceRepository.moveToTrash(trashed)
        assertNull(start.open(ConversationStart.Discuss(trashed)))
        assertNull(start.open(ConversationStart.Organize(trashed, ArtifactType.TECH_NOTE)))
        assertTrue(conversations.observeAll().first().isEmpty())
    }

    @Test fun `again maps a conversation back to its start`() = runTest {
        val e = entry("记录", "内容")
        fun conversation(kind: ConversationKind, refDate: java.time.LocalDate? = null) =
            Conversation(kind = kind, title = "标题", entryId = e, refDate = refDate, createdAt = clock.instant(), updatedAt = clock.instant())
        assertEquals(ConversationStart.Discuss(e), StartConversation.again(conversation(ConversationKind.ENTRY_DISCUSSION)))
        // 整理：类型取自第一条用户消息；不知道时按技术笔记
        val organized = start.open(ConversationStart.Organize(e, ArtifactType.OPEN_QUESTIONS))!!
        conversations.append(ChatMessage(conversationId = organized.conversationId, role = MessageRole.USER, content = "请把这条记录整理成“待研究问题”。", createdAt = clock.instant()))
        conversations.append(ChatMessage(conversationId = organized.conversationId, role = MessageRole.ASSISTANT, content = "好的", createdAt = clock.instant()))
        assertEquals(ConversationStart.Organize(e, ArtifactType.OPEN_QUESTIONS), StartConversation.again(stored(organized.conversationId), conversations.observe(organized.conversationId).first()))
        // 从入口那边问：它自己去读第一条用户消息
        assertEquals(ConversationStart.Organize(e, ArtifactType.OPEN_QUESTIONS), start.startAgain(stored(organized.conversationId)))
        assertEquals(ConversationStart.Organize(e, ArtifactType.TECH_NOTE), StartConversation.again(conversation(ConversationKind.ORGANIZE)))
        assertEquals(ConversationStart.DayReview(d("2026-12-19")), StartConversation.again(conversation(ConversationKind.DAILY_REVIEW, d("2026-12-19"))))
        assertEquals(ConversationStart.WeekReview(d("2026-12-14")), StartConversation.again(conversation(ConversationKind.WEEKLY_REVIEW, d("2026-12-14"))))
        assertEquals(ConversationStart.Coach, StartConversation.again(conversation(ConversationKind.COACH)))
    }
}
