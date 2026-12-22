package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset
import java.time.YearMonth

class FormattingTest {
    private val today = d("2026-12-19")      // 周六

    @Test fun `entry dates carry the year only when it is not this year`() {
        assertEquals("12月19日", Formatting.entryDate(d("2026-12-19"), today))
        assertEquals("1月1日", Formatting.entryDate(d("2026-01-01"), today))
        assertEquals("2025年12月31日", Formatting.entryDate(d("2025-12-31"), today))
        assertEquals("2027年1月1日", Formatting.entryDate(d("2027-01-01"), today))
    }

    @Test fun `conversation times show the date and minute, with the year when it is not this year`() {
        assertEquals("12月19日 21:04", Formatting.dateTime(Instant.parse("2026-12-19T21:04:59Z"), ZoneOffset.UTC, today))
        assertEquals("12月19日 00:05", Formatting.dateTime(Instant.parse("2026-12-19T00:05:00Z"), ZoneOffset.UTC, today))
        assertEquals("2025年12月19日 21:04", Formatting.dateTime(Instant.parse("2025-12-19T21:04:00Z"), ZoneOffset.UTC, today))
        // 时区跟着 clock 走：UTC 的 21:04 在东八区是第二天 05:04
        assertEquals("12月20日 05:04", Formatting.dateTime(Instant.parse("2026-12-19T21:04:00Z"), ZoneOffset.ofHours(8), today))
    }

