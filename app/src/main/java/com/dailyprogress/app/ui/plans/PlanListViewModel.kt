package com.dailyprogress.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.usecase.plan.ObservePlanList
import com.dailyprogress.app.domain.usecase.plan.PlanListData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

data class PlanListUiState(val today: LocalDate, val data: PlanListData?, val endedExpanded: Boolean)

class PlanListViewModel(observePlanList: ObservePlanList, private val clock: Clock) : ViewModel() {
    private val _today = MutableStateFlow(LocalDate.now(clock))
    private val _expanded = MutableStateFlow(false)
    private val _uiState = MutableStateFlow(PlanListUiState(_today.value, null, false))
    val uiState: StateFlow<PlanListUiState> = _uiState

    init {
        viewModelScope.launch {
            combine(_today, _expanded, observePlanList.observe(_today)) { today, expanded, data ->
                PlanListUiState(today, data, expanded)
            }.collect { _uiState.value = it }
        }
    }

    fun refreshToday() { _today.value = LocalDate.now(clock) }

    fun toggleEnded() {
        _expanded.update { !it }
        _uiState.update { it.copy(endedExpanded = _expanded.value) }
    }
}
