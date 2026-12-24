package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class ArtifactRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ArtifactRepository
    private val clock = com.dailyprogress.app.testutil.MutableClock(Instant.parse("2026-12-21T08:00:00Z"))

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ArtifactRepositoryImpl(db.aiDao(), db.syncDao(), clock)
    }
    @After fun tearDown() { db.close() }

    /** 存一个成果，时钟往前走一分钟。返回 id */
    private fun add(title: String, sources: List<Long> = listOf(1L), advance: Duration = Duration.ofMinutes(1)): Long {
        clock.advance(advance)
        val now = clock.instant()
        return runBlocking { repo.save(Artifact(title = title, content = "内容 $title", type = ArtifactType.TECH_NOTE, sourceEntryIds = sources, createdAt = now, updatedAt = now)) }
    }
    private fun active() = runBlocking { repo.observeArtifacts().first() }
    private fun trash() = runBlocking { repo.observeTrash().first() }
    private fun get(id: Long) = runBlocking { repo.get(id) }

    @Test fun `artifacts are listed newest first and keep their sources`() {
        add("一")
        val second = add("二", sources = listOf(1L, 5L))
        assertEquals(listOf("二", "一"), active().map { it.title })
        val stored = get(second)!!
        assertEquals(listOf(1L, 5L), stored.sourceEntryIds)
        assertEquals(ArtifactType.TECH_NOTE, stored.type)
        assertEquals("内容 二", stored.content)
        assertNull(stored.deletedAt)
        assertEquals(listOf("二", "一"), runBlocking { repo.artifactsOf(1L).first() }.map { it.title })
        assertEquals(listOf("二"), runBlocking { repo.artifactsOf(5L).first() }.map { it.title })
        assertTrue(runBlocking { repo.artifactsOf(9L).first() }.isEmpty())
    }

    @Test fun `editing keeps the created time and moves the updated time`() {
        val created = clock.instant()
        val id = add("旧标题", advance = Duration.ZERO)
        clock.advance(Duration.ofHours(2))
        runBlocking { repo.save(get(id)!!.copy(title = " 新标题 ", content = "新内容", updatedAt = clock.instant())) }
        val after = get(id)!!
        assertEquals(1, active().size)
        assertEquals("新标题", after.title)
        assertEquals("新内容", after.content)
        assertEquals(created, after.createdAt)
        assertEquals(clock.instant(), after.updatedAt)
    }

    @Test fun `an artifact without a title is rejected`() {
        val error = assertFailsWith<IllegalArgumentException> {
            runBlocking { repo.save(Artifact(title = "  ", content = "内容", type = ArtifactType.KEY_POINTS, createdAt = clock.instant(), updatedAt = clock.instant())) }
        }
        assertEquals("成果要有个标题", error.message)
        assertTrue(active().isEmpty())
    }

    @Test fun `trash, restore and purge work like entries`() {
        val old = add("旧的")
        val fresh = add("刚删的")
        val alive = add("没删的")
        runBlocking { repo.moveToTrash(old) }
        clock.advance(Duration.ofDays(1))
        runBlocking { repo.moveToTrash(fresh) }
        assertEquals(listOf("刚删的", "旧的"), trash().map { it.title })
        assertEquals(listOf("没删的"), active().map { it.title })
        assertNull(runBlocking { repo.observeArtifact(old).first() })
        assertEquals(1, runBlocking { repo.destroyOlderThan(clock.instant()) })
        assertNull(get(old))
        assertNotNull(get(fresh))
        assertNotNull(get(alive))
        runBlocking { repo.restore(fresh) }
        assertTrue(trash().isEmpty())
        // 回来以后还是按创建时间排（“没删的”建得晚，在前）
        assertEquals(listOf("没删的", "刚删的"), active().map { it.title })
        runBlocking { repo.moveToTrash(alive) }
        assertEquals(1, runBlocking { repo.destroyAllTrash() })
        assertNull(get(alive))
        assertNotNull(get(fresh))
    }

    @Test fun `deleting an entry does not touch its artifacts, and the artifact still points to it`() = runBlocking {
        val container = createTestContainer(clock)
        try {
            val now = clock.instant()
            val entryId = container.workspaceRepository.save(WorkspaceEntry(title = "记录", content = "正文", createdAt = now, updatedAt = now))
            val artifactId = container.artifactRepository.save(Artifact(title = "成果", content = "内容", type = ArtifactType.PROBLEM_ANALYSIS, sourceEntryIds = listOf(entryId), createdAt = now, updatedAt = now))
            container.workspaceRepository.moveToTrash(entryId)
            container.workspaceRepository.destroy(entryId)
            val artifact = container.artifactRepository.get(artifactId)!!
            assertEquals(listOf(entryId), artifact.sourceEntryIds)
            assertTrue(container.artifactRepository.observeArtifacts().first().any { it.id == artifactId })
        } finally {
            container.database.close()
        }
    }
}
