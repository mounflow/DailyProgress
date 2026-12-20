package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek

class ScheduleRulesTest {
    private val active = config()
    private val paused = config(status = PlanStatus.PAUSED)
    private val three = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)

    @Test fun `the creation day is active and the day before is not`() {
        val h = history(d("2026-12-01") to active, startDate = d("2026-12-01"))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-01")))
        assertFalse(ScheduleRules.isActive(h, d("2026-11-30")))
    }

    @Test fun `the pause day is excluded and the resume day is included`() {
        val h = history(d("2026-12-01") to active, d("2026-12-10") to paused, d("2026-12-12") to active)
        assertTrue(ScheduleRules.isActive(h, d("2026-12-09")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-10")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-11")))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-12")))
    }

    @Test fun `the end day is excluded and the day before is included`() {
        val h = history(d("2026-12-01") to active, d("2026-12-20") to config(status = PlanStatus.ENDED))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-19")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-20")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-21")))
    }

    @Test fun `the end date is the last active day`() {
        val h = history(d("2026-12-01") to config(endDate = d("2026-12-15")))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-15")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-16")))
    }

    @Test fun `two revisions on one day take the later one`() {
        val h = history(d("2026-12-01") to active, d("2026-12-10") to paused, d("2026-12-10") to active)
        assertEquals(3L, ScheduleRules.effective(h, d("2026-12-10"))?.id)
        assertTrue(ScheduleRules.isActive(h, d("2026-12-10")))
        assertEquals(1L, ScheduleRules.effective(h, d("2026-12-09"))?.id)
    }

    @Test fun `dueOn follows the schedule`() {
        val monWedFri = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertTrue(ScheduleRules.dueOn(monWedFri, d("2026-12-21")))       // 周一
        assertFalse(ScheduleRules.dueOn(monWedFri, d("2026-12-22")))      // 周二
        assertTrue(ScheduleRules.dueOn(active, d("2026-12-19")))
        assertFalse(ScheduleRules.dueOn(three, d("2026-12-21")))
    }

    @Test fun `the weekly quota of a whole week equals N`() {
        val h = history(d("2026-12-01") to three)
        assertEquals(3, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))
    }

    @Test fun `the weekly quota is prorated by active days and rounded down`() {
        val h = history(d("2026-12-01") to three)
        assertEquals(3, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-16")))   // 7 天：3×7÷7
        assertEquals(1, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-13")))   // 4 天：3×4÷7 = 1.71
        assertEquals(1, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-12")))   // 3 天：9÷7 = 1.28
        assertEquals(0, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-11")))   // 2 天：6÷7
    }

    @Test fun `the weekly quota is split when N changes in the middle of a period`() {
        val five = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 5)
        val h = history(d("2026-12-01") to three, d("2026-12-15") to five)
        assertEquals(4, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 3×1÷7 = 0，加 5×6÷7 = 4.28
    }

    @Test fun `the weekly quota skips paused days`() {
        val h = history(d("2026-12-01") to three, d("2026-12-16") to three.copy(status = PlanStatus.PAUSED))
        assertEquals(0, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 只有 14、15 两天进行中：6÷7
        assertEquals(3, ScheduleRules.weeklyTimesQuota(h, d("2026-12-07"), d("2026-12-13")))
    }

    @Test fun `the weekly quota counts from the creation day`() {
        val h = history(d("2026-12-17") to three, startDate = d("2026-12-17"))
        assertEquals(1, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 17、18、19 三天：9÷7
        assertEquals(2, ScheduleRules.activeDays(h, d("2026-12-14"), d("2026-12-18")))
    }

    @Test fun `an edit that keeps N does not split the period`() {
        val edited = three.copy(targetValue = 20.0)          // 只改了目标，N 不变
        val h = history(d("2026-12-14") to three, d("2026-12-16") to edited)
        assertEquals(3, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 3×7÷7
    }

    @Test fun `a pause inside the period is prorated once`() {
        val h = history(
            d("2026-12-14") to three,
            d("2026-12-16") to three.copy(status = PlanStatus.PAUSED),
            d("2026-12-17") to three,
        )
        assertEquals(2, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 6 天进行中：3×6÷7 = 2.57
    }

    @Test fun `a month with a two-day pause keeps the prorated quota`() {
        val h = history(
            d("2026-11-01") to three,
            d("2026-11-10") to three.copy(status = PlanStatus.PAUSED),
            d("2026-11-12") to three,
            startDate = d("2026-11-01"),
        )
        assertEquals(12, ScheduleRules.weeklyTimesQuota(h, d("2026-11-01"), d("2026-11-30")))  // 28 天：3×28÷7
    }
}
