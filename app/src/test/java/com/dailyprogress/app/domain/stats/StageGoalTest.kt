package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.ScheduleType
import java.time.DayOfWeek
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ProgressLog
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StageGoalTest {
    private val start = d("2026-01-01")
    private val end = d("2026-12-31")
    private val stage = config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0, endDate = end, totalTarget = 10000.0)

    /** 前 50 天每天 47 个，共 2350 */
    private fun fiftyDays() = logs(1, *(0 until 50).map { start.plusDays(it.toLong()) to 47.0 }.toTypedArray())
    private fun plan(logs: Map<LocalDate, ProgressLog> = fiftyDays()) =
        history(start to stage, title = "俯卧撑", startDate = start, logs = logs)

    @Test fun `a stage goal sums the records up to today and measures time against the deadline`() {
        val g = StatsCalculator.stageGoal(plan(), d("2026-03-11"))!!          // 第 70 天
        assertEquals(1L, g.planId); assertEquals("俯卧撑", g.title)
        assertEquals(ValueType.COUNT, g.valueType); assertEquals("个", g.unit)
        assertEquals(2350.0, g.done, 1e-9); assertEquals(10000.0, g.target, 1e-9)
        assertEquals(start, g.startDate); assertEquals(end, g.endDate)
        assertEquals(365, g.totalDays); assertEquals(70, g.elapsedDays); assertEquals(50, g.recordedDays)
        assertEquals(0.235, g.progress, 1e-9); assertEquals(70.0 / 365, g.timeProgress, 1e-9)
        assertEquals(7650.0, g.remaining, 1e-9); assertEquals(295, g.remainingDays)
        assertEquals(2350.0 / 69, g.averagePerDay!!, 1e-9)                     // 今天（第 70 天）还没记，不拉低平均
        assertEquals(7650.0 / 296, g.neededPerDay!!, 1e-9)                      // 今天和之后的 295 天都还能做
        assertTrue(g.pendingToday)
        assertFalse(g.reached); assertFalse(g.finished); assertEquals(PlanStatus.ACTIVE, g.status)
    }

    @Test fun `records are counted only on days the plan was active`() {
        val h = history(
            start to stage,
            d("2026-02-01") to stage.copy(status = PlanStatus.PAUSED),
            d("2026-02-05") to stage,
            title = "俯卧撑", startDate = start,
            logs = logs(1, d("2026-01-01") to 10.0, d("2026-02-02") to 99.0, d("2026-02-05") to 10.0),
        )
        val g = StatsCalculator.stageGoal(h, d("2026-02-10"))!!
        assertEquals(20.0, g.done, 1e-9); assertEquals(2, g.recordedDays)
        assertEquals(41, g.elapsedDays)                                     // 暂停不停表
    }

    @Test fun `the target and deadline in force today are used`() {
        val h = history(
            start to stage,
            d("2026-04-01") to config(valueType = ValueType.COUNT, unit = "个", endDate = d("2027-06-30"), totalTarget = 20000.0),
            startDate = start, logs = logs(1, d("2026-01-05") to 100.0),
        )
        val g = StatsCalculator.stageGoal(h, d("2026-05-01"))!!
        assertEquals(20000.0, g.target, 1e-9); assertEquals(d("2027-06-30"), g.endDate)
        assertEquals(546, g.totalDays); assertEquals(121, g.elapsedDays)
        assertEquals(100.0, g.done, 1e-9)
    }

    @Test fun `a plan without a usable stage total has no goal`() {
        val noTotal = history(start to config(valueType = ValueType.COUNT, unit = "个", endDate = end), startDate = start)
        assertNull(StatsCalculator.stageGoal(noTotal, start))
        assertNull(StatsCalculator.stageGoal(history(start to stage.copy(totalTarget = 0.0), startDate = start), start))
        assertNull(StatsCalculator.stageGoal(history(start to stage.copy(endDate = null), startDate = start), start))
    }

    @Test fun `after the deadline time stops at the deadline and the goal is finished`() {
        val g = StatsCalculator.stageGoal(plan(), d("2027-01-05"))!!
        assertEquals(365, g.elapsedDays); assertEquals(0, g.remainingDays); assertEquals(1.0, g.timeProgress, 1e-9)
        assertTrue(g.finished); assertEquals(PlanStatus.ENDED, g.status)
        assertNull(g.neededPerDay); assertEquals(2350.0 / 365, g.averagePerDay!!, 1e-9)
    }

    @Test fun `the first day is day one and a one-day goal has one day`() {
        val g = StatsCalculator.stageGoal(plan(), start)!!
        assertEquals(1, g.elapsedDays); assertEquals(364, g.remainingDays)
        assertEquals(47.0, g.done, 1e-9); assertEquals(47.0, g.averagePerDay!!, 1e-9)      // 第一天只数得到当天的记录
        val oneDay = StatsCalculator.stageGoal(history(start to stage.copy(endDate = start), startDate = start), start)!!
        assertEquals(1, oneDay.totalDays); assertEquals(1, oneDay.elapsedDays); assertEquals(0, oneDay.remainingDays)
        assertFalse(oneDay.finished); assertNull(oneDay.neededPerDay)
    }

    @Test fun `going past the target caps the shown progress but keeps the real total`() {
        val g = StatsCalculator.stageGoal(plan(fiftyDays().mapValues { it.value.copy(value = 210.0) }), d("2026-03-11"))!!
        assertEquals(10500.0, g.done, 1e-9); assertEquals(1.0, g.progress, 1e-9)
        assertTrue(g.reached); assertEquals(0.0, g.remaining, 1e-9); assertEquals(0.0, g.neededPerDay!!, 1e-9)
    }

    @Test fun `records dated after today are not counted`() {
        val g = StatsCalculator.stageGoal(plan(fiftyDays() + logs(1, d("2026-03-12") to 999.0)), d("2026-03-11"))!!
        assertEquals(2350.0, g.done, 1e-9)
    }

    @Test fun `today waits for its record only while the plan expects one today`() {
        val sixtyNine = logs(1, *(0 until 69).map { start.plusDays(it.toLong()) to 47.0 }.toTypedArray())   // 第 70 天（星期三）还没记
        val pending = StatsCalculator.stageGoal(plan(sixtyNine), d("2026-03-11"))!!
        assertTrue(pending.pendingToday)
        assertEquals(47.0, pending.averagePerDay!!, 1e-9)
        assertEquals(6757.0 / 296, pending.neededPerDay!!, 1e-9)
        // 记了今天：今天算进“目前”，不再算进“之后”
        val recorded = StatsCalculator.stageGoal(plan(sixtyNine + logs(1, d("2026-03-11") to 47.0)), d("2026-03-11"))!!
        assertFalse(recorded.pendingToday)
        assertEquals(47.0, recorded.averagePerDay!!, 1e-9)                           // 69×47 + 47 = 3290，除以 70 天
        assertEquals(6710.0 / 295, recorded.neededPerDay!!, 1e-9)
        // 今天不是应做日、或计划今天暂停：不等记录
        val twoDays = history(start to stage.copy(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)), startDate = start, logs = sixtyNine)
        assertFalse(StatsCalculator.stageGoal(twoDays, d("2026-03-11"))!!.pendingToday)
        val paused = history(start to stage, d("2026-03-11") to stage.copy(status = PlanStatus.PAUSED), startDate = start, logs = sixtyNine)
        assertFalse(StatsCalculator.stageGoal(paused, d("2026-03-11"))!!.pendingToday)
        // 第一天、还没记：只看“之后”
        val first = StatsCalculator.stageGoal(plan(emptyMap()), start)!!
        assertTrue(first.pendingToday)
        assertNull(first.averagePerDay)
        assertEquals(10000.0 / 365, first.neededPerDay!!, 1e-9)
    }

    @Test fun `a paused plan whose deadline has passed counts as finished`() {
        // statusOn 只把“进行中且过了截止日期”转成已结束，暂停的一直是暂停
        val closing = stage.copy(endDate = d("2026-12-19"))
        val h = history(start to closing, d("2026-12-01") to closing.copy(status = PlanStatus.PAUSED), title = "俯卧撑", startDate = start, logs = fiftyDays())
        val g = StatsCalculator.stageGoal(h, d("2026-12-20"))!!
        assertEquals(PlanStatus.PAUSED, g.status)
        assertTrue(g.deadlinePassed); assertTrue(g.finished)
        assertFalse(g.pendingToday)
        assertNull(g.neededPerDay); assertEquals(0, g.remainingDays); assertEquals(2350.0, g.done, 1e-9)
        // 截止日当天还没过
        val lastDay = StatsCalculator.stageGoal(h, d("2026-12-19"))!!
        assertFalse(lastDay.deadlinePassed); assertFalse(lastDay.finished)
    }

    @Test fun `a weekly-times plan waits for today's record like a daily one`() {
        // 每周 N 次没有固定的应做日，哪天都能记：今天还没记就算等着记
        val weekly = history(start to stage.copy(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3), title = "俯卧撑", startDate = start)
        val g = StatsCalculator.stageGoal(weekly, start)!!
        assertTrue(g.pendingToday)
        assertEquals(10000.0 / 365, g.neededPerDay!!, 1e-9)
    }
}
