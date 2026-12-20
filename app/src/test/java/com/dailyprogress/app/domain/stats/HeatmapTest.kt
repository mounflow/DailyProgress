package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.HistoryCellState.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

class HeatmapTest {
    @Test fun `history cells have four states`() {
        val monWed = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val cells = StatsCalculator.historyCells(history(d("2026-12-01") to monWed, logs = logs(1, d("2026-12-14") to null)), d("2026-12-14"), d("2026-12-20"), d("2026-12-20"))
        assertEquals(listOf(DONE, EXCLUDED, MISSED, EXCLUDED, EXCLUDED, EXCLUDED, EXCLUDED), cells.map { it.state })
        assertEquals(d("2026-12-14"), cells.first().date)
    }

    @Test fun `days before creation and paused days are excluded`() {
        val h = history(d("2026-12-16") to config(), d("2026-12-18") to config(status = PlanStatus.PAUSED), startDate = d("2026-12-16"))
        val cells = StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-20"), d("2026-12-19"))
        assertEquals(listOf(EXCLUDED, EXCLUDED, MISSED, MISSED, EXCLUDED, EXCLUDED), cells.map { it.state })
    }

    @Test fun `a weekly times plan has no missed days`() {
        val h = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3), logs = logs(1, d("2026-12-15") to null))
        val cells = StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-20"), d("2026-12-20"))
        assertEquals(DONE, cells[1].state)
        assertEquals(6, cells.count { it.state == EXCLUDED })
    }

    @Test fun `a value below the target is partial`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), logs = logs(1, d("2026-12-14") to 20.0))
        assertEquals(PARTIAL, StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-14"), d("2026-12-19")).single().state)
    }

    @Test fun `future days are not returned`() {
        assertEquals(4, StatsCalculator.historyCells(history(d("2026-12-01") to config()), d("2026-12-14"), d("2026-12-20"), d("2026-12-17")).size)
    }

    @Test fun `a record on a day that is not due is ignored`() {
        val mondayOnly = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY))
        val h = history(d("2026-12-01") to mondayOnly, logs = logs(1, d("2026-12-15") to null))       // 12-15 是周二
        assertEquals(listOf(MISSED, EXCLUDED), StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-15"), d("2026-12-19")).map { it.state })
    }

    @Test fun `the month heatmap covers every day and marks the future`() {
        val h = history(d("2026-12-01") to config(), logs = logs(1, *(1..10).map { d("2026-12-%02d".format(it)) to null }.toTypedArray()))
        val cells = StatsCalculator.monthHeatmap(YearMonth.of(2026, 12), d("2026-12-19"), listOf(h), emptyList())
        assertEquals(31, cells.size)
        assertEquals(HeatmapCell(d("2026-12-01"), 1, 1, false), cells.first())
        assertEquals(HeatmapCell(d("2026-12-11"), 1, 0, false), cells[10])
        assertFalse(cells[18].isFuture)
        assertEquals(HeatmapCell(d("2026-12-20"), 0, 0, true), cells[19])
    }

    @Test fun `a day with nothing due has zero due`() {
        val mondayOnly = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY)))
        val cells = StatsCalculator.monthHeatmap(YearMonth.of(2026, 12), d("2026-12-19"), listOf(mondayOnly), emptyList())
        assertEquals(1, cells[13].due)      // 12-14 周一
        assertEquals(0, cells[14].due)
    }
}
