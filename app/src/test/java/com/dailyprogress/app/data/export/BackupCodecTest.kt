package com.dailyprogress.app.data.export

import com.dailyprogress.app.model.BackupData
import com.dailyprogress.app.model.BackupEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private val data = BackupData(
        "DailyProgress", 1, "2026-12-19T22:30:00+08:00",
        entries = listOf(BackupEntry(3, null, "正文", "技术", listOf("a", "b"), 1, 2, null)),
    )

    @Test fun `encode is indented and decode reads it back`() {
        val text = BackupCodec.encode(data)
        val lines = text.lines()
        assertTrue(text, lines.first() == "{")
        assertTrue(text, lines.contains("    \"app\": \"DailyProgress\","))
        assertTrue(text, lines.any { it.trim() == "\"a\"," && it.startsWith("                ") })   // 数组里的东西也是一行一个
        assertTrue(text, "\"title\": null" !in text)                                   // 空的字段不写出来
        assertTrue(text, text.endsWith("}"))
        assertEquals(data, BackupCodec.decode(text))
    }

    @Test fun `nothing that is not a backup is recognised`() {
        assertNull(BackupCodec.decode(""))
        assertNull(BackupCodec.decode("{not json"))
        assertNull(BackupCodec.decode("[1,2]"))
        assertNull(BackupCodec.decode("{\"app\":\"DailyProgress\"}"))                     // 必填的字段不全
        assertNull(BackupCodec.decode("{\"app\":\"DailyProgress\",\"schemaVersion\":1,\"exportedAt\":\"x\",\"entries\":\"no\"}"))
        assertNull(BackupCodec.decode("<html>导出的页面</html>"))
    }

    @Test fun `fields this app does not know are skipped`() {
        val text = """{"app":"DailyProgress","schemaVersion":1,"exportedAt":"x","someday":[1],"entries":[{"id":3,"content":"正文","createdAt":1,"updatedAt":2,"later":true}]}"""
        val data = BackupCodec.decode(text)
        assertEquals(listOf("正文"), data!!.entries.map { it.content })
    }
}
