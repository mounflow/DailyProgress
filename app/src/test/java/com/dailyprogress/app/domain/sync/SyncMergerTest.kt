package com.dailyprogress.app.domain.sync

import com.dailyprogress.app.model.BackupArtifact
import com.dailyprogress.app.model.BackupConfig
import com.dailyprogress.app.model.BackupConversation
import com.dailyprogress.app.model.BackupData
import com.dailyprogress.app.model.BackupEntry
import com.dailyprogress.app.model.BackupMessage
import com.dailyprogress.app.model.BackupPlan
import com.dailyprogress.app.model.BackupPlanRevision
import com.dailyprogress.app.model.BackupProgressLog
import com.dailyprogress.app.model.BackupTask
import com.dailyprogress.app.model.BackupTombstone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergerTest {
    private fun config(target: Double = 10.0, total: Double? = null, end: Long? = null) =
        BackupConfig("DAILY", 0, null, "COUNT", "个", target, end, total, "ACTIVE")

    private fun plan(id: Long, title: String, createdAt: Long, updatedAt: Long = createdAt, config: BackupConfig = config()) =
        BackupPlan(id, title, 100, createdAt, updatedAt, config)

    private fun data(
        plans: List<BackupPlan> = emptyList(),
        revisions: List<BackupPlanRevision> = emptyList(),
        logs: List<BackupProgressLog> = emptyList(),
        tasks: List<BackupTask> = emptyList(),
        entries: List<BackupEntry> = emptyList(),
        artifacts: List<BackupArtifact> = emptyList(),
        conversations: List<BackupConversation> = emptyList(),
        messages: List<BackupMessage> = emptyList(),
        tombstones: List<BackupTombstone> = emptyList(),
    ) = BackupData(BackupData.APP, BackupData.SCHEMA_VERSION, "2026-12-24T00:00:00+08:00", plans, revisions, logs, tasks, entries, artifacts, conversations, messages, tombstones)

    private fun onePlan(createdAt: Long, title: String = "俯卧撑", updatedAt: Long = createdAt) =
        data(
            plans = listOf(plan(1, title, createdAt, updatedAt)),
            revisions = listOf(BackupPlanRevision(1, 1, 100, config())),
        )

    @Test fun `data from two phones is unioned and references are remapped to the new ids`() {
        val local = data(
            plans = listOf(plan(1, "甲计划", 100)),
            revisions = listOf(BackupPlanRevision(1, 1, 100, config())),
            logs = listOf(BackupProgressLog(1, 200, 5.0, 300)),
            tasks = listOf(BackupTask(1, "甲任务", 200, null, 400, 0, 400)),
            entries = listOf(BackupEntry(1, "甲记录", "正文甲", null, emptyList(), 500, 500)),
            conversations = listOf(BackupConversation(1, "COACH", "教练", 1, null, 600, 600)),
            messages = listOf(BackupMessage(1, 1, "USER", "你好甲", emptyList(), "OK", 601)),
            artifacts = listOf(BackupArtifact(1, "甲成果", "内容", "TECH_NOTE", listOf(1), null, null, 1, 700, 700, null)),
        )
        // 另一台手机：id 和第一台撞上了，但是不同的记录（创建时间不同）
        val remote = data(
            plans = listOf(plan(1, "乙计划", 150)),
            revisions = listOf(BackupPlanRevision(1, 1, 100, config())),
            logs = listOf(BackupProgressLog(1, 210, 7.0, 310)),
            tasks = listOf(BackupTask(1, "乙任务", 210, null, 450, 0, 450)),
            entries = listOf(BackupEntry(1, "乙记录", "正文乙", null, emptyList(), 550, 550)),
            conversations = listOf(BackupConversation(1, "COACH", "教练", 1, null, 650, 650)),
            messages = listOf(BackupMessage(1, 1, "USER", "你好乙", emptyList(), "OK", 651)),
            artifacts = listOf(BackupArtifact(1, "乙成果", "内容", "TECH_NOTE", listOf(1), null, null, 1, 750, 750, null)),
        )
        val merged = SyncMerger.merge(local, remote, "now")
        assertEquals(listOf("甲计划", "乙计划"), merged.plans.map { it.title })
        assertEquals(listOf(1L, 2L), merged.plans.map { it.id })
        assertEquals(listOf(1L, 2L), merged.planRevisions.map { it.planId })
        assertEquals(mapOf(1L to 5.0, 2L to 7.0), merged.progressLogs.associate { it.planId to it.value!! })
        assertEquals(listOf("甲记录", "乙记录"), merged.entries.map { it.title })
        assertEquals(listOf("甲成果", "乙成果"), merged.artifacts.map { it.title })
        assertEquals(listOf(listOf(1L), listOf(2L)), merged.artifacts.map { it.sourceEntryIds })
        assertEquals(listOf(1L, 2L), merged.artifacts.map { it.conversationId })
        assertEquals(listOf(1L, 2L), merged.conversations.map { it.entryId })
        assertEquals(listOf(1L, 2L), merged.messages.map { it.conversationId })
        // 谁先合并、合并几次，结果都一样
        assertEquals(merged, SyncMerger.merge(remote, local, "now"))
        assertEquals(merged, SyncMerger.merge(merged, remote, "now"))
    }

    @Test fun `same record picks the newer updatedAt on every table`() {
        val localConfig = config(target = 20.0)
        val local = data(
            plans = listOf(plan(1, "旧的", 100, 200)),
            revisions = listOf(BackupPlanRevision(1, 1, 100, config())),
            logs = listOf(BackupProgressLog(1, 200, 3.0, 300)),
            tasks = listOf(BackupTask(1, "旧任务", 200, null, 400, 0, 500)),
            entries = listOf(BackupEntry(1, "旧记录", "旧", null, emptyList(), 500, 500, null)),
            conversations = listOf(BackupConversation(1, "COACH", "旧对话", null, null, 600, 600)),
        )
        val remote = data(
            plans = listOf(plan(1, "新的", 100, 250, localConfig)),
            revisions = listOf(BackupPlanRevision(1, 1, 100, localConfig)),
            logs = listOf(BackupProgressLog(1, 200, 9.0, 350)),
            tasks = listOf(BackupTask(1, "新任务", 200, 505, 400, 0, 550)),
            entries = listOf(BackupEntry(1, "新记录", "新", null, emptyList(), 500, 550, 550)),
            conversations = listOf(BackupConversation(1, "COACH", "新对话", null, null, 600, 650)),
        )
        val merged = SyncMerger.merge(local, remote, "now")
        assertEquals("新的", merged.plans.single().title)
        assertEquals(20.0, merged.plans.single().config.targetValue!!, 0.0)
        assertEquals(9.0, merged.progressLogs.single().value!!, 0.0)
        assertEquals("新任务", merged.tasks.single().title)
        assertEquals(505L, merged.tasks.single().doneAt)
        assertEquals("新记录", merged.entries.single().title)
        assertEquals(550L, merged.entries.single().deletedAt)     // 新的一边进了回收站
        assertEquals("新对话", merged.conversations.single().title)
        assertEquals(merged, SyncMerger.merge(remote, local, "now"))
    }

    @Test fun `tombstones remove records deleted on the other phone`() {
        val local = data(
            plans = listOf(plan(1, "要删的计划", 100)),
            revisions = listOf(BackupPlanRevision(1, 1, 100, config())),
            logs = listOf(BackupProgressLog(1, 200, 5.0, 100)),
            tasks = listOf(BackupTask(1, "要删的任务", 200, null, 300, 0, 300), BackupTask(2, "后来改过的任务", 200, null, 400, 1, 900)),
            entries = listOf(BackupEntry(1, "要删的记录", "正文", null, emptyList(), 500, 500, 500), BackupEntry(2, "后来改过的记录", "正文", null, emptyList(), 600, 800, null)),
            conversations = listOf(BackupConversation(1, "COACH", "要删的对话", null, null, 700, 700)),
            messages = listOf(BackupMessage(1, 1, "USER", "你好", emptyList(), "OK", 701)),
        )
        val remote = data(
            tombstones = listOf(
                BackupTombstone(SyncKeys.plan(100), 500),
                BackupTombstone(SyncKeys.task(300), 500),
                BackupTombstone(SyncKeys.task(400), 500),
                BackupTombstone(SyncKeys.entry(500), 500),
                BackupTombstone(SyncKeys.entry(600), 500),
                BackupTombstone(SyncKeys.conversation(700), 800),
            ),
        )
        val merged = SyncMerger.merge(local, remote, "now")
        assertTrue(merged.plans.isEmpty())
        assertTrue(merged.planRevisions.isEmpty())
        assertTrue(merged.progressLogs.isEmpty())
        assertEquals(listOf("后来改过的任务"), merged.tasks.map { it.title })   // 删除标记比它的更新时间早，保留
        assertEquals(listOf("后来改过的记录"), merged.entries.map { it.title })
        assertTrue(merged.conversations.isEmpty())
        assertTrue(merged.messages.isEmpty())
        assertEquals(merged.tombstones, remote.tombstones.sortedBy { it.key })
    }

    @Test fun `cleared progress is not brought back by the other phone`() {
        val local = data(plans = listOf(plan(1, "计划", 100)), revisions = listOf(BackupPlanRevision(1, 1, 100, config())))
        val remote = data(
            plans = listOf(plan(1, "计划", 100)),
            revisions = listOf(BackupPlanRevision(1, 1, 100, config())),
            logs = listOf(BackupProgressLog(1, 200, 5.0, 100)),
            tombstones = listOf(BackupTombstone(SyncKeys.progress(100, 200), 300)),
        )
        assertTrue(SyncMerger.merge(local, remote, "now").progressLogs.isEmpty())
        // 清掉以后又记了一次（更新时间比删除标记晚）：要保留
        val reRecorded = remote.copy(progressLogs = listOf(BackupProgressLog(1, 200, 8.0, 400)), tombstones = remote.tombstones)
        assertEquals(8.0, SyncMerger.merge(local, reRecorded, "now").progressLogs.single().value!!, 0.0)
    }

    @Test fun `revisions keep the current config last on the same effective date`() {
        val old = config(target = 30.0)
        val current = config(target = 20.0, total = 1000.0, end = 500)
        // 同一台手机上有两条同一天生效的版本（先改成 30，又改成 20，老数据里 id 小的在前）
        val local = data(
            plans = listOf(plan(1, "计划", 100, 300, current)),
            revisions = listOf(
                BackupPlanRevision(1, 1, 100, old),
                BackupPlanRevision(3, 1, 100, current),
            ),
        )
        val merged = SyncMerger.merge(local, data(), "now")
        val revisions = merged.planRevisions
        assertEquals(2, revisions.size)
        assertEquals(current, revisions.last().config)          // 最后一条（今天生效的）就是计划当前的配置
        // 另一台手机只带旧的这一条，合并后还是当前配置排在后面
        val other = data(plans = listOf(plan(1, "计划", 100, 200, old)), revisions = listOf(BackupPlanRevision(2, 1, 100, old)))
        val merged2 = SyncMerger.merge(local, other, "now")
        assertEquals(current, merged2.planRevisions.last().config)
        assertEquals(merged2, SyncMerger.merge(other, local, "now"))
    }

    @Test fun `messages with the same conversation time and role keep the complete one`() {
        val conv = BackupConversation(1, "COACH", "教练", null, null, 100, 200)
        val local = data(
            conversations = listOf(conv),
            messages = listOf(BackupMessage(1, 1, "ASSISTANT", "写到一半", emptyList(), "INTERRUPTED", 150)),
        )
        val remote = data(
            conversations = listOf(conv),
            messages = listOf(BackupMessage(9, 1, "ASSISTANT", "写完了", emptyList(), "OK", 150), BackupMessage(10, 1, "USER", "下一个问题", emptyList(), "OK", 160)),
        )
        val merged = SyncMerger.merge(local, remote, "now")
        assertEquals(listOf("ASSISTANT" to "写完了", "USER" to "下一个问题"), merged.messages.map { it.role to it.content })
        assertEquals(merged, SyncMerger.merge(remote, local, "now"))
    }

    @Test fun `references to entries that were deleted are dropped, the conversation stays`() {
        val local = data(
            entries = listOf(BackupEntry(1, "记录", "正文", null, emptyList(), 500, 500, 500)),
            conversations = listOf(BackupConversation(1, "ENTRY_DISCUSSION", "讨论", 1, null, 600, 600)),
            artifacts = listOf(BackupArtifact(1, "成果", "内容", "TECH_NOTE", listOf(1), null, null, 1, 700, 700, null)),
            tombstones = listOf(BackupTombstone(SyncKeys.entry(500), 600)),
        )
        val merged = SyncMerger.merge(local, data(), "now")
        assertTrue(merged.entries.isEmpty())
        assertEquals(1, merged.conversations.size)
        assertNull(merged.conversations.single().entryId)
        assertTrue(merged.artifacts.single().sourceEntryIds.isEmpty())
        assertEquals(1L, merged.artifacts.single().conversationId)
    }
}
