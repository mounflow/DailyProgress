package com.dailyprogress.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.ScheduleRules
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.domain.usecase.plan.ObservePlanDetail
import com.dailyprogress.app.domain.usecase.plan.PlanDetailData
import com.dailyprogress.app.domain.usecase.plan.PlanUseCases
import com.dailyprogress.app.domain.usecase.today.RecordProgress
import com.dailyprogress.app.ui.components.ValueSheetState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

enum class ConfirmKind { PAUSE, END, DELETE }

data class ConfirmRequest(val kind: ConfirmKind, val title: String, val text: String, val confirmLabel: String)

data class PlanDetailUiState(
    val data: PlanDetailData?,
    val loaded: Boolean,            // 读完了；data 为 null 且 loaded 为 true 表示计划不存在
    val confirm: ConfirmRequest?,
    val sheet: ValueSheetState?,    // 点历史热力图的某一天
    val message: String?,           // 一次性的失败提示
    val deleted: Boolean,           // 已删除，界面据此返回
    val today: LocalDate,           // 给热力图标今天
)

class PlanDetailViewModel(
    private val planId: Long,
    observePlanDetail: ObservePlanDetail,
    private val planUseCases: PlanUseCases,
    private val recordProgress: RecordProgress,
    private val clock: Clock,
) : ViewModel() {
    private val _today = MutableStateFlow(LocalDate.now(clock))
    private val _uiState = MutableStateFlow(PlanDetailUiState(null, false, null, null, null, false, LocalDate.now(clock)))
    val uiState: StateFlow<PlanDetailUiState> = _uiState

    init {
        viewModelScope.launch {
            observePlanDetail.observe(planId, _today).collect { data ->
                _uiState.update { it.copy(data = data, loaded = true, today = _today.value) }
            }
        }
    }

    /** 过了零点（或页面回到前台）时重新算“今天”：界面上的“今天”（热力图上那一圈）也跟着换 */
    fun refreshToday() {
        val now = LocalDate.now(clock)
        _today.value = now
        _uiState.update { it.copy(today = now) }
    }

    fun requestPause() {
        _uiState.update {
            it.copy(
                confirm = ConfirmRequest(
                    ConfirmKind.PAUSE, "暂停计划？",
                    "从今天起不再出现在今日页，暂停期间的记录不计入统计。", "暂停",
                ),
            )
        }
    }

    fun requestEnd() {
        _uiState.update {
            it.copy(
                confirm = ConfirmRequest(
                    ConfirmKind.END, "结束计划？",
                    "结束后不再出现在今日页，已有的历史照常保留。", "结束",
                ),
            )
        }
    }

    fun requestDelete() {
        viewModelScope.launch {
            val n = planUseCases.countLogs(planId)
            _uiState.update {
                it.copy(
                    confirm = ConfirmRequest(
                        ConfirmKind.DELETE, "删除计划？",
                        "会同时删除 $n 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。", "删除",
                    ),
                )
            }
        }
    }

    /** 立即生效，不弹确认框 */
    fun resume() = setStatus(PlanStatus.ACTIVE)

    fun confirm() {
        val request = _uiState.value.confirm ?: return
        _uiState.update { it.copy(confirm = null) }
        when (request.kind) {
            ConfirmKind.PAUSE -> setStatus(PlanStatus.PAUSED)
            ConfirmKind.END -> setStatus(PlanStatus.ENDED)
            ConfirmKind.DELETE -> viewModelScope.launch {
                planUseCases.delete(planId)
                    .onSuccess { _uiState.update { it.copy(deleted = true) } }
                    .onFailure { e -> showMessage(e) }
            }
        }
    }

    fun dismissConfirm() { _uiState.update { it.copy(confirm = null) } }

    fun messageShown() { _uiState.update { it.copy(message = null) } }

    /** 点历史热力图的某一天：仅打卡切换记录；数量或时长打开数值弹层 */
    fun openDay(date: LocalDate) {
        val history = _uiState.value.data?.history ?: return
        val config = ScheduleRules.effective(history, date)?.config ?: return
        if (config.valueType == ValueType.NONE) {
            viewModelScope.launch { recordProgress.toggleCheckIn(planId, date) }
            return
        }
        val log = history.logs[date]
        _uiState.update {
            it.copy(
                sheet = ValueSheetState(
                    planId = planId,
                    date = date,
                    title = history.plan.title + " · " + Formatting.dayTitle(date, _today.value),
                    valueType = config.valueType,
                    unit = config.valueType.displayUnit(config.unit),
                    target = config.targetValue,
                    hasRecord = log != null,
                    input = log?.value?.let { v -> Formatting.number(v) } ?: "",
                    error = null,
                ),
            )
        }
    }

    fun onSheetInput(text: String) {
        _uiState.update { it.copy(sheet = it.sheet?.copy(input = text, error = null)) }
    }

    fun onSheetSave() {
        val sheet = _uiState.value.sheet ?: return
        if (sheet.valueType == ValueType.NONE) return
        viewModelScope.launch {
            afterRecord(recordProgress.saveText(sheet.planId, sheet.date, sheet.input, sheet.valueType))
        }
    }

    fun onSheetQuick(minutes: Double) {
        val sheet = _uiState.value.sheet ?: return
        viewModelScope.launch { afterRecord(recordProgress.saveNumber(sheet.planId, sheet.date, minutes)) }
    }

    fun onSheetFillTarget() {
        val sheet = _uiState.value.sheet ?: return
        val target = sheet.target ?: return
        viewModelScope.launch { afterRecord(recordProgress.saveNumber(sheet.planId, sheet.date, target)) }
    }

    fun onSheetClear() {
        val sheet = _uiState.value.sheet ?: return
        viewModelScope.launch { afterRecord(recordProgress.clear(sheet.planId, sheet.date)) }
    }

    fun onSheetDismiss() { _uiState.update { it.copy(sheet = null) } }

    private fun setStatus(status: PlanStatus) {
        viewModelScope.launch {
            planUseCases.setStatus(planId, status, LocalDate.now(clock)).onFailure { e -> showMessage(e) }
        }
    }

    private fun afterRecord(result: Result<Unit>) {
        result
            .onSuccess { _uiState.update { it.copy(sheet = null) } }
            .onFailure { e -> _uiState.update { it.copy(sheet = it.sheet?.copy(error = e.message ?: "")) } }
    }

    private fun showMessage(e: Throwable) {
        _uiState.update { it.copy(message = e.message ?: "") }
    }
}
