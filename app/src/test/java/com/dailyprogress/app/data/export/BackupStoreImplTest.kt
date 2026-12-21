package com.dailyprogress.app.data.export

import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.data.db.entity.PlanConfigColumns
import com.dailyprogress.app.data.db.entity.PlanEntity
import com.dailyprogress.app.data.db.entity.PlanRevisionEntity
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.data.db.entity.TaskEntity
import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.model.BackupConfig
import com.dailyprogress.app.model.BackupPlan
import com.dailyprogress.app.model.BackupProgressLog
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import com.dailyprogress.app.model.BackupData
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class BackupStoreImplTest {
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer
    private lateinit var db: AppDatabase
    private lateinit var store: BackupStoreImpl

    @Before fun setUp() {
        container = createTestContainer(clock)
        db = container.database
        store = BackupStoreImpl(db, clock)
    }
    @After fun tearDown() { container.close() }

    private val config = PlanConfigColumns(scheduleType = "WEEKLY_DAYS", weekDays = 31, timesPerWeek = null, valueType = "COUNT", unit = "个", targetValue = 100.0, endDate = null, totalTarget = null, status = "ACTIVE")
    private val attachments = listOf(Attachment("entry", id = 5, title = "标题", chars = 12, truncated = false), Attachment("dayStats", date = "2026-12-19"))
    private val attachmentsJson = Json.encodeToString(ListSerializer(Attachment.serializer()), attachments)

    /** 八张表都造上，含回收站里的 */
    private suspend fun seed() {
        db.planDao().insert(PlanEntity(id = 1, title = "俯卧撑", startDate = 20800, config = config, createdAt = 1000, updatedAt = 2000))
        db.planDao().insert(PlanEntity(id = 2, title = "已结束的", startDate = 20700, config = config.copy(status = "ENDED", scheduleType = "WEEKLY_TIMES", timesPerWeek = 3, valueType = "DURATION", unit = "分钟", endDate = 20900, totalTarget = 6000.0), createdAt = 900, updatedAt = 2100))
        db.planDao().insertRevision(PlanRevisionEntity(id = 1, planId = 1, effectiveFrom = 20810, config = config.copy(status = "PAUSED")))
        db.progressDao().upsert(ProgressLogEntity(planId = 1, date = 20800, value = 20.0, updatedAt = 3000))
        db.progressDao().upsert(ProgressLogEntity(planId = 1, date = 20801, value = null, updatedAt = 3001))
        db.taskDao().insert(TaskEntity(id = 1, title = "读十页书", date = 20800, doneAt = 4000, createdAt = 3500, position = 0))
        db.taskDao().insert(TaskEntity(id = 2, title = "", date = 20800, doneAt = null, createdAt = 3501, position = 1))
        db.workspaceDao().insert(WorkspaceEntryEntity(id = 5, title = "标题", content = "正文", category = "技术", tags = """["C语言","Linux"]""", createdAt = 5000, updatedAt = 5001, deletedAt = null))
        db.workspaceDao().insert(WorkspaceEntryEntity(id = 6, title = null, content = "回收站里的", category = null, tags = "[]", createdAt = 5000, updatedAt = 5001, deletedAt = 6000))
        db.aiDao().insertConversation(AiConversationEntity(id = 1, kind = "ENTRY_DISCUSSION", title = "讨论", entryId = 5, refDate = null, createdAt = 8000, updatedAt = 8000))
        db.aiDao().insertConversation(AiConversationEntity(id = 2, kind = "WEEKLY_REVIEW", title = "周复盘", entryId = null, refDate = 20815, createdAt = 8100, updatedAt = 8100))
        db.aiDao().insertMessage(AiMessageEntity(id = 1, conversationId = 1, role = "USER", content = "你好", attachments = attachmentsJson, status = "OK", createdAt = 9000))
        db.aiDao().insertMessage(AiMessageEntity(id = 2, conversationId = 1, role = "ASSISTANT", content = "写了一半", attachments = null, status = "INTERRUPTED", createdAt = 9001))
        db.aiDao().insertArtifact(AiArtifactEntity(id = 1, title = "成果", content = "内容", artifactType = "TECH_NOTE", sourceEntryIds = "[5,6]", sourceStart = 20800, sourceEnd = 20807, conversationId = 1, createdAt = 7000, updatedAt = 7000, deletedAt = null))
        db.aiDao().insertArtifact(AiArtifactEntity(id = 2, title = "回收站里的成果", content = "内容", artifactType = "WEEKLY_REVIEW", sourceEntryIds = null, sourceStart = null, sourceEnd = null, conversationId = null, createdAt = 7000, updatedAt = 7000, deletedAt = 7100))
    }

    @Test fun `everything comes back after a replace`() = runTest {
        seed()
        val data = store.readAll()
        assertEquals("DailyProgress", data.app)
        assertEquals(1, data.schemaVersion)
        assertEquals("2026-12-21T08:00:00Z", data.exportedAt)
        assertEquals(listOf(1L, 2L), data.plans.map { it.id })
        assertEquals("俯卧撑", data.plans.first().title)
        assertEquals(20800L, data.plans.first().startDate)
        assertEquals(BackupConfig("WEEKLY_DAYS", 31, null, "COUNT", "个", 100.0, null, null, "ACTIVE"), data.plans.first().config)
        assertEquals(6000.0, data.plans.last().config.totalTarget!!, 0.0)
        assertEquals(20900L, data.plans.last().config.endDate)
        assertEquals(listOf(1L to 20810L), data.planRevisions.map { it.id to it.effectiveFrom })
        assertEquals("PAUSED", data.planRevisions.single().config.status)
        assertEquals(listOf(20800L to 20.0, 20801L to null), data.progressLogs.map { it.date to it.value })
        assertEquals(listOf("读十页书", ""), data.tasks.map { it.title })
        assertEquals(4000L, data.tasks.first().doneAt)
        assertNull(data.tasks.last().doneAt)
        assertEquals(listOf(5L, 6L), data.entries.map { it.id })
        assertEquals(listOf("C语言", "Linux"), data.entries.first().tags)
        assertEquals(6000L, data.entries.last().deletedAt)
        assertEquals(listOf(1L, 2L), data.artifacts.map { it.id })
        assertEquals(listOf(5L, 6L), data.artifacts.first().sourceEntryIds)
        assertEquals(20807L, data.artifacts.first().sourceEnd)
        assertEquals(7100L, data.artifacts.last().deletedAt)
        assertEquals(listOf("ENTRY_DISCUSSION", "WEEKLY_REVIEW"), data.conversations.map { it.kind })
        assertEquals(5L, data.conversations.first().entryId)
        assertEquals(20815L, data.conversations.last().refDate)
        assertEquals(listOf("USER", "ASSISTANT"), data.messages.map { it.role })
        assertEquals(attachments, data.messages.first().attachments)
        assertEquals(emptyList<Attachment>(), data.messages.last().attachments)
        assertEquals("INTERRUPTED", data.messages.last().status)

        db.clearAllTables()
        assertTrue(store.readAll().entries.isEmpty())
        assertTrue(store.readAll().plans.isEmpty())

        store.replaceAll(data)

        assertEquals(data, store.readAll())
        // 存回文本列里的还是 JSON 数组
        assertEquals(attachments, Json.decodeFromString(ListSerializer(Attachment.serializer()), db.aiDao().message(1)!!.attachments!!))
        assertEquals(listOf("C语言", "Linux"), Json.decodeFromString(ListSerializer(String.serializer()), db.workspaceDao().get(5)!!.tags))
        assertEquals(listOf(5L, 6L), Json.decodeFromString(ListSerializer(Long.serializer()), db.aiDao().getArtifact(1)!!.sourceEntryIds!!))
        // 界面那边读出来也一样
        assertEquals(listOf("标题"), container.workspaceRepository.observeEntries().first().map { it.title })
        assertEquals(1, container.workspaceRepository.observeTrash().first().size)
        assertEquals(1, container.artifactRepository.observeArtifacts().first().size)
    }

    @Test fun `a replace that fails halfway leaves the data as it was`() = runTest {
        seed()
        val data = store.readAll()
        // 校验会拦下重复的（计划，日期）；这里绕过校验直接写，看事务回不回滚
        val broken = data.copy(
            plans = data.plans + BackupPlan(3, "新来的", 20800, 1, 2, data.plans.first().config),
            progressLogs = listOf(BackupProgressLog(1, 20800, 1.0, 1), BackupProgressLog(1, 20800, 2.0, 2)),
        )
        assertTrue(runCatching { store.replaceAll(broken) }.isFailure)
        assertEquals(data, store.readAll())                     // 一点没变
    }

    @Test fun `an empty database exports empty lists and an empty backup empties it`() = runTest {
        assertTrue(store.readAll().entries.isEmpty())
        seed()
        store.replaceAll(store.readAll().let { BackupData(it.app, it.schemaVersion, it.exportedAt) })
        val after = store.readAll()
        assertTrue(after.plans.isEmpty() && after.tasks.isEmpty() && after.entries.isEmpty() && after.artifacts.isEmpty() && after.conversations.isEmpty() && after.messages.isEmpty())
    }
}
