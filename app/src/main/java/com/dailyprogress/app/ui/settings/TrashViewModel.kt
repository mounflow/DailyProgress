package com.dailyprogress.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.usecase.workspace.TrashState
import com.dailyprogress.app.domain.usecase.workspace.TrashUseCases
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 回收站里要问一句的收不回来的操作 */
sealed interface TrashTarget {
    data class Entry(val id: Long) : TrashTarget
    data class Artifact(val id: Long) : TrashTarget
    data object Clear : TrashTarget
}

data class TrashUiState(
    val state: TrashState? = null,       // null：还在读
    val loaded: Boolean = false,
    val confirm: TrashTarget? = null,    // 不是 null 就在问“确定吗”
)

class TrashViewModel(private val trash: TrashUseCases) : ViewModel() {
    private val _uiState = MutableStateFlow(TrashUiState())
    val uiState: StateFlow<TrashUiState> = _uiState

    init {
        viewModelScope.launch {
            trash.observe().collect { state -> _uiState.update { it.copy(state = state, loaded = true) } }
        }
    }

    /** 恢复不用问 */
    fun restoreEntry(id: Long) = viewModelScope.launch { trash.restoreEntry(id) }
    fun restoreArtifact(id: Long) = viewModelScope.launch { trash.restoreArtifact(id) }

    fun requestDestroy(target: TrashTarget) = _uiState.update { it.copy(confirm = target) }
    fun requestClear() = requestDestroy(TrashTarget.Clear)
    fun cancel() = _uiState.update { it.copy(confirm = null) }

    /** 问话先收起来，再动手 */
    fun confirm() {
        val target = _uiState.value.confirm ?: return
        _uiState.update { it.copy(confirm = null) }
        viewModelScope.launch {
            when (target) {
                is TrashTarget.Entry -> trash.destroyEntry(target.id)
                is TrashTarget.Artifact -> trash.destroyArtifact(target.id)
                TrashTarget.Clear -> trash.clear()
            }
        }
    }
}
