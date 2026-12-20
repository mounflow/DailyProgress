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

class DayStatsTest {
    private val today = d("2026-12-19")        // 周六
    private val started = d("2026-12-01") to config()
    private val count50 = d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)
    private val countNoTarget = d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个")
    private val duration = d("2026-12-01") to config(valueType = ValueType.DURATION)
    private val weekly3 = d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)

    private fun day(histories: List<PlanHistory> = emptyList(), date: LocalDate = today, tasks: List<Task> = emptyList()) =
        StatsCalculator.dayStats(date, today, histories, tasks)

    @Test fun `due items are the plans due that day in creation order, then the tasks`() {
        val monWedFri = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        val a = history(started, planId = 1, title = "A")
        val b = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = monWedFri), planId = 2, title = "B")
        val c = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.SATURDAY)), planId = 3, title = "C")
        val s = day(histories = listOf(a, b, c), tasks = listOf(task(10, "T", today, position = 0), task(11, "U", today, position = 1)))
        assertEquals(listOf("A", "C", "T", "U"), s.items.map { it.title })
        assertEquals(listOf(ItemKind.PLAN, ItemKind.PLAN, ItemKind.TASK, ItemKind.TASK), s.items.map { it.kind })
        assertEquals(listOf(1L, 3L, 10L, 11L), s.items.map { it.refId })
        assertEquals(4, s.due)
        assertEquals(0, s.done)
    }

    @Test fun `a check-in plan is done only when the day has a record`() {
        assertEquals(ItemState.DONE, day(listOf(history(started, logs = logs(1, today to null)))).items.single().state)
        assertEquals(ItemState.MISSED, day(listOf(history(started))).items.single().state)
    }

    @Test fun `a value plan without a target is done when the value is greater than zero`() {
        assertEquals(ItemState.DONE, day(listOf(history(countNoTarget, logs = logs(1, today to 30.0)))).items.single().state)
        assertEquals(ItemState.MISSED, day(listOf(history(countNoTarget, logs = logs(1, today to 0.0)))).items.single().state)
    }

    @Test fun `a value plan with a target is done at the target and partial below it`() {
        val atTarget = day(listOf(history(count50, logs = logs(1, today to 50.0))))
        assertEquals(ItemState.DONE, atTarget.items.single().state)
        assertEquals(1, atTarget.done)
        val below = day(listOf(history(count50, logs = logs(1, today to 30.0))))
        assertEquals(ItemState.PARTIAL, below.items.single().state)
        assertEquals(30.0, below.items.single().value!!, 0.0)
        assertEquals(1, below.due)
        assertEquals(0, below.done)
    }

    @Test fun `a partial record counts in the totals but not in the rate`() {
        val s = day(listOf(history(count50, logs = logs(1, today to 30.0))))
        assertEquals(listOf(UnitTotal("个", 30.0)), s.totals)
    }

    @Test fun `a paused plan is not due`() {
        val s = day(listOf(history(started, d("2026-12-19") to config(status = PlanStatus.PAUSED))))
        assertEquals(0, s.due)
        assertTrue(s.items.isEmpty())
    }

    @Test fun `a weekly times plan is a weekly goal and not a due item`() {
        val h = history(weekly3)
        val none = day(listOf(h))
        assertTrue(none.items.isEmpty())
        assertEquals(listOf(WeeklyGoal(1, "计划", ValueType.NONE, null, null, 3, 0, null, false)), none.weeklyGoals)
        assertFalse(none.weeklyGoals.single().todayRecorded)
        val twice = day(listOf(history(weekly3, logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null))))
        assertEquals(2, twice.weeklyGoals.single().doneThisWeek)
        assertNull(twice.weeklyGoals.single().todayValue)
        assertFalse(twice.weeklyGoals.single().todayRecorded)
    }

    @Test fun `a weekly goal keeps counting past the quota and shows today's value`() {
        val h = history(weekly3, logs = logs(1, d("2026-12-14") to 10.0, d("2026-12-15") to 10.0, d("2026-12-16") to 10.0, d("2026-12-19") to 10.0))
        val goal = day(listOf(h)).weeklyGoals.single()
        assertEquals(4, goal.doneThisWeek)
        assertEquals(10.0, goal.todayValue!!, 0.0)
        assertTrue(goal.todayRecorded)
    }

    @Test fun `totals are summed per unit, duration is in minutes, unitless counts are 次`() {
        val x = history(countNoTarget, planId = 1, logs = logs(1, today to 30.0))
        val y = history(duration, planId = 2, logs = logs(2, today to 45.0))
        val z = history(d("2026-12-01") to config(valueType = ValueType.COUNT), planId = 3, logs = logs(3, today to 2.0))
        assertEquals(listOf(UnitTotal("个", 30.0), UnitTotal("分钟", 45.0), UnitTotal("次", 2.0)), day(listOf(x, y, z)).totals)
    }

    @Test fun `tasks count toward the day rate`() {
        val open = day(tasks = listOf(task(10, "T", today)))
        assertEquals(1, open.due)
        assertEquals(0, open.done)
        assertEquals(ItemState.MISSED, open.items.single().state)
        val finished = day(tasks = listOf(task(10, "T", today, done = true)))
        assertEquals(1, finished.done)
        assertEquals(ItemState.DONE, finished.items.single().state)
    }

    @Test fun `items on a future date have no state`() {
        val s = day(listOf(history(started)), date = today.plusDays(1))
        assertEquals("计划", s.items.single().title)
        assertNull(s.items.single().state)
    }

    @Test fun `a record on an inactive day is ignored`() {
        val h = history(started, d("2026-12-19") to config(valueType = ValueType.COUNT, unit = "个", status = PlanStatus.PAUSED), logs = logs(1, today to 10.0))
        val s = day(listOf(h))
        assertTrue(s.items.isEmpty())
        assertTrue(s.totals.isEmpty())
    }

    @Test fun `a weekly goal with a target counts only the days that reached it`() {
        val target50 = d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)
        val h = history(target50, logs = logs(1, d("2026-12-14") to 30.0, d("2026-12-15") to 50.0))
        assertEquals(1, day(listOf(h)).weeklyGoals.single().doneThisWeek)
    }
}
