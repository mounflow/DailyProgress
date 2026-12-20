package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import java.time.LocalDate

/**
 * 阶段目标：带阶段总量的计划，到今天为止做到了多少，以及和截止日期对照。
 * 由 [StatsCalculator.stageGoal] 算出；文案在 [Formatting.stageNumbers] 等函数里。
 */
data class StageGoal(
    val planId: Long,
    val title: String,
    val valueType: ValueType,
    val unit: String?,              // 计划配置里的单位；显示时用 valueType.displayUnit(unit)
    val done: Double,               // 到今天为止、计划进行中的日子的记录值之和
    val target: Double,             // 今天生效的阶段总量
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalDays: Int,             // 开始日期到截止日期，含首尾，至少 1
    val elapsedDays: Int,           // 今天是第几天；过了截止日期就等于 totalDays
    val recordedDays: Int,          // 到今天为止有记录的天数
    val status: PlanStatus,         // plan.statusOn(today)
    val pendingToday: Boolean = false,   // 今天应有记录（进行中、是应做日）但还没记。算“目前每天”时今天先不算，算“之后每天”时今天还算一天
    val deadlinePassed: Boolean = false, // 今天已过截止日期。暂停中的计划过了截止日期在列表里仍是“已暂停”，对这个目标来说已经到期
) {
    /** 显示用的进度，最多 100%（PRD 5.2） */
    val progress: Double get() = (done / target).coerceIn(0.0, 1.0)

    /** 时间走了全程的几分之几 */
    val timeProgress: Double get() = elapsedDays.toDouble() / totalDays

    val remaining: Double get() = (target - done).coerceAtLeast(0.0)
    val remainingDays: Int get() = totalDays - elapsedDays
    val reached: Boolean get() = done >= target
    /** 到期了：已结束，或者已经过了截止日期 */
    val finished: Boolean get() = status == PlanStatus.ENDED || deadlinePassed

    /** 目前平均每天做多少；今天还等着记录时不算今天，记完今天它不变 */
    val averagePerDay: Double? get() {
        val days = elapsedDays - (if (pendingToday) 1 else 0)
        return if (days > 0) done / days else null
    }

    /** 接下来平均每天做多少才够；今天还没记时今天也算一天。已结束，或今天是最后一天且还没记时没有这个数 */
    val neededPerDay: Double? get() = when {
        finished || remainingDays <= 0 -> null
        else -> remaining / (remainingDays + (if (pendingToday) 1 else 0))
    }
}
