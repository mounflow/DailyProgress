package com.dailyprogress.app.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.sync.SyncOutcome
import com.dailyprogress.app.domain.sync.SyncProblem
import com.dailyprogress.app.domain.sync.SyncSummary
import com.dailyprogress.app.domain.usecase.sync.SyncUseCases
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SyncRole { PICK, HOST, JOIN }
enum class SyncPhase { IDLE, WAITING, SYNCING, DONE, FAILED }

data class SyncUiState(
    val role: SyncRole = SyncRole.PICK,
    val phase: SyncPhase = SyncPhase.IDLE,
    val code: String = "",                 // host：本机生成的配对码
    val hosts: List<String> = emptyList(), // host：本机的 Wi-Fi IPv4 地址
    val port: Int? = null,                 // host：监听的端口
    val address: String = "",              // join：另一台手机屏幕上显示的地址
    val codeInput: String = "",            // join：输入的配对码
    val summary: SyncSummary? = null,
    val problem: SyncProblem? = null,
    val confirmJoin: Boolean = false,     // 正在问“用对方的数据覆盖这台手机？”
)

/**
 * 手机间同步（同一 Wi-Fi 下直接覆盖）。
 * 一台点「让另一台手机连我」当数据来源等着，另一台填地址和配对码连过来，确认后用对方的数据覆盖本机。
 */
class SyncViewModel(private val sync: SyncUseCases) : ViewModel() {
    private val _uiState = MutableStateFlow(SyncUiState())
    val uiState: StateFlow<SyncUiState> = _uiState
    private var job: Job? = null

    /** 回到最开始的「选一边」状态，正在等的也停掉 */
    fun reset() {
        job?.cancel()
        job = null
        _uiState.value = SyncUiState()
    }

    fun startHost() {
        if (_uiState.value.phase == SyncPhase.WAITING) return
        val code = sync.newCode()
        _uiState.value = SyncUiState(role = SyncRole.HOST, phase = SyncPhase.WAITING, code = code, hosts = sync.localAddresses())
        job = viewModelScope.launch {
            val outcome = sync.host(code) { port -> _uiState.update { it.copy(port = port) } }
            finish(outcome)
        }
    }

    /** Android 17 上没给「附近的设备」权限：在选边页面上说明 */
    fun permissionDenied() = _uiState.update { it.copy(problem = SyncProblem.NO_PERMISSION) }

    fun chooseJoin() {
        job?.cancel()
        _uiState.value = SyncUiState(role = SyncRole.JOIN, phase = SyncPhase.IDLE)
    }

    fun onAddressChange(value: String) = _uiState.update { it.copy(address = value) }

    fun onCodeInputChange(value: String) = _uiState.update { it.copy(codeInput = value) }

    /** 点“开始同步”：地址或配对码没填先报错；填好了先问一句“覆盖这台手机？”，确认了才连 */
    fun startJoin() {
        val state = _uiState.value
        if (state.phase == SyncPhase.SYNCING) return
        if (state.address.isBlank()) {
            _uiState.update { it.copy(phase = SyncPhase.FAILED, problem = SyncProblem.BAD_ADDRESS, summary = null) }
            return
        }
        if (state.codeInput.isBlank()) {
            _uiState.update { it.copy(phase = SyncPhase.FAILED, problem = SyncProblem.BAD_CODE, summary = null) }
            return
        }
        _uiState.update { it.copy(confirmJoin = true, summary = null, problem = null) }
    }

    fun cancelJoin() = _uiState.update { it.copy(confirmJoin = false) }

    /** 确认覆盖以后再连对方 */
    fun confirmJoin() {
        val state = _uiState.value
        if (!state.confirmJoin || state.phase == SyncPhase.SYNCING) return
        _uiState.update { it.copy(confirmJoin = false, phase = SyncPhase.SYNCING, summary = null, problem = null) }
        job = viewModelScope.launch {
            finish(sync.join(state.address, state.codeInput))
        }
    }

    private fun finish(outcome: SyncOutcome) {
        when (outcome) {
            is SyncOutcome.Done -> _uiState.update { it.copy(phase = SyncPhase.DONE, summary = outcome.summary, problem = null) }
            is SyncOutcome.Failed -> _uiState.update { it.copy(phase = SyncPhase.FAILED, problem = outcome.problem, summary = null) }
        }
    }
}
