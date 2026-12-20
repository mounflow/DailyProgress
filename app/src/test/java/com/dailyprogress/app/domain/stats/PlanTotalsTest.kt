package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanTotalsTest {
    private val today = d("2026-12-19")

    @Test fun `done days are counted with the config of each day, partial values join the total`() {
        val h = history(
            d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0),
            logs = logs(1, d("2026-12-10") to 50.0, d("2026-12-11") to 30.0, d("2026-12-12") to 60.0),
        )
        assertEquals(PlanTotals(2, 140.0), StatsCalculator.planTotals(h, today))
    }

    @Test fun `a check-in plan has a count and no total value`() {
        val h = history(d("2026-12-01") to config(), logs = logs(1, d("2026-12-10") to null, d("2026-12-11") to null))
        assertEquals(PlanTotals(2, null), StatsCalculator.planTotals(h, today))
    }

    @Test fun `weekly times plans count every recorded day and paused days are excluded`() {
        val weekly = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)
        val h = history(
            d("2026-12-01") to weekly,
            d("2026-12-15") to weekly.copy(status = PlanStatus.PAUSED),
            logs = logs(1, d("2026-12-10") to null, d("2026-12-11") to null, d("2026-12-15") to null, d("2026-12-16") to null),
        )
        assertEquals(PlanTotals(2, null), StatsCalculator.planTotals(h, today))
    }

    @Test fun `records after today are not counted`() {
        val h = history(d("2026-12-01") to config(), logs = logs(1, d("2026-12-18") to null, d("2026-12-20") to null))
        assertEquals(PlanTotals(1, null), StatsCalculator.planTotals(h, today))
    }

    @Test fun `a weekly times plan with a target counts only the records that reached it`() {
        val weekly = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)
        val h = history(d("2026-12-01") to weekly, logs = logs(1, d("2026-12-10") to 30.0, d("2026-12-11") to 50.0))
        assertEquals(PlanTotals(1, 80.0), StatsCalculator.planTotals(h, today))
    }
}
