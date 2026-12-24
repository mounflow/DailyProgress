package com.dailyprogress.app.data.repository

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.sync.SyncKeys
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class SyncTombstoneTest {
    private val clock = MutableClock(Instant.parse("2026-12-25T08:00:00Z"))
    private lateinit var container: AppContainer
    private val day = LocalDate.of(2026, 12, 25)

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun keys(): Set<String> = container.database.syncDao().all().map { it.key }.toSet()

    @Test fun `hard deletes leave tombstone keys and undo removes them`() = runBlocking {
        val planId = container.planRepository.create(
            PlanInput("俯卧撑", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 10.0), day,
        )
        val planCreated = container.database.planDao().get(planId)!!.createdAt
        container.progressRepository.save(planId, day, 10.0)
        container.progressRepository.delete(planId, day)
        assertTrue(SyncKeys.progress(planCreated, day.toEpochDay()) in keys())

        val taskId = container.taskRepository.add("临时任务", day)
        val task = container.taskRepository.get(taskId)!!
        clock.advance(Duration.ofMinutes(1))
        container.taskRepository.delete(taskId)
        val taskKey = SyncKeys.task(task.createdAt.toEpochMilli())
        assertTrue(taskKey in keys())
        container.taskRepository.restore(task)               // 撤销删除：标记也删掉
        assertFalse(taskKey in keys())
        assertTrue(container.taskRepository.get(taskId) != null)

        val now = clock.instant()
        val convId = container.conversationRepository.create(Conversation(kind = ConversationKind.COACH, title = "教练", createdAt = now, updatedAt = now))
        val conv = container.database.aiDao().conversation(convId)!!
        container.conversationRepository.delete(convId)
        assertTrue(SyncKeys.conversation(conv.createdAt) in keys())

        container.planRepository.delete(planId)
        assertTrue(SyncKeys.plan(planCreated) in keys())
    }

    @Test fun `trash updates updatedAt and permanent deletion leaves tombstones`() = runBlocking {
        val now = clock.instant()
        val entryId = container.workspaceRepository.save(WorkspaceEntry(title = "记录", content = "正文", createdAt = now, updatedAt = now))
        val entry = container.workspaceRepository.get(entryId)!!
        clock.advance(Duration.ofMinutes(1))
        container.workspaceRepository.moveToTrash(entryId)
        val trashed = container.database.workspaceDao().get(entryId)!!
        assertEquals(clock.millis(), trashed.deletedAt)
        assertEquals(clock.millis(), trashed.updatedAt)      // 进回收站也要更新 updatedAt，另一台才知道
        clock.advance(Duration.ofMinutes(1))
        container.workspaceRepository.restore(entryId)
        val restored = container.database.workspaceDao().get(entryId)!!
        assertEquals(null, restored.deletedAt)
        assertEquals(clock.millis(), restored.updatedAt)
        container.workspaceRepository.moveToTrash(entryId)
        container.workspaceRepository.destroy(entryId)
        assertTrue(SyncKeys.entry(entry.createdAt.toEpochMilli()) in keys())

        val artifactId = container.artifactRepository.save(
            Artifact(title = "成果", content = "内容", type = ArtifactType.TECH_NOTE, createdAt = clock.instant(), updatedAt = clock.instant()),
        )
        val artifact = container.artifactRepository.get(artifactId)!!
        container.artifactRepository.moveToTrash(artifactId)
        container.artifactRepository.destroyAllTrash()
        assertTrue(SyncKeys.artifact(artifact.createdAt.toEpochMilli()) in keys())

        val oldArtifact = container.artifactRepository.save(
            Artifact(title = "旧成果", content = "内容", type = ArtifactType.TECH_NOTE, createdAt = clock.instant(), updatedAt = clock.instant()),
        )
        val old = container.artifactRepository.get(oldArtifact)!!
        container.artifactRepository.moveToTrash(oldArtifact)
        clock.advance(Duration.ofDays(31))
        assertEquals(1, container.artifactRepository.destroyOlderThan(clock.instant()))
        assertTrue(SyncKeys.artifact(old.createdAt.toEpochMilli()) in keys())
    }

    @Test fun `backup round trip keeps tombstones and task updatedAt`() = runBlocking {
        val taskId = container.taskRepository.add("任务", day)
        val task = container.database.taskDao().get(taskId)!!
        container.taskRepository.delete(taskId)
        val backup = container.backupStore.readAll()
        assertTrue(backup.tombstones.any { it.key == SyncKeys.task(task.createdAt) })
        assertEquals(0, backup.tasks.size)
        container.backupStore.replaceAll(backup)
        assertEquals(backup.tombstones, container.backupStore.readAll().tombstones)
    }
}
