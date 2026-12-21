package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class ObserveEntryDetailTest {
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun entry(title: String, content: String, category: String? = null, tags: List<String> = emptyList()): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, category = category, tags = tags, createdAt = now, updatedAt = now))
    }

    private suspend fun artifact(title: String, sources: List<Long>, type: ArtifactType = ArtifactType.TECH_NOTE): Long {
        val now = clock.instant()
        return container.artifactRepository.save(Artifact(title = title, content = "正文", type = type, sourceEntryIds = sources, createdAt = now, updatedAt = now))
    }

    private suspend fun conversation(title: String, entryId: Long, messages: Int): Long {
        val dao = container.database.aiDao()
        val now = clock.instant().toEpochMilli()
        val id = dao.insertConversation(AiConversationEntity(kind = "ENTRY_DISCUSSION", title = title, entryId = entryId, refDate = null, createdAt = now, updatedAt = now))
        repeat(messages) { dao.insertMessage(AiMessageEntity(conversationId = id, role = "USER", content = "第 $it 句", attachments = null, status = "OK", createdAt = now)) }
        return id
    }

    private fun observe() = ObserveEntryDetail(container.workspaceRepository, container.artifactRepository, container.conversationRepository)

    @Test fun `related entries, artifacts and conversations are loaded together`() = runTest {
        val a = entry("讲 malloc 的笔记", "C语言里 malloc 和 free 要成对", category = "技术", tags = listOf("C语言"))
        val b = entry("相关的一条", "free 和 malloc", tags = listOf("C语言"))        // 有共同的标签
        entry("无关的", "完全不相干的生活琐事", category = "生活")
        artifact("这条的成果", listOf(a))
        artifact("别人的成果", listOf(b))
        val c1 = conversation("讨论一", a, 2)
        conversation("讨论二", a, 4)
        conversation("别的记录的", b, 9)

        val data = observe().observe(a).first()
        assertNotNull(data)
        assertEquals("讲 malloc 的笔记", data!!.entry.title)
        assertEquals(listOf("相关的一条"), data.related.map { it.entry.title })
        assertEquals(listOf("C语言"), data.related.single().hits.tags)
        assertEquals(listOf("这条的成果"), data.artifacts.map { it.title })
        assertEquals(listOf("讨论二" to 4, "讨论一" to 2), data.conversations.map { it.conversation.title to it.messageCount })   // 新的在前
        assertEquals(c1, data.conversations.last().conversation.id)
        assertEquals(ConversationKind.ENTRY_DISCUSSION, data.conversations.first().conversation.kind)
    }

    @Test fun `a trashed entry is not found`() = runTest {
        val a = entry("a", "一")
        container.workspaceRepository.moveToTrash(a)
        assertNull(observe().observe(a).first())
        assertNull(observe().observe(99).first())
    }

    @Test fun `a change reaches the detail`() = runTest {
        val a = entry("a", "一", tags = listOf("x"))
        val b = entry("b", "二", tags = listOf("x"))
        val useCase = observe()
        assertEquals(listOf("b"), useCase.observe(a).first()!!.related.map { it.entry.title })
        container.workspaceRepository.moveToTrash(b)
        org.junit.Assert.assertTrue(useCase.observe(a).first()!!.related.isEmpty())
    }

}
