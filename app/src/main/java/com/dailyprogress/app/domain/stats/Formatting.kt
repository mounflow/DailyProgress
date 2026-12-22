package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.PlanConfig
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt

object Formatting {
    private const val WEEKDAY_CHARS = "一二三四五六日"
    const val WEEK_PROGRESS_INACTIVE: String = "本周不计入"

    /** “每天 · 50 个”“每周一三五”“每周 3 次”“每天” */
    fun scheduleSummary(config: PlanConfig): String {
        val base = when (config.scheduleType) {
            ScheduleType.DAILY -> "每天"
            ScheduleType.WEEKLY_DAYS -> "每周" + config.weekDays.sortedBy { it.value }.joinToString("") { WEEKDAY_CHARS[it.value - 1].toString() }
            ScheduleType.WEEKLY_TIMES -> "每周 ${config.timesPerWeek ?: 0} 次"
        }
        val target = config.targetValue
        return if (target == null) base else "$base · ${value(target, config.valueType.displayUnit(config.unit))}"
    }

    /** “12/15 · 80%”；应做为 0 时 “本期没有应做项” */
    fun rate(due: Int, done: Int): String {
        val percent = StatsCalculator.completionRate(due, done) ?: return "本期没有应做项"
        return "$done/$due · $percent%"
    }

    /** “1 小时 30 分钟”“45 分钟” */
    fun duration(minutes: Double): String {
        if (minutes < 60.0) return "${number(minutes)} 分钟"
        val hours = floor(minutes / 60.0).toLong()
        val rest = minutes - hours * 60.0
        return if (abs(rest) < 1e-9) "$hours 小时" else "$hours 小时 ${number(rest)} 分钟"
    }

    /** “50 个”“45 分钟”“3 次”；“分钟”走 duration，“90 分钟”显示成“1 小时 30 分钟” */
    fun value(value: Double, unit: String): String =
        if (unit == "分钟") duration(value) else "${number(value)} $unit"

    /** 只去掉末尾的 .0：50.0 → “50”，12.5 → “12.5”。求和带来的浮点误差先四舍五入到两位小数（1.1 + 2.2 → “3.3”） */
    fun number(value: Double): String {
        val cents = round(value * 100) / 100
        val r = round(cents)
        return if (abs(cents - r) < 1e-9) r.toLong().toString() else cents.toString()
    }

    /** “30/50 个”“45/90 分钟”。时长一律写成分钟：按小时拆开会读成“45/1 小时 30 分钟” */
    fun progress(value: Double, target: Double, unit: String): String = "${number(value)}/${number(target)} $unit"

