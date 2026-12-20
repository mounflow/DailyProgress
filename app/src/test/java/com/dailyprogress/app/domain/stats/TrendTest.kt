package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.assertEquals
import org.junit.Test

class TrendTest {
    private val today = d("2026-12-19")      // 周六

    @Test fun `the week trend covers the last n weeks ending with the week of the end date`() {
        val points = StatsCalculator.trend(TrendUnit.WEEK, 8, d("2026-12-16"), today, emptyList(), emptyList())
        assertEquals(8, points.size)
        assertEquals(d("2026-10-26"), points.first().from)
        assertEquals(d("2026-11-01"), points.first().to)
        assertEquals(d("2026-12-14"), points.last().from)
        assertEquals(d("2026-12-20"), points.last().to)
    }

    @Test fun `the month trend covers the last n months`() {
        val points = StatsCalculator.trend(TrendUnit.MONTH, 6, today, today, emptyList(), emptyList())
        assertEquals(6, points.size)
        assertEquals(d("2026-07-01"), points.first().from)
        assertEquals(d("2026-12-01"), points.last().from)
        assertEquals(d("2026-12-31"), points.last().to)
    }

    @Test fun `a plan trend leaves out the other plans and the tasks`() {
        val a = history(d("2026-11-30") to config(), startDate = d("2026-11-30"))
        val tasks = listOf(task(1, "a", d("2026-12-14"), done = true), task(2, "b", d("2026-12-15"), done = true))
        val last = StatsCalculator.trend(TrendUnit.WEEK, 2, today, today, listOf(a), tasks, planId = 1).last()
        assertEquals(d("2026-12-14"), last.from)
        assertEquals(6, last.due)       // 14 到 19
        assertEquals(0, last.done)
    }
}
