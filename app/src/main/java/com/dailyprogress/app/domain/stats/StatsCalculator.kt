package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.statusOn
import com.dailyprogress.app.domain.model.ProgressLog
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.model.ValueType
import kotlin.math.roundToInt
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.YearMonth

object StatsCalculator {
    /** 没有记录返回 null；仅打卡是 DONE；没有目标：记录值大于 0 是 DONE，否则 MISSED；有目标：达到目标是 DONE，大于 0 但不到目标是 PARTIAL，否则 MISSED */
    fun itemState(valueType: ValueType, target: Double?, log: ProgressLog?): ItemState? {
        if (log == null) return null
        if (valueType == ValueType.NONE) return ItemState.DONE
        val value = log.value
        if (target == null) return if (value != null && value > 0.0) ItemState.DONE else ItemState.MISSED
        if (value != null && value >= target) return ItemState.DONE
        if (value != null && value > 0.0) return ItemState.PARTIAL
        return ItemState.MISSED
    }

    fun dayStats(date: LocalDate, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task>): DayStats {
        val isFuture = date.isAfter(today)
        val items = mutableListOf<DayItem>()
        val weeklyGoals = mutableListOf<WeeklyGoal>()
        val totalByUnit = linkedMapOf<String, Double>()

        for (h in histories.sortedBy { it.plan.id }) {
            if (!ScheduleRules.isActive(h, date)) continue
            val config = ScheduleRules.effective(h, date)?.config ?: continue
            val log = h.logs[date]

            if (log?.value != null && config.valueType != ValueType.NONE) {
                val unit = config.valueType.displayUnit(config.unit)
                totalByUnit[unit] = (totalByUnit[unit] ?: 0.0) + log.value
            }

            if (config.scheduleType == ScheduleType.WEEKLY_TIMES) {
                val weekStart = date.with(DayOfWeek.MONDAY)
                val weekEnd = date.with(DayOfWeek.SUNDAY)
                var doneThisWeek = 0
                var day = weekStart
                while (!day.isAfter(weekEnd)) {
                    if (isWeeklyDone(h, day)) doneThisWeek++
                    day = day.plusDays(1)
                }
                weeklyGoals += WeeklyGoal(
                    planId = h.plan.id,
                    title = h.plan.title,
                    valueType = config.valueType,
                    unit = config.unit,
                    targetValue = config.targetValue,
                    quota = config.timesPerWeek ?: 0,
                    doneThisWeek = doneThisWeek,
                    todayValue = log?.value,
                    todayRecorded = log != null,
                )
                continue
            }

            if (!ScheduleRules.dueOn(config, date)) continue
            val state = if (isFuture) null else (itemState(config.valueType, config.targetValue, log) ?: ItemState.MISSED)
            items += DayItem(ItemKind.PLAN, h.plan.id, h.plan.title, config.valueType, config.unit, config.targetValue, log?.value, state)
        }

        tasks.filter { it.date == date }
            .sortedWith(compareBy<Task> { it.position }.thenBy { it.id })
            .forEach { t ->
                val state = if (isFuture) null else if (t.doneAt != null) ItemState.DONE else ItemState.MISSED
                items += DayItem(ItemKind.TASK, t.id, t.title, ValueType.NONE, null, null, null, state)
            }

        return DayStats(
            date = date,
            due = items.size,
            done = items.count { it.state == ItemState.DONE },
            items = items,
            weeklyGoals = weeklyGoals,
            totals = totalByUnit.map { UnitTotal(it.key, it.value) },
        )
    }

