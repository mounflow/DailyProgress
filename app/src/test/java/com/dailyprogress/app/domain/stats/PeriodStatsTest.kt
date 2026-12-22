package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PeriodStatsTest {
    private val thursday = d("2026-12-17")
    private val started = d("2026-12-01") to config()
    private val weekly3 = d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)

    private fun period(from: LocalDate, to: LocalDate, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task> = emptyList()) =
        StatsCalculator.periodStats(from, to, today, histories, tasks)

    @Test fun `plan stats carry a schedule line`() {
        // 用这一段最后一天生效的那个版本；将来的日子算到今天为止
        val changed = history(
            d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0),
            d("2026-12-18") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
        )
        assertEquals("每天 · 50 个", period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(changed)).plans.single().schedule)
        assertEquals("每周一三五", period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(changed)).plans.single().schedule)
    }

    @Test fun `a daily plan is due on each active day up to today`() {
        val h = history(started, logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertEquals(4, s.due)
        assertEquals(2, s.done)
        assertEquals(PlanStats(1, "计划", ScheduleType.DAILY, ValueType.NONE, null, null, 4, 2, 0, null, null, schedule = "每天"), s.plans.single())
    }

    @Test fun `a finished plan keeps its history`() {
        val h = history(started, d("2026-12-16") to config(status = PlanStatus.ENDED))
        assertEquals(2, period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(h)).plans.single().due)      // 14、15
    }

    @Test fun `a weekly days plan is due only on the selected weekdays`() {
        val monWedFri = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(3, period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(history(d("2026-12-01") to monWedFri))).due)      // 14、16、18
    }

    @Test fun `a weekly times plan is due for the whole period even in the current week`() {
        val h = history(weekly3, logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertEquals(3, s.due)
        assertEquals(2, s.done)
    }

    @Test fun `a weekly times plan caps done at the quota but sums real totals`() {
        val h = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.COUNT, unit = "个"),
            logs = logs(1, d("2026-12-14") to 10.0, d("2026-12-15") to 10.0, d("2026-12-16") to 10.0, d("2026-12-17") to 10.0))
        val plan = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h)).plans.single()
        assertEquals(3, plan.due)
        assertEquals(3, plan.done)
        assertEquals(40.0, plan.totalValue!!, 0.0)
    }

    @Test fun `a period crossing a month boundary is prorated by active days`() {
        assertEquals(2, period(d("2026-11-30"), d("2026-12-06"), thursday, listOf(history(weekly3))).plans.single().due)      // 进行中 6 天：3×6÷7
    }

    @Test fun `partial records count in totals but not in the rate`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), logs = logs(1, d("2026-12-14") to 30.0, d("2026-12-15") to 30.0))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertEquals(PlanStats(1, "计划", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 4, 0, 2, 60.0, null, schedule = "每天 · 50 个"), s.plans.single())
        assertEquals(0, s.done)
        assertEquals(listOf(UnitTotal("个", 60.0)), s.totals)
    }

    @Test fun `tasks are counted on their own and in the total`() {
        val tasks = listOf(task(1, "a", d("2026-12-14"), done = true), task(2, "b", d("2026-12-15"), done = true), task(3, "c", d("2026-12-16")))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, emptyList(), tasks)
        assertEquals(3, s.tasksDue)
        assertEquals(2, s.tasksDone)
        assertEquals(3, s.due)
        assertEquals(2, s.done)
    }

    @Test fun `stage progress is the share of the total target, capped at 100 percent`() {
        fun stage(vararg minutes: Double) = history(
            d("2026-12-01") to config(valueType = ValueType.DURATION, endDate = d("2026-12-31"), totalTarget = 100.0),
            logs = logs(1, *minutes.mapIndexed { i, m -> d("2026-12-0${i + 1}") to m }.toTypedArray()),
        )
        assertEquals(0.45, StatsCalculator.stageProgress(stage(45.0), thursday)!!, 1e-9)
        assertEquals(1.0, StatsCalculator.stageProgress(stage(45.0, 45.0, 30.0), thursday)!!, 1e-9)
        assertNull(StatsCalculator.stageProgress(history(started), thursday))
    }

    @Test fun `stage progress counts from the start date, whatever the period`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.DURATION, totalTarget = 100.0), logs = logs(1, d("2026-12-02") to 40.0, d("2026-12-10") to 20.0))
        val plan = period(d("2026-12-10"), thursday, thursday, listOf(h)).plans.single()
        assertEquals(20.0, plan.totalValue!!, 0.0)
        assertEquals(0.6, plan.stageProgress!!, 1e-9)
    }

    @Test fun `plans with nothing due in the period are not listed`() {
        val h = history(started, d("2026-12-10") to config(status = PlanStatus.PAUSED))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertTrue(s.plans.isEmpty())
        assertEquals(0, s.due)
    }

    @Test fun `completion rate is a whole percent and absent when nothing is due`() {
        assertEquals(80, StatsCalculator.completionRate(15, 12))
        assertEquals(0, StatsCalculator.completionRate(3, 0))
        assertEquals(67, StatsCalculator.completionRate(3, 2))
        assertNull(StatsCalculator.completionRate(0, 0))
    }

    @Test fun `the end date is the last active day`() {
        val h = history(d("2026-12-01") to config(endDate = d("2026-12-15")))
        assertEquals(2, period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(h)).due)      // 14、15
    }

    @Test fun `a config change applies from its effective date`() {
        val mon = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY))
        val monTue = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY))
        val h = history(d("2026-12-01") to mon, d("2026-12-16") to monTue)
        assertEquals(3, period(d("2026-12-14"), d("2026-12-27"), d("2026-12-27"), listOf(h)).due)      // 14、21、22；15 日还是旧配置
    }

    @Test fun `a target change applies from its effective date`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-16") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 30.0),
            logs = logs(1, d("2026-12-15") to 40.0, d("2026-12-17") to 40.0))
        val plan = period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(h)).plans.single()
        assertEquals(7, plan.due)
        assertEquals(1, plan.done)       // 17 日：新目标 30
        assertEquals(1, plan.partial)    // 15 日：旧目标 50
    }

    @Test fun `a weekly times plan with a target counts only the records that reached it`() {
        val target50 = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)
        val h = history(d("2026-12-01") to target50, logs = logs(1, d("2026-12-14") to 30.0, d("2026-12-15") to 50.0))
        val plan = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h)).plans.single()
        assertEquals(3, plan.due)
        assertEquals(1, plan.done)              // 30/50 是部分完成：计入累计量，不计入完成率
        assertEquals(1, plan.partial)
        assertEquals(80.0, plan.totalValue!!, 0.0)
    }

    @Test fun `a record on the pause day is not counted`() {
        val h = history(started, d("2026-12-15") to config(status = PlanStatus.PAUSED), logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertEquals(1, s.due)                   // 只有 14 日进行中
        assertEquals(1, s.done)
    }

    @Test fun `stage progress ignores records on paused days`() {
        val target = config(valueType = ValueType.DURATION, totalTarget = 100.0)
        val h = history(
            d("2026-12-01") to target,
            d("2026-12-10") to target.copy(status = PlanStatus.PAUSED),
            d("2026-12-11") to target,
            logs = logs(1, d("2026-12-09") to 40.0, d("2026-12-10") to 60.0),
        )
        assertEquals(0.4, StatsCalculator.stageProgress(h, thursday)!!, 1e-9)
    }
}