    @Test fun `schedule summaries`() {
        val monWedFri = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        assertEquals("每天 · 50 个", Formatting.scheduleSummary(config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)))
        assertEquals("每周一三五", Formatting.scheduleSummary(config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = monWedFri)))
        assertEquals("每周 3 次", Formatting.scheduleSummary(config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)))
        assertEquals("每天", Formatting.scheduleSummary(config()))
        assertEquals("每天 · 30 分钟", Formatting.scheduleSummary(config(valueType = ValueType.DURATION, targetValue = 30.0)))
        assertEquals("每天", Formatting.scheduleSummary(config(valueType = ValueType.COUNT, unit = "个")))
    }

    @Test fun `rate text shows counts and percent, or that nothing is due`() {
        assertEquals("12/15 · 80%", Formatting.rate(15, 12))
        assertEquals("2/3 · 67%", Formatting.rate(3, 2))
        assertEquals("0/3 · 0%", Formatting.rate(3, 0))
        assertEquals("本期没有应做项", Formatting.rate(0, 0))
    }

    @Test fun `durations are shown as hours and minutes`() {
        assertEquals("45 分钟", Formatting.duration(45.0))
        assertEquals("1 小时", Formatting.duration(60.0))
        assertEquals("1 小时 30 分钟", Formatting.duration(90.0))
        assertEquals("2 小时", Formatting.duration(120.0))
        assertEquals("0 分钟", Formatting.duration(0.0))
        assertEquals("45.5 分钟", Formatting.duration(45.5))
    }

    @Test fun `values carry their unit`() {
        assertEquals("50 个", Formatting.value(50.0, "个"))
        assertEquals("45 分钟", Formatting.value(45.0, "分钟"))
        assertEquals("3 次", Formatting.value(3.0, "次"))
        assertEquals("12.5 个", Formatting.value(12.5, "个"))
        assertEquals("50", Formatting.number(50.0))
        assertEquals("12.5", Formatting.number(12.5))
    }

    @Test fun `the day title names today`() {
        assertEquals("今天 · 12月19日 周六", Formatting.dayTitle(today, today))
        assertEquals("12月18日 周五", Formatting.dayTitle(d("2026-12-18"), today))
        assertEquals("12月19日", Formatting.dateLabel(d("2026-12-19")))
    }

    @Test fun `week and month labels`() {
        assertEquals("12月14日–12月20日", Formatting.rangeLabel(DateRange(d("2026-12-14"), d("2026-12-20"))))
        assertEquals("2026年12月", Formatting.monthLabel(YearMonth.of(2026, 12)))
        assertEquals("2027年1月", Formatting.monthLabel(YearMonth.of(2027, 1)))
    }

    @Test fun `week progress and stage texts`() {
        assertEquals("本周 已记 1/3", Formatting.weekProgress(1, 3, active = true))
        assertEquals("本周 已记 0/3", Formatting.weekProgress(0, 3, active = true))
        assertEquals("本周不计入", Formatting.weekProgress(1, 3, active = false))
        assertEquals("阶段 45%", Formatting.stage(0.45))
        assertEquals("阶段 100%", Formatting.stage(1.0))
        assertEquals("阶段 0%", Formatting.stage(0.0))
    }

    @Test fun `trend labels name the week start or the month`() {
        assertEquals("12/14", Formatting.trendLabel(TrendPoint(d("2026-12-14"), d("2026-12-20"), 6, 3), TrendUnit.WEEK))
        assertEquals("11/30", Formatting.trendLabel(TrendPoint(d("2026-11-30"), d("2026-12-06"), 0, 0), TrendUnit.WEEK))
        assertEquals("12月", Formatting.trendLabel(TrendPoint(d("2026-12-01"), d("2026-12-31"), 19, 10), TrendUnit.MONTH))
    }

    @Test fun `target summaries`() {
        assertEquals("仅打卡", Formatting.targetSummary(config()))
        assertEquals("数量 · 每次 50 个", Formatting.targetSummary(config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)))
        assertEquals("数量 · 每次 5 次", Formatting.targetSummary(config(valueType = ValueType.COUNT, targetValue = 5.0)))
        assertEquals("数量 · 不设目标", Formatting.targetSummary(config(valueType = ValueType.COUNT, unit = "个")))
        assertEquals("时长 · 每次 30 分钟", Formatting.targetSummary(config(valueType = ValueType.DURATION, targetValue = 30.0)))
        assertEquals("时长 · 不设目标", Formatting.targetSummary(config(valueType = ValueType.DURATION)))
    }

    @Test fun `minutes are formatted as hours and minutes`() {
        assertEquals("1 小时 30 分钟", Formatting.value(90.0, "分钟"))
        assertEquals("2 小时", Formatting.value(120.0, "分钟"))
    }

    @Test fun `sums are shown without floating point noise`() {
        assertEquals("3.3", Formatting.number(1.1 + 2.2))
        assertEquals("24.6", Formatting.number(19.9 + 4.7))
        assertEquals("3.3 km", Formatting.value(1.1 + 2.2, "km"))
        assertEquals("12.5", Formatting.number(12.5))
        assertEquals("50", Formatting.number(50.0))
    }

    @Test fun `a fraction keeps minutes plain even past an hour`() {
        assertEquals("30/50 个", Formatting.progress(30.0, 50.0, "个"))
        assertEquals("15/30 分钟", Formatting.progress(15.0, 30.0, "分钟"))
        assertEquals("45/90 分钟", Formatting.progress(45.0, 90.0, "分钟"))
    }

    private fun goal(
        done: Double = 2350.0, elapsed: Int = 70, status: PlanStatus = PlanStatus.ACTIVE,
        valueType: ValueType = ValueType.COUNT, unit: String? = "个", target: Double = 10000.0, deadlinePassed: Boolean = false,
    ) = StageGoal(1, "俯卧撑", valueType, unit, done, target, d("2026-01-01"), d("2026-12-31"), 365, elapsed, 50, status, deadlinePassed = deadlinePassed)

    @Test fun `stage goal texts say how the goal stands against the deadline`() {
        assertEquals("2350 / 10000 个", Formatting.stageNumbers(goal()))
        assertEquals("23.5%", Formatting.stagePercent(goal()))
        assertEquals("按时间应到 19% · 还剩 295 天", Formatting.stageTime(goal()))
        assertEquals(listOf("目前每天 34 个", "之后每天 26 个就能完成"), Formatting.stagePace(goal()))   // 2350/70=33.6；7650/295=25.9
        assertEquals("14%", Formatting.stagePercent(goal(done = 1400.0)))
        assertEquals(listOf("目前每天 20 个", "之后每天要 30 个"), Formatting.stagePace(goal(done = 1400.0))) // 8600/295=29.2
        assertEquals("今天是最后一天", Formatting.stageTime(goal(elapsed = 365)))
        assertEquals(listOf("还差 7650 个"), Formatting.stagePace(goal(elapsed = 365)))
        assertEquals("100%", Formatting.stagePercent(goal(done = 10000.0)))
        assertEquals("目标已达成，比截止日期早 295 天", Formatting.stageTime(goal(done = 10000.0)))
        assertEquals(emptyList<String>(), Formatting.stagePace(goal(done = 10000.0)))
        assertEquals("目标已达成", Formatting.stageTime(goal(done = 10000.0, elapsed = 365)))
        val ended = goal(done = 9200.0, elapsed = 365, status = PlanStatus.ENDED)
        assertEquals("", Formatting.stageTime(ended))
        assertEquals(listOf("共完成 9200 个，是目标的 92%"), Formatting.stagePace(ended))
        // 暂停中的计划过了截止日期：不说“今天是最后一天”，和到期一样交代结果
        val expired = goal(elapsed = 365, status = PlanStatus.PAUSED, deadlinePassed = true)
        assertEquals("", Formatting.stageTime(expired))
        assertEquals(listOf("共完成 2350 个，是目标的 24%"), Formatting.stagePace(expired))
        assertEquals("目标已达成", Formatting.stageTime(goal(done = 10500.0, elapsed = 365, status = PlanStatus.ENDED)))
        assertEquals(emptyList<String>(), Formatting.stagePace(goal(done = 10500.0, elapsed = 365, status = PlanStatus.ENDED)))
    }

    @Test fun `stage goal texts follow the unit and keep small or huge numbers readable`() {
        val minutes = goal(valueType = ValueType.DURATION, unit = null, done = 2720.0, target = 6000.0)
        assertEquals("45 小时 20 分钟 / 100 小时", Formatting.stageNumbers(minutes))
        assertEquals(listOf("目前每天 39 分钟", "之后每天 12 分钟就能完成"), Formatting.stagePace(minutes))    // 2720/70=38.9；3280/295=11.1
        assertEquals("2350 / 10000 次", Formatting.stageNumbers(goal(unit = null)))   // 数量没填单位时沿用 “次”
        assertEquals(listOf("目前每天 1.4 个", "之后每天要 34 个"), Formatting.stagePace(goal(done = 100.0)))  // 100/70=1.4；9900/295=33.6
        assertEquals(listOf("目前每天 34 pcs", "之后每天 26 pcs 就能完成"), Formatting.stagePace(goal(unit = "pcs")))   // 拉丁字母单位和后面的字之间留一个空格
        assertEquals(listOf("目前每天 2000000 个", "之后每天 2000000 个就能完成"), Formatting.stagePace(goal(done = 140000000.0, target = 730000000.0)))
        assertEquals(listOf("之后每天 34 个就能完成"), Formatting.stagePace(goal(done = 0.0)))   // 还没有记录：不写“目前每天 0 个”
        assertEquals(listOf("之后每天 28 个就能完成"), Formatting.stagePace(goal(done = 0.0, elapsed = 0)))   // 还没开始：10000/365=27.4
    }

    @Test fun `what the card asks for per day is always enough, and it never claims a goal is done before it is`() {
        // “之后每天 N 就能完成”：按 N 做，到最后一定够。不足 10 的数保留一位小数，同样向上取整
        assertEquals(listOf("之后每天 2.8 个就能完成"), Formatting.stagePace(goal(done = 0.0, target = 1000.0, elapsed = 0)))       // 1000/365=2.74
        assertEquals(listOf("目前每天 143 个", "之后每天 0.1 个就能完成"), Formatting.stagePace(goal(done = 9986.0)))   // 还差 14 个、还有 295 天：14/295=0.05
        // 没达成就不显示 100%
        assertEquals("99.9%", Formatting.stagePercent(goal(done = 9996.0)))
        assertEquals(listOf("共完成 9999 个，是目标的 99%"), Formatting.stagePace(goal(done = 9999.0, elapsed = 365, status = PlanStatus.ENDED)))
        // 平均下来是 0 时不写“目前每天 0 分钟”
        assertEquals(listOf("之后每天 21 分钟就能完成"), Formatting.stagePace(goal(valueType = ValueType.DURATION, unit = null, done = 1.0, target = 6000.0)))   // 70 天共 1 分钟；5999/295=20.3
    }

    @Test fun `the editor hint works the total out per day`() {
        // 和卡片上 “之后每天 N 就能完成” 用同一个数：按这个数做，到最后一定够
        assertEquals("到 2027年12月19日 共 365 天，平均每天约 28 个", Formatting.totalHint(10000.0, "个", d("2026-12-20"), d("2027-12-19")))
        assertEquals("到 2027年12月19日 共 365 天，平均每天约 17 分钟", Formatting.totalHint(6000.0, "分钟", d("2026-12-20"), d("2027-12-19")))
        assertEquals("到 2026年12月20日 共 1 天，平均每天约 50", Formatting.totalHint(50.0, "", d("2026-12-20"), d("2026-12-20")))
        assertEquals("到 2027年12月19日 共 365 天，平均每天约 2.8 个", Formatting.totalHint(1000.0, "个", d("2026-12-20"), d("2027-12-19")))
    }

    @Test fun `the goal range names both dates with the year and counts the days`() {
        val g = goal().copy(startDate = d("2026-12-20"), endDate = d("2027-12-19"), totalDays = 365)
        assertEquals("2026年12月20日–2027年12月19日 · 共 365 天", Formatting.goalRange(g))
    }
}
