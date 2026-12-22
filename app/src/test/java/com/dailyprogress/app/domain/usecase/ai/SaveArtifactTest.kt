package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
class SaveArtifactTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = runBlocking { createAiContainer(clock) } }
    @After fun tearDown() { container.close() }

    private val save get() = container.saveArtifact
    private val chats get() = container.chatUseCases

    private suspend fun entry(title: String): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = "正文", createdAt = now, updatedAt = now))
    }

    private suspend fun open(start: ConversationStart): Long = container.startConversation.open(start)!!.conversationId

    private suspend fun reply(conversationId: Long, text: String, attached: List<Long>): Long {
        val send = chats.prepareSend(conversationId, "看看", attached.map { container.attachmentSource.entry(it)!! })
        return chats.finishReply(send, text, MessageStatus.OK)
    }

    private suspend fun artifact(id: Long) = container.artifactRepository.get(id)!!

    @Test fun `sources are every entry attached up to that reply`() = runTest(main.dispatcher) {
        val a = entry("一")
        val b = entry("二")
        val c = entry("三")
        val conversation = open(ConversationStart.Coach)
        val first = reply(conversation, "回答", listOf(a, b))
        val id = save.save(conversation, first, "我的成果", ArtifactType.KEY_POINTS)
        val saved = artifact(id)
        assertEquals(listOf(a, b), saved.sourceEntryIds)
        assertEquals("回答", saved.content)
        assertEquals("我的成果", saved.title)
        assertEquals(ArtifactType.KEY_POINTS, saved.type)
        assertEquals(conversation, saved.conversationId)
        assertNull(saved.sourceStart)
        assertNull(saved.sourceEnd)
        // 之后又附带了一条：早先那条回复的来源还是当时附带的
        val later = reply(conversation, "回答二", listOf(c))
        assertEquals(listOf(a, b, c), artifact(save.save(conversation, later, "后来的", ArtifactType.KEY_POINTS)).sourceEntryIds)
        // 来源记录删了，成果还在
        container.workspaceRepository.destroy(a)
        assertEquals("我的成果", artifact(id).title)
    }

    @Test fun `review artifacts remember their day or week`() = runTest(main.dispatcher) {
        val day = open(ConversationStart.DayReview(d("2026-12-19")))
        container.conversationRepository.append(
            ChatMessage(conversationId = day, role = MessageRole.USER, content = "复盘", attachments = listOf(Attachment("dayStats", date = "2026-12-19")), createdAt = clock.instant()),
        )
        val daily = save.save(day, container.conversationRepository.observe(day).first()!!.messages.single().id, "每日复盘", ArtifactType.DAILY_REVIEW)
        assertEquals(d("2026-12-19") to d("2026-12-19"), artifact(daily).let { it.sourceStart to it.sourceEnd })
        assertTrue(artifact(daily).sourceEntryIds.isEmpty())

        val week = open(ConversationStart.WeekReview(d("2026-12-14")))
        container.conversationRepository.append(
            ChatMessage(conversationId = week, role = MessageRole.USER, content = "复盘", attachments = listOf(Attachment("periodStats", from = "2026-12-14", to = "2026-12-20")), createdAt = clock.instant()),
        )
        val weekly = save.save(week, container.conversationRepository.observe(week).first()!!.messages.single().id, "每周复盘", ArtifactType.WEEKLY_REVIEW)
        assertEquals(d("2026-12-14") to d("2026-12-20"), artifact(weekly).let { it.sourceStart to it.sourceEnd })
    }

    @Test fun `the default title is the first line without markup and at most 100 characters`() {
        assertEquals("标题", save.defaultTitle("## 标题\n正文第一行\n正文第二行"))
        assertEquals("加粗的标题", save.defaultTitle("\n\n**加粗的标题**\n\n正文"))
        assertEquals("要点", save.defaultTitle("* 要点"))
        assertEquals(null, save.defaultTitle("   \n\n "))
        assertEquals(null, save.defaultTitle(""))
        assertEquals("字".repeat(100), save.defaultTitle("字".repeat(150)))
        val emoji = save.defaultTitle("🔑".repeat(150))!!
        assertEquals(100, emoji.codePointCount(0, emoji.length))
    }

    @Test fun `the default type follows the conversation`() {
        fun of(kind: ConversationKind) = Conversation(kind = kind, title = "标题", createdAt = clock.instant(), updatedAt = clock.instant())
        assertEquals(ArtifactType.LEARNING_SUMMARY, save.defaultType(of(ConversationKind.ORGANIZE), ArtifactType.LEARNING_SUMMARY))
        assertEquals(ArtifactType.TECH_NOTE, save.defaultType(of(ConversationKind.ORGANIZE), null))
        assertEquals(ArtifactType.DAILY_REVIEW, save.defaultType(of(ConversationKind.DAILY_REVIEW), null))
        assertEquals(ArtifactType.WEEKLY_REVIEW, save.defaultType(of(ConversationKind.WEEKLY_REVIEW), null))
        assertEquals(ArtifactType.KEY_POINTS, save.defaultType(of(ConversationKind.COACH), null))
        assertEquals(ArtifactType.KEY_POINTS, save.defaultType(of(ConversationKind.ENTRY_DISCUSSION), ArtifactType.TECH_NOTE))
    }

    @Test fun `an artifact remembers which conversation it came from`() = runTest(main.dispatcher) {
        val conversation = open(ConversationStart.Coach)
        val reply = reply(conversation, "回答", emptyList())
        val id = save.save(conversation, reply, "成果", ArtifactType.KEY_POINTS)
        assertEquals(conversation, artifact(id).conversationId)
        // 对话删了，成果留着，只是不再指向它
        chats.delete(conversation)
        assertEquals("成果", artifact(id).title)
        assertNull(artifact(id).conversationId)
    }

    @Test fun `a blank title is refused`() = runTest(main.dispatcher) {
        val conversation = open(ConversationStart.Coach)
        val reply = reply(conversation, "回答", emptyList())
        for (title in listOf("", "   ")) {
            try {
                save.save(conversation, reply, title, ArtifactType.KEY_POINTS)
                fail("应该拒绝：$title")
            } catch (e: IllegalArgumentException) {
            }
        }
        assertTrue(container.artifactRepository.observeArtifacts().first().isEmpty())
    }
}
