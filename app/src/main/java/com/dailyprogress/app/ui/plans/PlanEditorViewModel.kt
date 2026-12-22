package com.dailyprogress.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.statusOn
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.domain.stats.PlanValidation
import com.dailyprogress.app.domain.stats.PlanValidationError
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.domain.usecase.plan.PlanSuggestionSlot
import com.dailyprogress.app.domain.usecase.plan.PlanUseCases
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate

data class PlanEditorUiState(
    val isNew: Boolean,
    val loading: Boolean,                  // 编辑已有计划：正在读
    val notFound: Boolean,                 // 计划不存在
    val title: String,
    val scheduleType: ScheduleType,
    val weekDays: Set<DayOfWeek>,
    val timesPerWeek: String,              // 输入框的文本
    val valueType: ValueType,
    val unit: String,
    val target: String,
    val endDate: LocalDate?,
    val totalTarget: String,
    val reactivate: Boolean,               // 保存后回到进行中
    val errors: List<PlanValidationError>,
    val notice: String?,
    val formError: String?,                // 不属于某个字段的失败消息
    val saved: Boolean,
    val totalHint: String? = null,       // “到 2027年12月19日 共 366 天，平均每天约 27 个”；见 PlanEditorViewModel.totalHintFor
) {
    /** errors 里第一个属于这个字段的提示，没有为 null */
    fun errorFor(field: PlanField): String? = errors.firstOrNull { it.field == field }?.message
}

private val NEW_PLAN_STATE = PlanEditorUiState(
    isNew = true, loading = false, notFound = false,
    title = "", scheduleType = ScheduleType.DAILY, weekDays = emptySet(), timesPerWeek = "",
    valueType = ValueType.NONE, unit = "", target = "", endDate = null, totalTarget = "",
    reactivate = false, errors = emptyList(), notice = null, formError = null, saved = false,
)

