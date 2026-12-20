package com.dailyprogress.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

/** 计划编辑页和 AI 计划建议共用的输入 */
data class PlanInput(
    val title: String,
    val scheduleType: ScheduleType,
    val weekDays: Set<DayOfWeek> = emptySet(),
    val timesPerWeek: Int? = null,
    val valueType: ValueType,
    val unit: String? = null,
    val targetValue: Double? = null,
    val endDate: LocalDate? = null,
    val totalTarget: Double? = null,
) {
    fun normalized(): PlanInput = copy(
        title = title.trim(),
        weekDays = if (scheduleType == ScheduleType.WEEKLY_DAYS) weekDays else emptySet(),
        timesPerWeek = if (scheduleType == ScheduleType.WEEKLY_TIMES) timesPerWeek else null,
        unit = unit?.trim()?.takeIf { valueType == ValueType.COUNT && it.isNotEmpty() },
        targetValue = if (valueType == ValueType.NONE) null else targetValue,
    )
}

data class PlanConfig(
    val scheduleType: ScheduleType,
    val weekDays: Set<DayOfWeek>,
    val timesPerWeek: Int?,
    val valueType: ValueType,
    val unit: String?,
    val targetValue: Double?,
    val endDate: LocalDate?,
    val totalTarget: Double?,
    val status: PlanStatus,
) {
    companion object {
        fun of(input: PlanInput, status: PlanStatus): PlanConfig {
            val n = input.normalized()
            return PlanConfig(
                scheduleType = n.scheduleType,
                weekDays = n.weekDays,
                timesPerWeek = n.timesPerWeek,
                valueType = n.valueType,
                unit = n.unit,
                targetValue = n.targetValue,
                endDate = n.endDate,
                totalTarget = if (n.valueType == ValueType.NONE) null else n.totalTarget,
                status = status,
            )
        }
    }
}
