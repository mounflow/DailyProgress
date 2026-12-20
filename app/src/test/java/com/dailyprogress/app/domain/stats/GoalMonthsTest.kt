package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class GoalMonthsTest {
    // 2026-12-20 是周日，2027-12-19 也是周日
    private val goal = StageGoal(1, "Pushup", ValueType.COUNT, "pcs", 0.0, 10000.0, d("2026-12-20"), d("2027-12-19"), 365, 1, 0, PlanStatus.ACTIVE)
    private fun cells(vararg given: Pair<String, HistoryCellState>) = given.map { PlanHistoryCell(d(it.first), it.second) }

    @Test fun `a year is split into the months it touches, in order`() {
        val months = StatsCalculator.goalMonths(goal, emptyList())
        assertEquals(13, months.size)
        assertEquals(YearMonth.of(2026, 12), months.first().month)
        assertEquals((1..12).map { YearMonth.of(2027, it) }, months.drop(1).map { it.month })
    }

    @Test fun `each month holds only the days inside the goal period`() {
        val months = StatsCalculator.goalMonths(goal, emptyList()).associateBy { it.month }
        assertEquals((20..31).map { d("2026-12-%02d".format(it)) }, months.getValue(YearMonth.of(2026, 12)).days.map { it.date })
        assertEquals((1..19).map { d("2027-12-%02d".format(it)) }, months.getValue(YearMonth.of(2027, 12)).days.map { it.date })
        assertEquals(31, months.getValue(YearMonth.of(2027, 1)).days.size)
        assertEquals(365, months.values.sumOf { it.days.size })
    }

    @Test fun `days that have a cell carry its state and the rest are not yet`() {
        val months = StatsCalculator.goalMonths(goal, cells("2026-12-20" to HistoryCellState.DONE, "2026-12-21" to HistoryCellState.MISSED))
        val december = months.first().days
        assertEquals(HistoryCellState.DONE, december[0].state)
        assertEquals(HistoryCellState.MISSED, december[1].state)
        assertTrue(december.drop(2).all { it.state == null })
        assertTrue(months.drop(1).all { m -> m.days.all { it.state == null } })
    }

    @Test fun `a goal that starts and ends on one day is a single month with a single day`() {
        val oneDay = goal.copy(startDate = d("2027-02-14"), endDate = d("2027-02-14"), totalDays = 1)
        val months = StatsCalculator.goalMonths(oneDay, cells("2027-02-14" to HistoryCellState.PARTIAL))
        assertEquals(YearMonth.of(2027, 2), months.single().month)
        assertEquals(listOf(GoalDay(d("2027-02-14"), HistoryCellState.PARTIAL)), months.single().days)
    }

    @Test fun `a goal that ends before it starts has no months`() {
        assertTrue(StatsCalculator.goalMonths(goal.copy(startDate = d("2027-01-05"), endDate = d("2027-01-04")), emptyList()).isEmpty())
    }
}
