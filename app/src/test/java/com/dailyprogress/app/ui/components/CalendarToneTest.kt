package com.dailyprogress.app.ui.components

import com.dailyprogress.app.domain.stats.HeatmapCell
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Test

/** 月历格子怎么分档（设计文档「统计 · 日视图」的表） */
class CalendarToneTest {
    private fun cell(due: Int, done: Int, future: Boolean = false) = HeatmapCell(d("2026-12-19"), due, done, future)

    @Test fun `cells fall into none, missed, low, mid, and high`() {
        assertEquals(CalendarTone.NONE, calendarTone(cell(0, 0)))
        assertEquals(CalendarTone.MISS, calendarTone(cell(4, 0)))
        assertEquals(CalendarTone.MISS, calendarTone(cell(5, 1)))         // 20%：不到 25% 是灰的
        assertEquals(CalendarTone.LOW, calendarTone(cell(4, 1)))          // 25%
        assertEquals(CalendarTone.MID, calendarTone(cell(4, 2)))          // 50%
        assertEquals(CalendarTone.HIGH, calendarTone(cell(4, 3)))         // 75%
    }

    @Test fun `a future day is its own kind`() {
        assertEquals(CalendarTone.FUTURE, calendarTone(cell(4, 2, future = true)))
    }
}
