package com.dailyprogress.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.PlanConfig
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.DayItem
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.ItemKind
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.domain.stats.ScheduleRules
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.stats.WeeklyGoal
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.domain.usecase.today.DayData
import com.dailyprogress.app.domain.usecase.today.ManageTasks
import com.dailyprogress.app.domain.usecase.today.ObserveDay
import com.dailyprogress.app.domain.usecase.today.RecordProgress
import com.dailyprogress.app.ui.components.ValueSheetState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

data class TodayItem(
    val kind: ItemKind, val refId: Long, val title: String,
    val subtitle: String,          // 见计划文档
    val state: ItemState?,         // 未来日期为 null
    val recorded: Boolean,         // state 是 DONE 或 PARTIAL
    val value: Double?,            // 计划在这一天的记录值；仅打卡、任务、没有记录为 null
)

data class WeeklyItem(
    val planId: Long, val title: String,
    val progressText: String,      // “本周 2/3”；达到后 “本周 3/3 · 已达成”
    val todayText: String?,        // 这一天有记录时：“今天已记”（仅打卡）、“今天 30/50 个”（有目标）、“今天 10 个”（无目标）；没有记录为 null
    val state: ItemState?,         // 仅打卡且有记录是 DONE；有目标：记录值达到目标 DONE，否则 PARTIAL；无目标且有记录 DONE；没有记录 null
    val doneThisWeek: Int = 0,     // 本周已经做了几次；行右边“本周 / N/M”用
    val quota: Int = 0,            // 一周要做的次数
)

data class TodayUiState(
    val date: LocalDate, val today: LocalDate,
    val dayTitle: String,          // Formatting.dayTitle(date, today)
    val isToday: Boolean, val isFuture: Boolean,
    val summary: String,           // “3/5 已完成”（当日清单的 done/due）；当日清单为空时是 ""
    val items: List<TodayItem>, val weeklyGoals: List<WeeklyItem>,
    val sheet: ValueSheetState?, val taskForm: TaskFormState?, val undoTask: Task?,
    val stageGoals: List<StageGoal> = emptyList(),   // 只在看今天时有内容；见 DayData.stageGoals
    val done: Int = 0,             // 当日清单的 done/due（和 summary 是同一对数），清单表头的进度环用
    val due: Int = 0,
)

