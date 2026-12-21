package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.usecase.workspace.FindRelated
import com.dailyprogress.app.domain.usecase.workspace.RelatedResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 最多勾几条一起讨论：连同当前这条正好是附带上限 5 条（决定 24） */
const val RELATED_MAX_CHECKED = 4

data class RelatedUiState(
    val result: RelatedResult? = null,       // null：还在找，或者当前这条记录已经不在了
    val checked: Set<Long> = emptySet(),
    val loading: Boolean = true,
) {
    val full: Boolean get() = checked.size >= RELATED_MAX_CHECKED
}

class RelatedViewModel(private val entryId: Long, find: FindRelated) : ViewModel() {
    private val _uiState = MutableStateFlow(RelatedUiState())
    val uiState: StateFlow<RelatedUiState> = _uiState

    init {
        viewModelScope.launch {
            val result = find.find(entryId)
            _uiState.update { it.copy(result = result, loading = false) }
        }
    }

    /** 勾或取消一条。勾满 4 条以后没勾的勾不上，已经勾的可以取消 */
    fun toggle(id: Long) {
        _uiState.update { state ->
            when {
                id in state.checked -> state.copy(checked = state.checked - id)
                state.full -> state
                state.result?.candidates?.none { it.entry.id == id } != false -> state
                else -> state.copy(checked = state.checked + id)
            }
        }
    }
}