    fun periodStats(from: LocalDate, to: LocalDate, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task>): PeriodStats {
        val effectiveTo = if (to.isAfter(today)) today else to
        val planStats = mutableListOf<PlanStats>()
        val totalByUnit = linkedMapOf<String, Double>()
        for (h in histories.sortedBy { it.plan.id }) {
            val config = h.plan.config
            var dailyDue = 0
            var dailyDone = 0
            var dailyPartial = 0
            var weeklyDone = 0
            var totalValue: Double? = null
            var day = from
            while (!day.isAfter(effectiveTo)) {
                val dayConfig = ScheduleRules.effective(h, day)?.config
                if (dayConfig != null && ScheduleRules.isActive(h, day)) {
                    val log = h.logs[day]
                    if (dayConfig.valueType != ValueType.NONE && log?.value != null) {
                        totalValue = (totalValue ?: 0.0) + log.value
                    }
                    if (dayConfig.scheduleType == ScheduleType.WEEKLY_TIMES) {
                        when (itemState(dayConfig.valueType, dayConfig.targetValue, log)) {
                            ItemState.DONE -> weeklyDone++
                            ItemState.PARTIAL -> dailyPartial++
                            else -> Unit
                        }
                    } else if (ScheduleRules.dueOn(dayConfig, day)) {
                        dailyDue++
                        when (itemState(dayConfig.valueType, dayConfig.targetValue, log)) {
                            ItemState.DONE -> dailyDone++
                            ItemState.PARTIAL -> dailyPartial++
                            else -> Unit
                        }
                    }
                }
                day = day.plusDays(1)
            }
            val quotaDue = ScheduleRules.weeklyTimesQuota(h, from, to)
            val due = dailyDue + quotaDue
            val done = dailyDone + minOf(weeklyDone, quotaDue)
            if (due > 0 || (totalValue != null && totalValue > 0.0)) {
                planStats += PlanStats(
                    planId = h.plan.id,
                    title = h.plan.title,
                    scheduleType = config.scheduleType,
                    valueType = config.valueType,
                    unit = config.unit,
                    targetValue = config.targetValue,
                    due = due,
                    done = done,
                    partial = dailyPartial,
                    totalValue = totalValue,
                    stageProgress = stageProgress(h, today),
                    // 用这一段最后一天生效的那个版本；将来的日子算到今天为止
                    schedule = ScheduleRules.effective(h, effectiveTo)?.config?.let(Formatting::scheduleSummary) ?: "",
                )
                if (totalValue != null) {
                    val unit = config.valueType.displayUnit(config.unit)
                    totalByUnit[unit] = (totalByUnit[unit] ?: 0.0) + totalValue
                }
            }
        }
        val tasksInRange = tasks.filter { !it.date.isBefore(from) && !it.date.isAfter(effectiveTo) }
        val tasksDone = tasksInRange.count { it.doneAt != null }
        return PeriodStats(
            from = from,
            to = to,
            due = planStats.sumOf { it.due } + tasksInRange.size,
            done = planStats.sumOf { it.done } + tasksDone,
            plans = planStats,
            tasksDue = tasksInRange.size,
            tasksDone = tasksDone,
            totals = totalByUnit.map { UnitTotal(it.key, it.value) },
        )
    }

    /** 有阶段总量时，从开始日期到 today 的记录值之和除以阶段总量，最多 1.0。不要求有截止日期 */
    fun stageProgress(history: PlanHistory, today: LocalDate): Double? {
        val config = ScheduleRules.effective(history, today)?.config ?: return null
        val target = config.totalTarget ?: return null
        if (target <= 0.0) return null
        return minOf(stageSum(history, today).first / target, 1.0)
    }

