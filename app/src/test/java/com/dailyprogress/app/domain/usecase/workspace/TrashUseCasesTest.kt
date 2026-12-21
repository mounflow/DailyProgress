package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class TrashUseCasesTest {
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer
    private lateinit var trash: TrashUseCases

    @Before fun setUp() {
        container = createTestContainer(clock)
        trash = TrashUseCases(container.workspaceRepository, container.artifactRepository, clock)
    }
    @After fun tearDown() { container.close() }

    /** 存一条、马上删掉（删除时间就是此刻的时钟） */
    private suspend fun deleteEntry(title: String): Long {
        val now = clock.instant()
        val id = container.workspaceRepository.save(WorkspaceEntry(title = title, content = "正文", createdAt = now, updatedAt = now))
        container.workspaceRepository.moveToTrash(id)
        return id
    }

    private suspend fun deleteArtifact(title: String): Long {
        val now = clock.instant()
        val id = container.artifactRepository.save(Artifact(title = title, content = "正文", type = ArtifactType.TECH_NOTE, createdAt = now, updatedAt = now))
        container.artifactRepository.moveToTrash(id)
        return id
    }

    @Test fun `deleted entries and artifacts are listed until restored`() = runTest {
        val entry = deleteEntry("删掉的记录")
        val artifact = deleteArtifact("删掉的成果")
        val state = trash.observe().first()
        assertEquals(listOf("删掉的记录"), state.entries.map { EntryRules.displayName(it.title, it.content) })
        assertEquals(listOf(artifact), state.artifacts.map { it.id })
        assertEquals(clock.instant(), state.now)

        trash.restoreEntry(entry)
        trash.restoreArtifact(artifact)
        val after = trash.observe().first()
        assertTrue(after.entries.isEmpty())
        assertTrue(after.artifacts.isEmpty())
        assertEquals(1, container.workspaceRepository.observeEntries().first().size)
        assertEquals(1, container.artifactRepository.observeArtifacts().first().size)
    }

    @Test fun `destroying removes them for good`() = runTest {
        val entry = deleteEntry("删掉的记录")
        val artifact = deleteArtifact("删掉的成果")
        trash.destroyEntry(entry)
        trash.destroyArtifact(artifact)
        val after = trash.observe().first()
        assertTrue(after.entries.isEmpty())
        assertTrue(after.artifacts.isEmpty())
        assertTrue(container.workspaceRepository.observeEntries().first().isEmpty())
        assertTrue(container.artifactRepository.observeArtifacts().first().isEmpty())
        assertNull(container.workspaceRepository.get(entry))
    }

    @Test fun `clear empties both lists and leaves what is not in the trash`() = runTest {
        deleteEntry("删掉的记录一")
        deleteEntry("删掉的记录二")
        deleteArtifact("删掉的成果")
        val now = clock.instant()
        container.workspaceRepository.save(WorkspaceEntry(title = "还在的", content = "正文", createdAt = now, updatedAt = now))
        trash.clear()
        val after = trash.observe().first()
        assertTrue(after.entries.isEmpty())
        assertTrue(after.artifacts.isEmpty())
        assertEquals(listOf("还在的"), container.workspaceRepository.observeEntries().first().map { it.title })
    }

    @Test fun `purging removes what was deleted more than thirty days ago and keeps the rest`() = runTest {
        // 这些删在“现在”的 30 天零 1 毫秒之前
        val old = deleteEntry("多一毫秒")
        val oldArtifact = deleteArtifact("旧的成果")
        clock.advance(Duration.ofMillis(1))
        // 这些恰好删在 30 天前：留着
        val edge = deleteEntry("恰好三十天")
        val edgeArtifact = deleteArtifact("恰好三十天的成果")
        clock.advance(Duration.ofDays(30))
        val fresh = deleteEntry("刚删的")
        container.workspaceRepository.save(WorkspaceEntry(title = "没删的", content = "正文", createdAt = clock.instant(), updatedAt = clock.instant()))

        assertEquals(2, trash.purgeExpired())

        val after = trash.observe().first()
        assertEquals(setOf(edge, fresh), after.entries.map { it.id }.toSet())
        assertEquals(listOf(edgeArtifact), after.artifacts.map { it.id })
        assertNull(container.workspaceRepository.get(old))
        assertEquals(listOf("没删的"), container.workspaceRepository.observeEntries().first().map { it.title })   // 清理只动回收站里的
    }

    @Test fun `purging again removes nothing`() = runTest {
        deleteEntry("刚删的")
        assertEquals(0, trash.purgeExpired())
        clock.advance(Duration.ofDays(30).plusMillis(1))
        assertEquals(1, trash.purgeExpired())
        assertEquals(0, trash.purgeExpired())
    }

    @Test fun `days left counts a partial day as a day and never goes below zero`() {
        val now = Instant.parse("2026-12-21T08:00:00Z")
        assertEquals(30, TrashUseCases.daysLeft(now.minus(Duration.ofMinutes(1)), now))
        assertEquals(30, TrashUseCases.daysLeft(now, now))
        // 还剩不到一天，也算一天
        assertEquals(1, TrashUseCases.daysLeft(now.minus(Duration.ofDays(29).plusHours(1)), now))
        assertEquals(1, TrashUseCases.daysLeft(now.minus(Duration.ofDays(29)), now))
        assertEquals(0, TrashUseCases.daysLeft(now.minus(Duration.ofDays(30)), now))
        assertEquals(1, TrashUseCases.daysLeft(now.minus(Duration.ofDays(30).minusMillis(1)), now))
        assertEquals(0, TrashUseCases.daysLeft(now.minus(Duration.ofDays(40)), now))
    }
}
