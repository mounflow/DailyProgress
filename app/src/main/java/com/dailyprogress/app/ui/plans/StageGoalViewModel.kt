package com.dailyprogress.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.usecase.plan.ObserveStageGoal
import com.dailyprogress.app.domain.usecase.plan.StageGoalData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

data class StageGoalUiState(
    val data: StageGoalData?,       // loaded 为 true 时还是 null：计划不存在；data.goal 为 null：计划没有阶段目标
    val loaded: Boolean,
)

/** 阶段目标页：只看不记，所以只有数据和“今天” */
class StageGoalViewModel(
    private val planId: Long,
    observeStageGoal: ObserveStageGoal,
    private val clock: Clock,
) : ViewModel() {
    private val _today = MutableStateFlow(LocalDate.now(clock))
    private val _uiState = MutableStateFlow(StageGoalUiState(null, false))
    val uiState: StateFlow<StageGoalUiState> = _uiState

    init {
        viewModelScope.launch {
            observeStageGoal.observe(planId, _today).collect { data ->
                _uiState.update { it.copy(data = data, loaded = true) }
            }
        }
    }

    fun refreshToday() { _today.value = LocalDate.now(clock) }
}