    /**
     * 阶段目标。没有可用的阶段总量（今天没有生效的版本、没有总量、总量不大于 0、没有截止日期）时返回 null。
     * 记录只数从开始日期到 today、计划进行中的日子；时间按日历天数从开始日期到截止日期算，暂停不停表。
     */
    fun stageGoal(history: PlanHistory, today: LocalDate): StageGoal? {
        val config = ScheduleRules.effective(history, today)?.config ?: return null
        val target = config.totalTarget ?: return null
        val end = config.endDate ?: return null
        if (target <= 0.0) return null
        val start = history.plan.startDate
        val totalDays = (ChronoUnit.DAYS.between(start, end) + 1).toInt().coerceAtLeast(1)
        val elapsedDays = (ChronoUnit.DAYS.between(start, minOf(today, end)) + 1).toInt().coerceIn(0, totalDays)
        val (sum, recordedDays) = stageSum(history, today)
        // 今天还能不能记一笔：每周固定星期在不是应做日的那天不等记录；每周 N 次哪天都能记，和每天一样。见 StageGoal.pendingToday
        val canRecordToday = config.scheduleType != ScheduleType.WEEKLY_DAYS || ScheduleRules.dueOn(config, today)
        return StageGoal(
            planId = history.plan.id,
            title = history.plan.title,
            valueType = config.valueType,
            unit = config.unit,
            done = sum,
            target = target,
            startDate = start,
            endDate = end,
            totalDays = totalDays,
            elapsedDays = elapsedDays,
            recordedDays = recordedDays,
            status = history.plan.statusOn(today),
            pendingToday = canRecordToday && ScheduleRules.isActive(history, today) && history.logs[today]?.value == null,
            deadlinePassed = today.isAfter(end),
        )
    }

    /** 从开始日期到 today、计划进行中的日子的记录值之和，以及其中有记录的天数 */
    private fun stageSum(history: PlanHistory, today: LocalDate): Pair<Double, Int> {
        var sum = 0.0
        var recordedDays = 0
        var day = history.plan.startDate
        while (!day.isAfter(today)) {
            if (ScheduleRules.isActive(history, day)) {
                val value = history.logs[day]?.value
                if (value != null) {
                    sum += value
                    recordedDays++
                }
            }
            day = day.plusDays(1)
        }
        return sum to recordedDays
    }

    /** 0..100 的整数；应做为 0 返回 null */
    fun completionRate(due: Int, done: Int): Int? = if (due <= 0) null else (done * 100.0 / due).roundToInt()

    fun trend(
        unit: TrendUnit,
        count: Int,
        end: LocalDate,
        today: LocalDate,
        histories: List<PlanHistory>,
        tasks: List<Task>,
        planId: Long? = null,
    ): List<TrendPoint> = (count - 1 downTo 0).map { i ->
        val range = Periods.rangeOf(unit, Periods.shift(end, unit, -i.toLong()))
        val stats = periodStats(range.from, range.to, today, histories, tasks)
        val pair = if (planId == null) {
            stats.due to stats.done
        } else {
            stats.plans.firstOrNull { it.planId == planId }?.let { it.due to it.done } ?: (0 to 0)
        }
        TrendPoint(range.from, range.to, pair.first, pair.second)
    }

    /** 当月每一天，按日期升序 */
    fun monthHeatmap(month: YearMonth, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task>): List<HeatmapCell> =
        (1..month.lengthOfMonth()).map { d ->
            val date = month.atDay(d)
            if (date.isAfter(today)) {
                HeatmapCell(date, 0, 0, isFuture = true)
            } else {
                val s = dayStats(date, today, histories, tasks)
                HeatmapCell(date, s.due, s.done, isFuture = false)
            }
        }

    /** [from, min(to, today)] 的每一天 */
    fun historyCells(history: PlanHistory, from: LocalDate, to: LocalDate, today: LocalDate): List<PlanHistoryCell> {
        val end = if (to.isAfter(today)) today else to
        val cells = mutableListOf<PlanHistoryCell>()
        var day = from
        while (!day.isAfter(end)) {
            cells += PlanHistoryCell(day, historyCellState(history, day))
            day = day.plusDays(1)
        }
        return cells
    }

