package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.charCount
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.round

enum class PlanField { TITLE, SCHEDULE, UNIT, TARGET, END_DATE, TOTAL_TARGET }

data class PlanValidationError(val field: PlanField, val message: String)

object PlanValidation {
    fun validate(input: PlanInput, today: LocalDate): List<PlanValidationError> {
        val n = input.normalized()
        val errors = mutableListOf<PlanValidationError>()

        when {
            n.title.isEmpty() -> errors += PlanValidationError(PlanField.TITLE, "名称不能为空")
            n.title.charCount() > 50 -> errors += PlanValidationError(PlanField.TITLE, "名称最多 50 字")
        }

        when {
            n.scheduleType == ScheduleType.WEEKLY_DAYS && n.weekDays.isEmpty() ->
                errors += PlanValidationError(PlanField.SCHEDULE, "至少选择一天")
            n.scheduleType == ScheduleType.WEEKLY_TIMES && (n.timesPerWeek == null || n.timesPerWeek !in 1..6) ->
                errors += PlanValidationError(PlanField.SCHEDULE, "每周次数在 1 到 6 之间，想填 7 请改用“每日”")
        }

        if (n.valueType == ValueType.COUNT && n.unit != null && n.unit.charCount() > 5) {
            errors += PlanValidationError(PlanField.UNIT, "单位最多 5 个字")
        }

        val target = n.targetValue
        if (target != null && n.valueType != ValueType.NONE) {
            when {
                target <= 0.0 -> errors += PlanValidationError(PlanField.TARGET, "每次目标要大于 0")
                target > 100000.0 -> errors += PlanValidationError(PlanField.TARGET, "每次目标不能超过 100000")
                n.valueType == ValueType.COUNT && abs(target * 100 - round(target * 100)) > 1e-6 ->
                    errors += PlanValidationError(PlanField.TARGET, "最多两位小数")
                n.valueType == ValueType.DURATION && abs(target - round(target)) > 1e-6 ->
                    errors += PlanValidationError(PlanField.TARGET, "时长请填整数分钟")
            }
        }

        val endDate = n.endDate
        if (endDate != null && endDate.isBefore(today)) {
            errors += PlanValidationError(PlanField.END_DATE, "截止日期不能早于今天")
        }

        val total = n.totalTarget
        if (total != null) {
            when {
                endDate == null || n.valueType == ValueType.NONE ->
                    errors += PlanValidationError(PlanField.TOTAL_TARGET, "阶段总量需要先填截止日期，并且记录方式是数量或时长")
                total <= 0.0 -> errors += PlanValidationError(PlanField.TOTAL_TARGET, "阶段总量要大于 0")
                n.valueType == ValueType.DURATION && abs(total - round(total)) > 1e-6 ->
                    errors += PlanValidationError(PlanField.TOTAL_TARGET, "时长请填整数分钟")
            }
        }

        return errors
    }
}