private data class Overlay(
    val sheet: ValueSheetState? = null,
    val form: TaskFormState? = null,
    val undo: Task? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    observeDay: ObserveDay,
    private val recordProgress: RecordProgress,
    private val manageTasks: ManageTasks,
    private val clock: Clock,
) : ViewModel() {
    private val _today = MutableStateFlow(LocalDate.now(clock))
    private val _date = MutableStateFlow(_today.value)
    private val _data = MutableStateFlow<DayData?>(null)
    private val _overlay = MutableStateFlow(Overlay())

    init {
        viewModelScope.launch {
            _date.flatMapLatest { date ->
                _today.flatMapLatest { today -> observeDay.day(date, today) }
            }.collect { _data.value = it }
        }
    }

    val uiState: StateFlow<TodayUiState> = combine(_data, _date, _today, _overlay) { data, date, today, overlay ->
        buildState(data, date, today, overlay)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, buildState(null, _today.value, _today.value, Overlay()))

    /** 重读时钟；选中的是旧“今天”时跟到新“今天”，选的是别的日期则不动 */
    fun refreshToday() {
        val newToday = LocalDate.now(clock)
        if (newToday == _today.value) return
        if (_date.value == _today.value) _date.value = newToday
        _today.value = newToday
    }

    fun previousDay() { _date.update { it.minusDays(1) } }
    fun nextDay() { _date.update { it.plusDays(1) } }
    fun goToToday() { _date.value = _today.value }

    fun onItemClick(item: TodayItem) {
        if (isFuture()) return
        when (item.kind) {
            ItemKind.TASK -> viewModelScope.launch { manageTasks.setDone(item.refId, !item.recorded, _today.value) }
            ItemKind.PLAN -> {
                if (configFor(item.refId)?.valueType == ValueType.NONE) {
                    viewModelScope.launch { recordProgress.toggleCheckIn(item.refId, _date.value) }
                } else {
                    openSheet(item.refId)
                }
            }
        }
    }

    fun onWeeklyClick(goal: WeeklyItem) {
        if (isFuture()) return
        if (configFor(goal.planId)?.valueType == ValueType.NONE) {
            viewModelScope.launch { recordProgress.toggleCheckIn(goal.planId, _date.value) }
        } else {
            openSheet(goal.planId)
        }
    }

    fun openSheet(planId: Long) {
        val date = _date.value
        val history = _data.value?.histories?.find { it.plan.id == planId } ?: return
        val config = ScheduleRules.effective(history, date)?.config ?: return
        val log = history.logs[date]
        _overlay.update {
            it.copy(
                sheet = ValueSheetState(
                    planId = planId,
                    date = date,
                    title = history.plan.title,
                    valueType = config.valueType,
                    unit = config.valueType.displayUnit(config.unit),
                    target = config.targetValue,
                    hasRecord = log != null,
                    input = log?.value?.let(Formatting::number) ?: "",
                    error = null,
                ),
            )
        }
    }

    fun onSheetInput(text: String) {
        _overlay.update { it.copy(sheet = it.sheet?.copy(input = text, error = null)) }
    }

    fun onSheetSave() {
        val sheet = _overlay.value.sheet ?: return
        if (sheet.valueType == ValueType.NONE) return
        viewModelScope.launch {
            afterRecord(recordProgress.saveText(sheet.planId, sheet.date, sheet.input, sheet.valueType))
        }
    }

    fun onSheetQuick(minutes: Double) {
        val sheet = _overlay.value.sheet ?: return
        viewModelScope.launch { afterRecord(recordProgress.saveNumber(sheet.planId, sheet.date, minutes)) }
    }

    fun onSheetFillTarget() {
        val sheet = _overlay.value.sheet ?: return
        val target = sheet.target ?: return
        viewModelScope.launch { afterRecord(recordProgress.saveNumber(sheet.planId, sheet.date, target)) }
    }

    fun onSheetClear() {
        val sheet = _overlay.value.sheet ?: return
        viewModelScope.launch { afterRecord(recordProgress.clear(sheet.planId, sheet.date)) }
    }

    fun onSheetDismiss() { _overlay.update { it.copy(sheet = null) } }

    fun openAddTask() {
        _overlay.update { it.copy(form = TaskFormState(taskId = null, title = "", date = _date.value, error = null)) }
    }

    fun openEditTask(item: TodayItem) {
        _overlay.update { it.copy(form = TaskFormState(taskId = item.refId, title = item.title, date = _date.value, error = null)) }
    }

    fun onTaskTitleChange(text: String) {
        _overlay.update { it.copy(form = it.form?.copy(title = text, error = null)) }
    }

    fun onTaskDateChange(date: LocalDate) {
        _overlay.update { it.copy(form = it.form?.copy(date = date)) }
    }

    fun onTaskSave() { saveTask() }

    fun saveTask() {
        val form = _overlay.value.form ?: return
        viewModelScope.launch {
            val result: Result<*> =
                if (form.taskId == null) manageTasks.add(form.title, form.date)
                else manageTasks.update(form.taskId, form.title, form.date)
            result
                .onSuccess { _overlay.update { it.copy(form = null) } }
                .onFailure { e -> _overlay.update { it.copy(form = it.form?.copy(error = e.message ?: "")) } }
        }
    }

    fun dismissTaskForm() { _overlay.update { it.copy(form = null) } }

    fun deleteTask(item: TodayItem) {
        val task = _data.value?.tasks?.find { it.id == item.refId } ?: return
        viewModelScope.launch {
            manageTasks.delete(item.refId).onSuccess { _overlay.update { it.copy(undo = task) } }
        }
    }

    fun undoDelete() {
        val task = _overlay.value.undo ?: return
        viewModelScope.launch {
            manageTasks.restore(task).onSuccess { _overlay.update { it.copy(undo = null) } }
        }
    }

    fun clearUndo() { _overlay.update { it.copy(undo = null) } }

    private fun isFuture(): Boolean = _date.value.isAfter(_today.value)

    private fun configFor(planId: Long): PlanConfig? =
        _data.value?.histories?.find { it.plan.id == planId }
            ?.let { ScheduleRules.effective(it, _date.value)?.config }

    private fun afterRecord(result: Result<Unit>) {
        result
            .onSuccess { _overlay.update { it.copy(sheet = null) } }
            .onFailure { e -> _overlay.update { it.copy(sheet = it.sheet?.copy(error = e.message ?: "")) } }
    }

    private fun buildState(data: DayData?, date: LocalDate, today: LocalDate, overlay: Overlay): TodayUiState {
        val base = TodayUiState(
            date = date, today = today,
            dayTitle = Formatting.dayTitle(date, today),
            isToday = date == today,
            isFuture = date.isAfter(today),
            summary = "",
            items = emptyList(), weeklyGoals = emptyList(),
            sheet = overlay.sheet, taskForm = overlay.form, undoTask = overlay.undo,
        )
        if (data == null) return base
        val items = data.stats.items.map { it.toTodayItem() }
        val stageGoals = if (date == today) data.stageGoals else emptyList()
        val weekly = data.stats.weeklyGoals.map { it.toWeeklyItem() }
        val summary = if (items.isEmpty()) "" else "${data.stats.done}/${data.stats.due} 已完成"
        return base.copy(summary = summary, items = items, weeklyGoals = weekly, stageGoals = stageGoals, done = data.stats.done, due = data.stats.due)
    }
}

private fun DayItem.toTodayItem(): TodayItem = TodayItem(
    kind = kind,
    refId = refId,
    title = title,
    subtitle = subtitleText(),
    state = state,
    recorded = state == ItemState.DONE || state == ItemState.PARTIAL,
    value = value,
)

private fun DayItem.subtitleText(): String {
    if (kind == ItemKind.TASK || valueType == ValueType.NONE) return ""
    val displayUnit = valueType.displayUnit(unit)
    val target = targetValue
    return if (target == null) {
        if (value != null) "已记 " + Formatting.value(value, displayUnit) else ""
    } else {
        if (value != null) Formatting.progress(value, target, displayUnit)
        else Formatting.value(target, displayUnit)
    }
}

private fun WeeklyGoal.toWeeklyItem(): WeeklyItem {
    val displayUnit = valueType.displayUnit(unit)
    val progressText =
        if (doneThisWeek >= quota) "本周 $doneThisWeek/$quota · 已达成"
        else "本周 $doneThisWeek/$quota"
    val todayText = if (!todayRecorded) null else when {
        valueType == ValueType.NONE || todayValue == null -> "今天已记"
        targetValue != null -> "今天 ${Formatting.progress(todayValue, targetValue, displayUnit)}"
        else -> "今天 ${Formatting.value(todayValue, displayUnit)}"
    }
    val state = when {
        !todayRecorded -> null
        valueType == ValueType.NONE -> ItemState.DONE
        targetValue != null -> if (todayValue != null && todayValue >= targetValue) ItemState.DONE else ItemState.PARTIAL
        else -> ItemState.DONE
    }
    return WeeklyItem(planId, title, progressText, todayText, state, doneThisWeek, quota)
}
