package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import java.time.LocalDate

enum class ItemKind { PLAN, TASK }

/** MISSED 就是 PRD 的“未完成”：这一天没有记录 */
enum class ItemState { DONE, PARTIAL, MISSED }

enum class HistoryCellState { DONE, PARTIAL, MISSED, EXCLUDED }

enum class TrendUnit { WEEK, MONTH }

data class DayItem(
    val kind: ItemKind,
    val refId: Long,
    val title: String,
    val valueType: ValueType,
    val unit: String?,
    val targetValue: Double?,
    val value: Double?,
    val state: ItemState?,
)

data class WeeklyGoal(
    val planId: Long,
    val title: String,
    val valueType: ValueType,
    val unit: String?,
    val targetValue: Double?,
    val quota: Int,
    val doneThisWeek: Int,
    val todayValue: Double?,
    val todayRecorded: Boolean,
)

/** unit 是显示用的单位：“个”“分钟”“次” */
data class UnitTotal(val unit: String, val value: Double)

data class DayStats(
    val date: LocalDate,
    val due: Int,
    val done: Int,
    val items: List<DayItem>,
    val weeklyGoals: List<WeeklyGoal>,
    val totals: List<UnitTotal>,
)

/** DURATION → “分钟”；COUNT → unit ?: “次” */
fun ValueType.displayUnit(unit: String?): String = when (this) {
    ValueType.DURATION -> "分钟"
    ValueType.COUNT -> unit?.takeIf { it.isNotBlank() } ?: "次"
    ValueType.NONE -> "次"
}

data class TrendPoint(val from: LocalDate, val to: LocalDate, val due: Int, val done: Int)

data class PlanStats(
    val planId: Long,
    val title: String,
    val scheduleType: ScheduleType,
    val valueType: ValueType,
    val unit: String?,
    val targetValue: Double?,
    val due: Int,
    val done: Int,
    val partial: Int,
    val totalValue: Double?,
    val stageProgress: Double?,
    /** 这个计划的排期一句话，比如“每天 · 50 个”“每周一三五”：这一段最后一天生效的那个版本 */
    val schedule: String = "",
)

data class PeriodStats(
    val from: LocalDate,
    val to: LocalDate,
    val due: Int,
    val done: Int,
    val plans: List<PlanStats>,
    val tasksDue: Int,
    val tasksDone: Int,
    val totals: List<UnitTotal>,
)

data class HeatmapCell(val date: LocalDate, val due: Int, val done: Int, val isFuture: Boolean)

data class PlanHistoryCell(val date: LocalDate, val state: HistoryCellState)

data class WeekProgress(val done: Int, val due: Int)

data class PlanTotals(val doneCount: Int, val totalValue: Double?)
