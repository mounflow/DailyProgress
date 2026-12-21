package com.dailyprogress.app.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupTest {
    private val config = BackupConfig(scheduleType = "WEEKLY_DAYS", weekDays = 127, timesPerWeek = null, valueType = "COUNT", unit = "个", targetValue = 10000.0, endDate = null, totalTarget = null, status = "ACTIVE")

    private val data = BackupData(
        app = "DailyProgress", schemaVersion = 1, exportedAt = "2026-12-19T22:30:00+08:00",
        plans = listOf(BackupPlan(1, "俯卧撑", 20800, 1000, 2000, config)),
        planRevisions = listOf(BackupPlanRevision(1, 1, 20810, config.copy(timesPerWeek = 3, status = "PAUSED"))),
        progressLogs = listOf(BackupProgressLog(1, 20800, 20.0, 3000), BackupProgressLog(1, 20801, null, 3001)),
        tasks = listOf(BackupTask(1, "读十页书", 20800, 4000, 3500, 0)),
        entries = listOf(BackupEntry(1, "标题", "正文", "技术", listOf("C语言", "Linux"), 5000, 5001, null), BackupEntry(2, null, "回收站里的", null, emptyList(), 5000, 5001, 6000)),
        artifacts = listOf(BackupArtifact(1, "成果", "内容", "TECH_NOTE", listOf(1L), 20800, 20807, 1, 7000, 7000, null)),
        conversations = listOf(BackupConversation(1, "ENTRY_DISCUSSION", "讨论", 1, null, 8000, 8000)),
        messages = listOf(
            BackupMessage(1, 1, "USER", "你好", listOf(Attachment("entry", id = 1, title = "标题", chars = 2, truncated = false)), "OK", 9000),
            BackupMessage(2, 1, "ASSISTANT", "你好！", emptyList(), "INTERRUPTED", 9001),
        ),
    )

    @Test fun `a backup round trips through json`() {
        val format = BackupData.serializer()
        val compact = Json.encodeToString(format, data)
        assertEquals(data, Json.decodeFromString(format, compact))
        // 导出的文件是缩进过的；读的时候不认得的字段跳过
        val indented = Json { prettyPrint = true }.encodeToString(format, data)
        assertEquals(data, Json { ignoreUnknownKeys = true }.decodeFromString(format, indented))
    }

    @Test fun `the empty lists and nulls can be left out`() {
        val text = """{"app":"DailyProgress","schemaVersion":1,"exportedAt":"2026-12-19T22:30:00+08:00"}"""
        val data = Json.decodeFromString(BackupData.serializer(), text)
        assertEquals(emptyList<BackupPlan>(), data.plans)
        assertEquals(emptyList<BackupMessage>(), data.messages)
    }

    @Test fun `unknown fields are ignored`() {
        val text = """
            {"app":"DailyProgress","schemaVersion":1,"exportedAt":"x","someday":"...","settings":{"theme":"dark"},
             "entries":[{"id":1,"content":"正文","createdAt":1,"updatedAt":2,"newField":true,"tags":["a"]}]}
        """.trimIndent()
        val data = Json { ignoreUnknownKeys = true }.decodeFromString(BackupData.serializer(), text)
        assertEquals(emptyList<BackupPlan>(), data.plans)
        assertEquals(listOf("正文"), data.entries.map { it.content })
        assertEquals(listOf("a"), data.entries.single().tags)
    }

    @Test fun `a required field that is missing cannot be read`() {
        val broken = """{"app":"DailyProgress","schemaVersion":1,"entries":[{"id":1,"createdAt":1,"updatedAt":2}]}"""
        val result = runCatching { Json { ignoreUnknownKeys = true }.decodeFromString(BackupData.serializer(), broken) }
        assertEquals(true, result.isFailure)
    }
}
