package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class WeekProgressTest {
    private val thursday = d("2026-12-17")

    @Test fun `a daily plan counts the active days up to today`() {
        val h = history(d("2026-12-15") to config(), logs = logs(1, d("2026-12-16") to null))
        assertEquals(WeekProgress(1, 3), StatsCalculator.weekProgress(h, thursday))       // 15、16、17
    }

    @Test fun `a weekly times plan has N as its due and no cap on done`() {
        val h = history(d("2026-12-14") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3),
            logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null, d("2026-12-16") to null, d("2026-12-17") to null))
        assertEquals(WeekProgress(4, 3), StatsCalculator.weekProgress(h, thursday))
    }

    @Test fun `a weekly days plan counts only its selected days`() {
        val h = history(d("2026-12-14") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)), logs = logs(1, d("2026-12-14") to null))
        assertEquals(WeekProgress(1, 2), StatsCalculator.weekProgress(h, thursday))       // 14、16
    }

    @Test fun `a plan that is not active today has no week progress`() {
        assertEquals(WeekProgress(0, 0), StatsCalculator.weekProgress(history(d("2026-12-01") to config(status = PlanStatus.PAUSED)), thursday))
        assertEquals(WeekProgress(0, 0), StatsCalculator.weekProgress(history(d("2026-12-01") to config(endDate = d("2026-12-16"))), thursday))
    }

    @Test fun `a plan started later this week counts from its start date`() {
        val h = history(d("2026-12-17") to config(), startDate = d("2026-12-17"))
        assertEquals(WeekProgress(0, 1), StatsCalculator.weekProgress(h, thursday))
    }

    @Test fun `a weekly times plan with a target counts only the days that reached it`() {
        val weekly = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)
        val h = history(d("2026-12-14") to weekly, logs = logs(1, d("2026-12-14") to 30.0, d("2026-12-15") to 50.0, d("2026-12-16") to 30.0, d("2026-12-17") to 50.0))
        assertEquals(WeekProgress(2, 3), StatsCalculator.weekProgress(h, thursday))
    }
}