    /**
     * 把目标期拆成一个个整月，从开始日期所在的月到截止日期所在的月，按时间先后。
     * 每个月只含目标期内的日子：开始日期之前、截止日期之后的日子不算。
     * cells 是 historyCells(history, goal.startDate, goal.endDate, today) 的结果：今天及之前的日子有格子，之后的日子没有，state 记成 null。
     * 截止日期早于开始日期时是空表。
     */
    fun goalMonths(goal: StageGoal, cells: List<PlanHistoryCell>): List<GoalMonth> {
        if (goal.startDate.isAfter(goal.endDate)) return emptyList()
        val byDate = cells.associateBy { it.date }
        val months = mutableListOf<GoalMonth>()
        var month = YearMonth.from(goal.startDate)
        val last = YearMonth.from(goal.endDate)
        while (!month.isAfter(last)) {
            val from = maxOf(month.atDay(1), goal.startDate)
            val to = minOf(month.atEndOfMonth(), goal.endDate)
            val days = mutableListOf<GoalDay>()
            var day = from
            while (!day.isAfter(to)) {
                days += GoalDay(day, byDate[day]?.state)
                day = day.plusDays(1)
            }
            months += GoalMonth(month, days)
            month = month.plusMonths(1)
        }
        return months
    }

    /** 每周 N 次的某一天算不算完成：仅打卡有记录就算；有目标的要达到目标（部分完成不计入完成率） */
    private fun isWeeklyDone(history: PlanHistory, day: LocalDate): Boolean {
        if (!ScheduleRules.isActive(history, day)) return false
        val config = ScheduleRules.effective(history, day)?.config ?: return false
        return itemState(config.valueType, config.targetValue, history.logs[day]) == ItemState.DONE
    }

    private fun historyCellState(history: PlanHistory, day: LocalDate): HistoryCellState {
        if (!ScheduleRules.isActive(history, day)) return HistoryCellState.EXCLUDED
        val config = ScheduleRules.effective(history, day)?.config ?: return HistoryCellState.EXCLUDED
        val state = itemState(config.valueType, config.targetValue, history.logs[day])
        return if (config.scheduleType == ScheduleType.WEEKLY_TIMES) {
            when (state) {
                ItemState.DONE -> HistoryCellState.DONE
                ItemState.PARTIAL -> HistoryCellState.PARTIAL
                else -> HistoryCellState.EXCLUDED
            }
        } else {
            if (!ScheduleRules.dueOn(config, day)) return HistoryCellState.EXCLUDED
            when (state) {
                ItemState.DONE -> HistoryCellState.DONE
                ItemState.PARTIAL -> HistoryCellState.PARTIAL
                else -> HistoryCellState.MISSED
            }
        }
    }

    /** 计划列表和详情用的“本周进度”：done 是本周已记的次数，due 是本周到今天的应做数（每周 N 次就是 N）。今天不进行中时是 WeekProgress(0, 0) */
    fun weekProgress(history: PlanHistory, today: LocalDate): WeekProgress {
        if (!ScheduleRules.isActive(history, today)) return WeekProgress(0, 0)
        val week = Periods.weekOf(today)
        val config = ScheduleRules.effective(history, today)?.config ?: return WeekProgress(0, 0)
        if (config.scheduleType == ScheduleType.WEEKLY_TIMES) {
            var done = 0
            var day = week.from
            while (!day.isAfter(week.to)) {
                if (isWeeklyDone(history, day)) done++
                day = day.plusDays(1)
            }
            return WeekProgress(done, config.timesPerWeek ?: 0)
        }
        val plan = periodStats(week.from, week.to, today, listOf(history), emptyList()).plans.singleOrNull()
            ?: return WeekProgress(0, 0)
        return WeekProgress(plan.done, plan.due)
    }

    /** 从计划开始日期到今天（含）：完成次数；当前记录方式不是仅打卡时，还有进行中日子上的记录值之和（没有值为 null） */
    fun planTotals(history: PlanHistory, today: LocalDate): PlanTotals {
        var done = 0
        var total: Double? = null
        val withValue = history.plan.config.valueType != ValueType.NONE
        var day = history.plan.startDate
        while (!day.isAfter(today)) {
            if (ScheduleRules.isActive(history, day)) {
                val config = ScheduleRules.effective(history, day)?.config
                val log = history.logs[day]
                if (config != null && itemState(config.valueType, config.targetValue, log) == ItemState.DONE) done++
                if (withValue && log?.value != null) total = (total ?: 0.0) + log.value
            }
            day = day.plusDays(1)
        }
        return PlanTotals(done, total)
    }
}
