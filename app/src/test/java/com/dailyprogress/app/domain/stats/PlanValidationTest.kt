package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PlanValidationTest {
    private val today = LocalDate.of(2026, 12, 19)

    private fun input(
        title: String = "背单词",
        scheduleType: ScheduleType = ScheduleType.DAILY,
        weekDays: Set<DayOfWeek> = emptySet(),
        timesPerWeek: Int? = null,
        valueType: ValueType = ValueType.COUNT,
        unit: String? = "个",
        targetValue: Double? = 50.0,
        endDate: LocalDate? = null,
        totalTarget: Double? = null,
    ) = PlanInput(title, scheduleType, weekDays, timesPerWeek, valueType, unit, targetValue, endDate, totalTarget)

    private fun fields(input: PlanInput) = PlanValidation.validate(input, today).map { it.field }
    private val none get() = emptyList<PlanField>()

    @Test fun `a valid input has no errors`() = assertEquals(none, fields(input()))

    @Test fun `the title is 1 to 50 characters`() {
        assertEquals(listOf(PlanField.TITLE), fields(input(title = "  ")))
        assertEquals(listOf(PlanField.TITLE), fields(input(title = "字".repeat(51))))
        assertEquals(none, fields(input(title = "字".repeat(50))))
    }

    @Test fun `weekly days needs at least one day`() {
        assertEquals(listOf(PlanField.SCHEDULE), fields(input(scheduleType = ScheduleType.WEEKLY_DAYS)))
        assertEquals(none, fields(input(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY))))
    }

    @Test fun `weekly times must be between 1 and 6`() {
        for (n in listOf(0, 7, -1)) assertEquals("N=$n", listOf(PlanField.SCHEDULE), fields(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = n)))
        assertEquals(listOf(PlanField.SCHEDULE), fields(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = null)))
        for (n in 1..6) assertEquals("N=$n", none, fields(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = n)))
    }

    @Test fun `the unit of a count plan is at most 5 characters, and blank means none`() {
        assertEquals(listOf(PlanField.UNIT), fields(input(unit = "一二三四五六")))
        assertEquals(none, fields(input(unit = "一二三四五")))
        assertEquals(none, fields(input(unit = "   ")))
    }

    @Test fun `the target must be positive, at most 100000, and well formed`() {
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = 0.0)))
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = -1.0)))
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = 100000.01)))
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = 1.234)))
        assertEquals(listOf(PlanField.TARGET), fields(input(valueType = ValueType.DURATION, unit = null, targetValue = 30.5)))
        assertEquals(none, fields(input(valueType = ValueType.DURATION, unit = null, targetValue = 30.0)))
        assertEquals(none, fields(input(targetValue = null)))
    }

    @Test fun `the end date cannot be before today`() {
        assertEquals(listOf(PlanField.END_DATE), fields(input(endDate = d("2026-12-18"))))
        assertEquals(none, fields(input(endDate = today)))
    }

    @Test fun `the total target needs an end date and a value type`() {
        assertEquals(listOf(PlanField.TOTAL_TARGET), fields(input(totalTarget = 3600.0)))
        assertEquals(listOf(PlanField.TOTAL_TARGET), fields(input(valueType = ValueType.NONE, unit = null, targetValue = null, endDate = d("2027-01-18"), totalTarget = 3600.0)))
        assertEquals(listOf(PlanField.TOTAL_TARGET), fields(input(endDate = d("2027-01-18"), totalTarget = 0.0)))
        assertEquals(none, fields(input(endDate = d("2027-01-18"), totalTarget = 3600.0)))
    }

    @Test fun `the messages are the fixed wording`() {
        val input = input(title = " ", scheduleType = ScheduleType.WEEKLY_DAYS, unit = "一二三四五六", targetValue = 0.0, endDate = d("2026-12-18"), totalTarget = 0.0)
        assertEquals(
            listOf(
                PlanField.TITLE to "名称不能为空",
                PlanField.SCHEDULE to "至少选择一天",
                PlanField.UNIT to "单位最多 5 个字",
                PlanField.TARGET to "每次目标要大于 0",
                PlanField.END_DATE to "截止日期不能早于今天",
                PlanField.TOTAL_TARGET to "阶段总量要大于 0",
            ),
            PlanValidation.validate(input, today).map { it.field to it.message },
        )
        assertEquals("每周次数在 1 到 6 之间，想填 7 请改用“每日”", PlanValidation.validate(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 7), today).single().message)
        assertEquals("阶段总量需要先填截止日期，并且记录方式是数量或时长", PlanValidation.validate(input(totalTarget = 3600.0), today).single().message)
        assertEquals("阶段总量要大于 0", PlanValidation.validate(input(endDate = d("2027-01-18"), totalTarget = 0.0), today).single().message)
    }

    @Test fun `normalization drops fields that do not belong to the schedule or the value type`() {
        val n = input(title = "  背单词  ", weekDays = setOf(DayOfWeek.MONDAY), valueType = ValueType.DURATION, unit = "个", endDate = d("2027-01-18"), totalTarget = 10.0).normalized()
        assertEquals("背单词", n.title)
        assertEquals(emptySet<DayOfWeek>(), n.weekDays)      // 排期是每日，星期被清掉
        assertEquals(null, n.unit)                          // 时长的单位固定是分钟，不存单位
        assertEquals(null, n.timesPerWeek)
        assertEquals(10.0, n.totalTarget!!, 0.0)
    }

    @Test fun `config of uses the normalized input and the given status`() {
        assertEquals(emptySet<DayOfWeek>(), PlanConfig.of(input(weekDays = setOf(DayOfWeek.MONDAY)), PlanStatus.ACTIVE).weekDays)
        assertEquals(PlanStatus.PAUSED, PlanConfig.of(input(), PlanStatus.PAUSED).status)
    }
}
