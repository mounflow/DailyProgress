package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.model.Attachment
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AttachmentLabelsTest {
    private val today: LocalDate = LocalDate.parse("2026-12-22")

    @Test fun `a record is named by its title`() {
        assertEquals("记录 · C语言笔记", AttachmentLabels.tag(Attachment("entry", id = 3, title = "C语言笔记", chars = 120), today))
        assertEquals("记录 · C语言笔记", AttachmentLabels.tag(ContextItem.Entry(3, "C语言笔记", today, "正文"), today))
    }

    @Test fun `a record without a title says so`() {
        assertEquals("记录 · （无标题）", AttachmentLabels.tag(Attachment("entry", id = 3, title = null), today))
        assertEquals("记录 · （无标题）", AttachmentLabels.tag(Attachment("entry", id = 3, title = "  "), today))
        assertEquals("记录 · （无标题）", AttachmentLabels.tag(ContextItem.Entry(3, null, today, "正文"), today))
    }

    @Test fun `one day is today or its date`() {
        assertEquals("今天的执行统计", AttachmentLabels.tag(Attachment("dayStats", date = "2026-12-22"), today))
        assertEquals("执行统计 · 12月19日", AttachmentLabels.tag(Attachment("dayStats", date = "2026-12-19"), today))
        assertEquals("今天的执行统计", AttachmentLabels.tag(ContextItem.DayStats(today, emptyList()), today))
        assertEquals("执行统计 · 12月19日", AttachmentLabels.tag(ContextItem.DayStats(LocalDate.parse("2026-12-19"), emptyList()), today))
    }

    @Test fun `a period is its range`() {
        assertEquals(
            "执行统计 · 12月14日–12月20日",
            AttachmentLabels.tag(Attachment("periodStats", from = "2026-12-14", to = "2026-12-20"), today),
        )
        assertEquals(
            "执行统计 · 12月14日–12月20日",
            AttachmentLabels.tag(ContextItem.PeriodStats(LocalDate.parse("2026-12-14"), LocalDate.parse("2026-12-20"), emptyList()), today),
        )
    }

    @Test fun `an unreadable item keeps what it says`() {
        assertEquals("别的资料", AttachmentLabels.tag(Attachment("something", title = "别的资料"), today))
        assertEquals("执行统计", AttachmentLabels.tag(Attachment("dayStats", date = "不是日期"), today))
        // 一段日期缺了一头：只说得出还是执行统计
        assertEquals("执行统计", AttachmentLabels.tag(Attachment("periodStats", from = "2026-12-14"), today))
    }
}
