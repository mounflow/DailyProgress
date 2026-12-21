package com.dailyprogress.app.domain.usecase.settings

import com.dailyprogress.app.model.Attachment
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupValidationTest {
    private fun config(scheduleType: String = "WEEKLY_DAYS", valueType: String = "COUNT", status: String = "ACTIVE") =
        BackupConfig(scheduleType, 127, null, valueType, "个", 100.0, null, null, status)

    /** 八张表都有内容的合格备份 */
    private fun full() = BackupData(
        app = "DailyProgress", schemaVersion = 1, exportedAt = "2026-12-19T22:30:00+08:00",
        plans = listOf(BackupPlan(1, "俯卧撑", 20800, 1000, 2000, config())),
        planRevisions = listOf(BackupPlanRevision(1, 1, 20810, config(status = "PAUSED"))),
        progressLogs = listOf(BackupProgressLog(1, 20800, 20.0, 3000), BackupProgressLog(1, 20801, null, 3001)),
        tasks = listOf(BackupTask(1, "读十页书", 20800, 4000, 3500, 0)),
        entries = listOf(
            BackupEntry(1, "标题", "正文", "技术", listOf("C语言"), 5000, 5001, null),
            BackupEntry(2, null, "回收站里的", null, emptyList(), 5000, 5001, 6000),
        ),
        artifacts = listOf(BackupArtifact(1, "成果", "内容", "TECH_NOTE", listOf(1L, 2L), 20800, 20807, 1, 7000, 7000, null)),
        conversations = listOf(BackupConversation(1, "ENTRY_DISCUSSION", "讨论", 1, null, 8000, 8000)),
        messages = listOf(
            BackupMessage(1, 1, "USER", "你好", listOf(Attachment("entry", id = 1, title = "标题", chars = 2)), "OK", 9000),
            BackupMessage(2, 1, "ASSISTANT", "写了一半", emptyList(), "INTERRUPTED", 9001),
        ),
    )

    @Test fun `a fresh export has no problems`() {
        assertEquals(emptyList<String>(), full().problems())
        assertEquals(emptyList<String>(), BackupData("DailyProgress", 1, "2026-12-19T22:30:00+08:00").problems())
    }

    @Test fun `a wrong app name or a schema this app cannot read is a problem`() {
        assertTrue(full().copy(app = "OtherApp").problems().isNotEmpty())
        assertTrue(full().copy(app = "dailyprogress").problems().isNotEmpty())
        assertTrue(full().copy(schemaVersion = 2).problems().isNotEmpty())
        assertTrue(full().copy(schemaVersion = 0).problems().isNotEmpty())
    }

    @Test fun `duplicate ids are a problem`() {
        val data = full()
        assertTrue(data.copy(plans = data.plans + data.plans).problems().isNotEmpty())
        assertTrue(data.copy(planRevisions = data.planRevisions + data.planRevisions).problems().isNotEmpty())
        // progress_log 没有 id，看（计划，日期）
        assertTrue(data.copy(progressLogs = listOf(BackupProgressLog(1, 20800, 1.0, 1), BackupProgressLog(1, 20800, 2.0, 2))).problems().isNotEmpty())
        assertTrue(data.copy(tasks = data.tasks + data.tasks).problems().isNotEmpty())
        assertTrue(data.copy(entries = data.entries + data.entries.first()).problems().isNotEmpty())
        assertTrue(data.copy(artifacts = data.artifacts + data.artifacts).problems().isNotEmpty())
        assertTrue(data.copy(conversations = data.conversations + data.conversations).problems().isNotEmpty())
        assertTrue(data.copy(messages = data.messages + data.messages).problems().isNotEmpty())
    }

    @Test fun `ids must be positive`() {
        val data = full()
        assertTrue(data.copy(plans = listOf(BackupPlan(0, "俯卧撑", 20800, 1, 2, config()))).problems().isNotEmpty())
        assertTrue(data.copy(entries = listOf(BackupEntry(-1, "标题", "正文", null, emptyList(), 1, 2, null))).problems().isNotEmpty())
        assertTrue(data.copy(messages = listOf(BackupMessage(0, 1, "USER", "你好", emptyList(), "OK", 1))).problems().isNotEmpty())
    }

    @Test fun `dangling references are problems`() {
        val data = full()
        assertTrue(data.copy(planRevisions = listOf(BackupPlanRevision(1, 9, 20810, config()))).problems().isNotEmpty())
        assertTrue(data.copy(progressLogs = listOf(BackupProgressLog(9, 20800, 1.0, 1))).problems().isNotEmpty())
        assertTrue(data.copy(messages = listOf(BackupMessage(1, 9, "USER", "你好", emptyList(), "OK", 1))).problems().isNotEmpty())
        assertTrue(data.copy(artifacts = listOf(data.artifacts.single().copy(conversationId = 9))).problems().isNotEmpty())
        // 成果不属于任何对话是可以的；对话指向的记录删了也是可以的（删记录不影响成果和对话）
        assertTrue(data.copy(artifacts = listOf(data.artifacts.single().copy(conversationId = null))).problems().isEmpty())
        assertTrue(data.copy(conversations = listOf(data.conversations.single().copy(entryId = 77))).problems().isEmpty())
        assertTrue(data.copy(artifacts = listOf(data.artifacts.single().copy(sourceEntryIds = listOf(77L)))).problems().isEmpty())
    }

    @Test fun `a date this app could never show is a problem`() {
        val data = full()
        assertTrue(data.copy(artifacts = listOf(data.artifacts.single().copy(sourceStart = Long.MAX_VALUE))).problems().isNotEmpty())
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(startDate = 3_000_001))).problems().isNotEmpty())
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(config = config().copy(endDate = -1)))).problems().isNotEmpty())
        assertTrue(data.copy(planRevisions = listOf(data.planRevisions.single().copy(effectiveFrom = Long.MAX_VALUE))).problems().isNotEmpty())
        assertTrue(data.copy(tasks = listOf(data.tasks.single().copy(date = 3_000_001))).problems().isNotEmpty())
        assertTrue(data.copy(conversations = listOf(data.conversations.single().copy(refDate = Long.MAX_VALUE))).problems().isNotEmpty())
        // 界内的最后一个日子可以
        assertTrue(data.copy(tasks = listOf(data.tasks.single().copy(date = 3_000_000))).problems().isEmpty())
    }

    @Test fun `schedule numbers the editor would refuse are problems`() {
        val data = full()
        val bad = listOf(
            config(scheduleType = "WEEKLY_TIMES").copy(weekDays = 0, timesPerWeek = 0),
            config(scheduleType = "WEEKLY_TIMES").copy(weekDays = 0, timesPerWeek = 7),
            config().copy(weekDays = 0),
            config().copy(weekDays = 128),
            config().copy(targetValue = 0.0),
            config().copy(targetValue = -5.0),
            config().copy(targetValue = 100001.0),
            config().copy(totalTarget = 0.0),
        )
        for (it in bad) assertTrue(it.toString(), data.copy(plans = listOf(data.plans.single().copy(config = it))).problems().isNotEmpty())
        assertTrue(data.copy(planRevisions = listOf(data.planRevisions.single().copy(config = config().copy(weekDays = 0)))).problems().isNotEmpty())
        // 不设目标、不设阶段总量、按星期的排期之外 weekDays 是 0：都可以
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(config = config().copy(targetValue = null, totalTarget = 500.0)))).problems().isEmpty())
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(config = config(scheduleType = "WEEKLY_TIMES").copy(weekDays = 0, timesPerWeek = 3)))).problems().isEmpty())
    }

    @Test fun `an unknown enum value is a problem`() {
        val data = full()
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(config = config(scheduleType = "SOMETIMES")))).problems().isNotEmpty())
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(config = config(valueType = "WEIGHT")))).problems().isNotEmpty())
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(config = config(status = "DONE")))).problems().isNotEmpty())
        assertTrue(data.copy(artifacts = listOf(data.artifacts.single().copy(artifactType = "NOTE"))).problems().isNotEmpty())
        assertTrue(data.copy(conversations = listOf(data.conversations.single().copy(kind = "TALK"))).problems().isNotEmpty())
        assertTrue(data.copy(messages = listOf(data.messages.first().copy(role = "SYSTEM"))).problems().isNotEmpty())
        assertTrue(data.copy(messages = listOf(data.messages.first().copy(status = "FAILED"))).problems().isNotEmpty())
        // 八种成果类型、五种对话都认
        for (type in listOf("TECH_NOTE", "PROBLEM_ANALYSIS", "LEARNING_SUMMARY", "KEY_POINTS", "OPEN_QUESTIONS", "STAGE_REFLECTION", "DAILY_REVIEW", "WEEKLY_REVIEW")) {
            assertTrue(type, data.copy(artifacts = listOf(data.artifacts.single().copy(artifactType = type))).problems().isEmpty())
        }
        for (kind in listOf("ENTRY_DISCUSSION", "ORGANIZE", "DAILY_REVIEW", "WEEKLY_REVIEW", "COACH")) {
            assertTrue(kind, data.copy(conversations = listOf(data.conversations.single().copy(kind = kind))).problems().isEmpty())
        }
    }

    @Test fun `required text must not be blank`() {
        val data = full()
        assertTrue(data.copy(plans = listOf(data.plans.single().copy(title = "  "))).problems().isNotEmpty())
        assertTrue(data.copy(entries = listOf(data.entries.first().copy(content = ""))).problems().isNotEmpty())
        assertTrue(data.copy(entries = listOf(data.entries.first().copy(title = "   "))).problems().isEmpty())      // 记录可以没有标题
        assertTrue(data.copy(artifacts = listOf(data.artifacts.single().copy(title = ""))).problems().isNotEmpty())
        assertTrue(data.copy(conversations = listOf(data.conversations.single().copy(title = "\n"))).problems().isNotEmpty())
        assertTrue(data.copy(messages = listOf(data.messages.first().copy(content = " "))).problems().isNotEmpty())
        // 写了一半就被打断的那条可以没有字
        assertTrue(data.copy(messages = listOf(data.messages.last().copy(content = ""))).problems().isEmpty())
        assertTrue(data.copy(tasks = listOf(data.tasks.single().copy(title = ""))).problems().isEmpty())            // 临时任务的标题本来就允许是空的
    }

    @Test fun `each problem says what is wrong`() {
        val problems = full().copy(app = "OtherApp").copy(messages = listOf(BackupMessage(1, 9, "USER", "你好", emptyList(), "OK", 1))).problems()
        assertEquals(2, problems.size)
        assertTrue(problems.any { "DailyProgress" in it })
        assertTrue(problems.any { "消息" in it && "对话" in it })
    }
}