    /** “12月19日” */
    fun dateLabel(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"

    /** 记录的创建日期：和今天同一年写“12月19日”，不是同一年带上年份“2025年12月19日” */
    fun entryDate(date: LocalDate, today: LocalDate): String = if (date.year == today.year) dateLabel(date) else "${date.year}年${date.monthValue}月${date.dayOfMonth}日"

    /** “今天 · 12月19日 周六”“12月18日 周五” */
    fun dayTitle(date: LocalDate, today: LocalDate): String {
        val label = "${dateLabel(date)} 周${WEEKDAY_CHARS[date.dayOfWeek.value - 1]}"
        return if (date == today) "今天 · $label" else label
    }

    /** “12月19日 21:04”；不是同一年的带上年份“2025年12月19日 21:04” */
    fun dateTime(instant: Instant, zone: ZoneId, today: LocalDate): String {
        val at = instant.atZone(zone)
        val time = String.format(Locale.ROOT, "%02d:%02d", at.hour, at.minute)
        return "${entryDate(at.toLocalDate(), today)} $time"
    }

    /** “12月14日–12月20日” */
    fun rangeLabel(range: DateRange): String = "${dateLabel(range.from)}–${dateLabel(range.to)}"

    /** “2026年12月” */
    fun monthLabel(month: YearMonth): String = "${month.year}年${month.monthValue}月"

    /** active 为 false 时是 WEEK_PROGRESS_INACTIVE；否则 “本周 已记 1/3” */
    fun weekProgress(done: Int, due: Int, active: Boolean): String =
        if (!active) WEEK_PROGRESS_INACTIVE else "本周 已记 $done/$due"

    /** “阶段 45%”，四舍五入到整数百分比 */
    fun stage(progress: Double): String = "阶段 ${(progress * 100).roundToInt()}%"

    /** “2350 / 10000 个”“45 小时 20 分钟 / 100 小时”；没有单位是 “2350 / 10000” */
    fun stageNumbers(goal: StageGoal): String {
        val unit = stageUnit(goal)
        val done = if (unit == "分钟") duration(goal.done) else number(goal.done)
        return "$done / ${stageAmount(goal.target, unit)}"
    }

    /** “23.5%”“14%”，一位小数；达成后一律 “100%”，没达成最多到 99.9% */
    fun stagePercent(goal: StageGoal): String {
        if (goal.reached) return "100%"
        val percent = round(goal.progress * 1000) / 10
        return (if (percent >= 100.0) "99.9" else number(percent)) + "%"
    }

    /** “按时间应到 19% · 还剩 295 天”“今天是最后一天”“目标已达成，比截止日期早 295 天”“目标已达成”；到期没达成时没有可说的，返回 "" */
    fun stageTime(goal: StageGoal): String = when {
        goal.reached -> if (goal.remainingDays > 0) "目标已达成，比截止日期早 ${goal.remainingDays} 天" else "目标已达成"
        goal.finished -> ""
        goal.remainingDays > 0 -> "按时间应到 ${(goal.timeProgress * 100).roundToInt()}% · 还剩 ${goal.remainingDays} 天"
        else -> "今天是最后一天"
    }

    /**
     * 每天做多少，一句一行：“目前每天 34 个”“之后每天 26 个就能完成”，赶不上时是 “之后每天要 30 个”。
     * 没有可比的“目前”时（还没有记录、还没开始、平均下来是 0）只有“之后每天 N 就能完成”；
     * 最后一天是 “还差 7650 个”；到期没达成是 “共完成 9200 个，是目标的 92%”；其余没有，返回空表。
     * N 取整后一定够：按它做，到最后不少于目标。
     */
    fun stagePace(goal: StageGoal): List<String> {
        val unit = stageUnit(goal)
        if (goal.reached) return emptyList()
        if (goal.finished) return listOf("共完成 ${stageAmount(goal.done, unit)}，是目标的 ${minOf((goal.progress * 100).roundToInt(), 99)}%")
        val needed = goal.neededPerDay ?: return listOf("还差 ${stageAmount(goal.remaining, unit)}")
        val neededText = perDay(needed, unit, roundUp = true)
        // 单位是拉丁字母（如 pcs）时和后面的字之间留一个空格；中文单位不留
        val gap = if (neededText.last().code < 128) " " else ""
        val after = "之后每天 $neededText${gap}就能完成"
        val average = goal.averagePerDay
        if (average == null || goal.done <= 0.0 || shownPerDay(average, unit, roundUp = false) <= 0.0) return listOf(after)
        val averageText = "目前每天 ${perDay(average, unit)}"
        return if (needed > average) listOf(averageText, "之后每天要 $neededText") else listOf(averageText, after)
    }

    /**
     * 编辑器里填了阶段总量和截止日期后的提示：“到 2027年12月19日 共 365 天，平均每天约 28 个”。
     * 每天的量向上取整，和卡片上 “之后每天 28 个就能完成” 是同一个数：按它做，到最后一定够。
     */
    fun totalHint(total: Double, unit: String, start: LocalDate, end: LocalDate): String {
        val days = (ChronoUnit.DAYS.between(start, end) + 1).coerceAtLeast(1)
        return "到 ${fullDate(end)} 共 $days 天，平均每天约 ${perDay(total / days, unit, roundUp = true)}"
    }

    /** “2026年12月20日–2027年12月19日 · 共 365 天” */
    fun goalRange(goal: StageGoal): String = "${fullDate(goal.startDate)}–${fullDate(goal.endDate)} · 共 ${goal.totalDays} 天"

    private fun stageUnit(goal: StageGoal): String = goal.valueType.displayUnit(goal.unit)

    /** “2027年12月19日” */
    fun fullDate(date: LocalDate): String = "${date.year}年${date.monthValue}月${date.dayOfMonth}日"

    private fun stageAmount(amount: Double, unit: String): String =
        if (unit.isEmpty()) number(amount) else value(amount, unit)

    /**
     * 每天的量取成多少：分钟取整到分钟；其余 ≥ 10 取整，< 10 保留一位小数。
     * roundUp 时一律向上取整，否则四舍五入
     */
    private fun shownPerDay(amount: Double, unit: String, roundUp: Boolean): Double {
        val coarse = unit == "分钟" || abs(amount) >= 10.0
        return when {
            roundUp -> if (coarse) ceil(amount) else ceil(amount * 10) / 10
            coarse -> round(amount)
            else -> round(amount * 10) / 10
        }
    }

    /** 每天的量的写法：分钟走 duration（“1 小时 6 分钟”）；有单位是 “34 个”；没有单位只有数字 */
    private fun perDay(amount: Double, unit: String, roundUp: Boolean = false): String {
        val shown = shownPerDay(amount, unit, roundUp)
        return when {
            unit == "分钟" -> duration(shown)
            unit.isEmpty() -> number(shown)
            else -> "${number(shown)} $unit"
        }
    }

    /** “仅打卡”“数量 · 每次 50 个”“数量 · 不设目标”“时长 · 每次 30 分钟”“时长 · 不设目标” */
    fun targetSummary(config: PlanConfig): String = when (config.valueType) {
        ValueType.NONE -> "仅打卡"
        ValueType.COUNT ->
            config.targetValue?.let { "数量 · 每次 " + value(it, ValueType.COUNT.displayUnit(config.unit)) } ?: "数量 · 不设目标"
        ValueType.DURATION ->
            config.targetValue?.let { "时长 · 每次 " + value(it, "分钟") } ?: "时长 · 不设目标"
    }

    /** 趋势柱状图的横轴标签：周是周一那天的 “M/d”（如“12/14”），月是 “M月”（如“12月”） */
    fun trendLabel(point: TrendPoint, unit: TrendUnit): String = when (unit) {
        TrendUnit.WEEK -> "${point.from.monthValue}/${point.from.dayOfMonth}"
        TrendUnit.MONTH -> "${point.from.monthValue}月"
    }
}
