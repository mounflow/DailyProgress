package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import com.dailyprogress.app.testutil.MutableClock

@RunWith(RobolectricTestRunner::class)
class ConversationRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ConversationRepository
    private val t0 = Instant.parse("2026-12-21T08:00:00Z").toEpochMilli()
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ConversationRepositoryImpl(db.aiDao(), db.syncDao(), clock)
    }
    @After fun tearDown() { db.close() }

    private suspend fun conversation(kind: String, title: String, entryId: Long?, updatedAt: Long): Long =
        db.aiDao().insertConversation(AiConversationEntity(kind = kind, title = title, entryId = entryId, refDate = null, createdAt = t0, updatedAt = updatedAt))

    private suspend fun message(conversationId: Long, text: String): Long =
        db.aiDao().insertMessage(AiMessageEntity(conversationId = conversationId, role = "USER", content = text, attachments = null, status = "OK", createdAt = t0))

    @Test fun `conversations of an entry come newest first with their message counts`() = runBlocking {
        val older = conversation("ENTRY_DISCUSSION", "旧的", 7, t0)
        val newer = conversation("ORGANIZE", "新的", 7, t0 + 1000)
        message(newer, "请和我讨论这条记录。")
        message(newer, "我理解你卡住的地方……")
        message(older, "你好")
        val list = repo.conversationsOf(7).first()
        assertEquals(listOf("新的", "旧的"), list.map { it.conversation.title })
        assertEquals(listOf(2, 1), list.map { it.messageCount })
        assertEquals(listOf(ConversationKind.ORGANIZE, ConversationKind.ENTRY_DISCUSSION), list.map { it.conversation.kind })
        assertEquals(7L, list.first().conversation.entryId)
    }

    @Test fun `a new message changes the count`() = runBlocking {
        val id = conversation("COACH", "教练", 7, t0)
        assertEquals(listOf(0), repo.conversationsOf(7).first().map { it.messageCount })
        message(id, "第一句")
        assertEquals(listOf(1), repo.conversationsOf(7).first().map { it.messageCount })
    }

    @Test fun `other entries' conversations are not listed`() = runBlocking {
        conversation("ENTRY_DISCUSSION", "别的记录的", 8, t0)
        conversation("DAILY_REVIEW", "12月19日 复盘", null, t0)
        assertTrue(repo.conversationsOf(7).first().isEmpty())
    }
    private fun at(millis: Long) = Instant.ofEpochMilli(millis)

    @Test fun `appending a message moves the conversation to the top`() = runBlocking {
        val old = conversation("ENTRY_DISCUSSION", "旧的", 7, t0)
        conversation("COACH", "新的", null, t0 + 1000)
        assertEquals(listOf("新的", "旧的"), repo.observeAll().first().map { it.conversation.title })
        repo.append(ChatMessage(conversationId = old, role = MessageRole.USER, content = "你好", createdAt = at(t0 + 5000)))
        val all = repo.observeAll().first()
        assertEquals(listOf("旧的", "新的"), all.map { it.conversation.title })
        assertEquals(listOf(1, 0), all.map { it.messageCount })
        assertEquals(at(t0 + 5000), all.first().conversation.updatedAt)
    }

    @Test fun `replacing content keeps the id`() = runBlocking {
        val id = conversation("ORGANIZE", "整理", 7, t0)
        val reply = repo.append(ChatMessage(conversationId = id, role = MessageRole.ASSISTANT, content = "半截", status = MessageStatus.INTERRUPTED, createdAt = at(t0)))
        repo.replaceContent(reply, "完整的回复", MessageStatus.OK)
        val stored = repo.observe(id).first()!!.messages.single()
        assertEquals(reply, stored.id)
        assertEquals("完整的回复", stored.content)
        assertEquals(MessageStatus.OK, stored.status)
    }

    @Test fun `deleting a conversation removes its messages and keeps artifacts`() = runBlocking {
        val id = conversation("ORGANIZE", "整理", 7, t0)
        val first = message(id, "回复")
        val artifact = db.aiDao().insertArtifact(AiArtifactEntity(title = "成果", content = "正文", artifactType = "TECH_NOTE", sourceEntryIds = null, sourceStart = null, sourceEnd = null, conversationId = id, createdAt = t0, updatedAt = t0, deletedAt = null))
        repo.delete(id)
        assertEquals(null, db.aiDao().message(first))
        assertEquals(null, repo.observe(id).first())
        assertTrue(repo.observeAll().first().isEmpty())
        assertEquals(null, db.aiDao().getArtifact(artifact)!!.conversationId)
    }

    @Test fun `observe gives the conversation with its messages in order, or null once deleted`() = runBlocking {
        val id = conversation("ENTRY_DISCUSSION", "讨论", 7, t0)
        message(id, "第一句")
        message(id, "第二句")
        val detail = repo.observe(id).first()!!
        assertEquals(id, detail.conversation.id)
        assertEquals(7L, detail.conversation.entryId)
        assertEquals(listOf("第一句", "第二句"), detail.messages.map { it.content })
        assertTrue(detail.messages.all { it.status == MessageStatus.OK && it.attachments.isEmpty() })
        repo.delete(id)
        assertEquals(null, repo.observe(id).first())
        assertEquals(null, repo.observe(99).first())
    }
}