class PlanEditorViewModel(
    private val planId: Long?,
    private val planUseCases: PlanUseCases,
    private val clock: Clock,
    private val slot: PlanSuggestionSlot? = null,
) : ViewModel() {
    /** 已有计划的开始日期；新建的是今天。决定阶段总量平均到多少天上 */
    private var startDate: LocalDate? = null
    private val _uiState = MutableStateFlow(
        if (planId == null) NEW_PLAN_STATE else NEW_PLAN_STATE.copy(isNew = false, loading = true),
    )
    val uiState: StateFlow<PlanEditorUiState> = _uiState

    init {
        if (planId != null) {
            viewModelScope.launch {
                val plan = planUseCases.get(planId)
                if (plan == null) {
                    update { it.copy(loading = false, notFound = true) }
                } else {
                    val config = plan.config
                    startDate = plan.startDate
                    update {
                        it.copy(
                            loading = false,
                            title = plan.title,
                            scheduleType = config.scheduleType,
                            weekDays = config.weekDays,
                            timesPerWeek = config.timesPerWeek?.toString() ?: "",
                            valueType = config.valueType,
                            unit = config.unit ?: "",
                            target = config.targetValue?.let { v -> Formatting.number(v) } ?: "",
                            endDate = config.endDate,
                            totalTarget = config.totalTarget?.let { v -> Formatting.number(v) } ?: "",
                            reactivate = plan.statusOn(LocalDate.now(clock)) == PlanStatus.ENDED,
                        )
                    }
                }
            }
        }
    }

    /** 从“AI 帮我制定”回来：交接的地方有建议就填进表单（只在新建计划时），取一次就没了 */
    fun takeSuggestion() {
        if (planId != null) return
        val input = slot?.take() ?: return
        update {
            it.copy(
                title = input.title,
                scheduleType = input.scheduleType,
                weekDays = input.weekDays,
                timesPerWeek = input.timesPerWeek?.toString() ?: "",
                valueType = input.valueType,
                unit = input.unit ?: "",
                target = input.targetValue?.let { v -> Formatting.number(v) } ?: "",
                endDate = input.endDate,
                totalTarget = input.totalTarget?.let { v -> Formatting.number(v) } ?: "",
                notice = null, errors = emptyList(), formError = null,
            )
        }
    }

    fun onTitleChange(text: String) = edit { it.copy(title = text) }

    fun onScheduleTypeChange(type: ScheduleType) = edit { it.copy(scheduleType = type) }

    fun onToggleDay(day: DayOfWeek) = edit {
        it.copy(weekDays = if (day in it.weekDays) it.weekDays - day else it.weekDays + day)
    }

    fun onTimesChange(text: String) = edit { it.copy(timesPerWeek = text) }

    fun onValueTypeChange(type: ValueType) = edit {
        it.copy(valueType = type, totalTarget = if (type == ValueType.NONE) "" else it.totalTarget)
    }

    fun onUnitChange(text: String) = edit { it.copy(unit = text) }

    fun onTargetChange(text: String) = edit { it.copy(target = text) }

    fun onEndDateChange(date: LocalDate?) {
        update { s ->
            when {
                date != null -> s.copy(endDate = date, notice = null, errors = emptyList(), formError = null)
                s.totalTarget.isNotBlank() -> s.copy(
                    endDate = null, totalTarget = "",
                    notice = "已去掉截止日期，阶段总量随之清空",
                    errors = emptyList(), formError = null,
                )
                else -> s.copy(endDate = null, notice = null, errors = emptyList(), formError = null)
            }
        }
    }

    fun onTotalTargetChange(text: String) = edit { it.copy(totalTarget = text) }

    fun save() {
        val s = _uiState.value
        if (s.saved || s.loading || s.notFound) return
        val today = LocalDate.now(clock)
        val parseErrors = mutableListOf<PlanValidationError>()

        var times: Int? = null
        if (s.scheduleType == ScheduleType.WEEKLY_TIMES) {
            val text = s.timesPerWeek.trim()
            if (text.isNotEmpty()) {
                times = text.toIntOrNull()
                if (times == null) parseErrors += PlanValidationError(PlanField.SCHEDULE, "请输入数字")
            }
        }
        var target: Double? = null
        if (s.valueType != ValueType.NONE) {
            val text = s.target.trim()
            if (text.isNotEmpty()) {
                val value = text.toDoubleOrNull()
                if (value == null || !value.isFinite()) parseErrors += PlanValidationError(PlanField.TARGET, "请输入数字")
                else target = value
            }
        }
        var totalTarget: Double? = null
        if (s.endDate != null && s.valueType != ValueType.NONE) {
            val text = s.totalTarget.trim()
            if (text.isNotEmpty()) {
                val value = text.toDoubleOrNull()
                if (value == null || !value.isFinite()) parseErrors += PlanValidationError(PlanField.TOTAL_TARGET, "请输入数字")
                else totalTarget = value
            }
        }

        val input = PlanInput(
            title = s.title,
            scheduleType = s.scheduleType,
            weekDays = s.weekDays,
            timesPerWeek = times,
            valueType = s.valueType,
            unit = s.unit,
            targetValue = target,
            endDate = s.endDate,
            totalTarget = totalTarget,
        )
        val validationErrors = PlanValidation.validate(input, today).filter { error -> parseErrors.none { it.field == error.field } }
        val errors = parseErrors + validationErrors
        if (errors.isNotEmpty()) {
            update { it.copy(errors = errors, formError = null) }
            return
        }
        viewModelScope.launch {
            val result: Result<*> =
                if (s.isNew) planUseCases.create(input, today)
                else planUseCases.update(planId!!, input, today, s.reactivate)
            result
                .onSuccess { update { it.copy(saved = true, errors = emptyList(), formError = null) } }
                .onFailure { e -> update { it.copy(formError = e.message ?: "") } }
        }
    }

    private fun edit(transform: (PlanEditorUiState) -> PlanEditorUiState) {
        update { s -> transform(s).copy(errors = emptyList(), formError = null) }
    }

    /** 每次改状态后重算阶段总量的提示 */
    private fun update(transform: (PlanEditorUiState) -> PlanEditorUiState) {
        _uiState.update { s -> transform(s).let { it.copy(totalHint = totalHintFor(it)) } }
    }

    /** 截止日期和阶段总量都填了、总量是正数时：把总量摊到开始日期到截止日期的每一天上；其余情况没有提示 */
    private fun totalHintFor(s: PlanEditorUiState): String? {
        val end = s.endDate ?: return null
        if (s.valueType == ValueType.NONE) return null
        val total = s.totalTarget.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: return null
        val start = startDate ?: LocalDate.now(clock)
        if (end.isBefore(start)) return null
        return Formatting.totalHint(total, s.valueType.displayUnit(s.unit.trim().takeIf { it.isNotEmpty() }), start, end)
    }
}
