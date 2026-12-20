package com.dailyprogress.app.domain.usecase.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.TrendUnit
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth

class ObserveStatsTest {
    private val today = d("2026-12-19")      // 周六
    private val started = d("2026-12-01") to config()

    @Test fun `the day view is for the month of the anchor and the selected day is the anchor`() {
        val h = history(started, logs = logs(1, d("2026-12-15") to null))
        val data = ObserveStats.build(listOf(h), emptyList(), anchor = d("2026-12-15"), today = today)
        assertFalse(data.isEmpty)
        assertEquals(YearMonth.of(2026, 12), data.day.month)
        assertEquals(31, data.day.heatmap.size)
        assertEquals(d("2026-12-15"), data.day.selected.date)
        assertEquals(1, data.day.selected.done)

        val october = ObserveStats.build(listOf(h), emptyList(), anchor = d("2026-10-20"), today = today)
        assertEquals(YearMonth.of(2026, 10), october.day.month)
        assertEquals(31, october.day.heatmap.size)
        assertEquals(0, october.day.selected.due)                          // 计划还没开始
    }

    @Test fun `the week view covers Monday to Sunday and counts daily plans only up to today`() {
        val h = history(started)
        val week = ObserveStats.build(listOf(h), emptyList(), anchor = d("2026-12-17"), today = d("2026-12-17")).week
        assertEquals(TrendUnit.WEEK, week.unit)
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), week.range)
        assertEquals(4, week.stats.due)                                    // 14 到 17
        assertEquals(8, week.trend.size)
    }

    @Test fun `the month view covers the calendar month with a six-month trend`() {
        val month = ObserveStats.build(listOf(history(started)), emptyList(), anchor = today, today = today).month
        assertEquals(TrendUnit.MONTH, month.unit)
        assertEquals(DateRange(d("2026-12-01"), d("2026-12-31")), month.range)
        assertEquals(19, month.stats.due)
        assertEquals(6, month.trend.size)
        assertEquals(d("2026-12-01"), month.trend.last().from)
    }

    @Test fun `a weekly times plan in the current week counts the whole week`() {
        val h = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3))
        val week = ObserveStats.build(listOf(h), emptyList(), anchor = today, today = today).week
        assertEquals(3, week.stats.due)
    }

    @Test fun `there is nothing to show without plans or tasks`() {
        assertTrue(ObserveStats.build(emptyList(), emptyList(), today, today).isEmpty)
        assertFalse(ObserveStats.build(emptyList(), listOf(task(1, "取快递", today)), today, today).isEmpty)
    }
}
