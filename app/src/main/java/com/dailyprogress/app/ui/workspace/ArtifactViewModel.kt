package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.usecase.workspace.ArtifactDetail
import com.dailyprogress.app.domain.usecase.workspace.ObserveArtifactDetail
import com.dailyprogress.app.domain.workspace.WorkspaceMarkdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Clock
import java.time.LocalDate

data class ArtifactDetailUiState(
    val detail: ArtifactDetail? = null,     // null：还在读，或者成果已经不在了
    val loading: Boolean = true,
    val confirmDelete: Boolean = false,
    val done: Boolean = false,              // 删完了，页面该关了
    val today: LocalDate = LocalDate.now(),
)

class ArtifactViewModel(
    private val artifactId: Long,
    observe: ObserveArtifactDetail,
    private val artifacts: ArtifactRepository,
    clock: Clock,
) : ViewModel() {
    private var deleting = false
    private val _uiState = MutableStateFlow(ArtifactDetailUiState(today = LocalDate.now(clock)))
    val uiState: StateFlow<ArtifactDetailUiState> = _uiState

    init {
        viewModelScope.launch {
            observe.observe(artifactId).collect { detail ->
                // 成果没了就把“删除”的那个问话收起来
                _uiState.update { it.copy(detail = detail, loading = false, confirmDelete = if (detail == null) false else it.confirmDelete) }
            }
        }
    }

    fun requestDelete() = _uiState.update { it.copy(confirmDelete = true) }
    fun cancelDelete() = _uiState.update { it.copy(confirmDelete = false) }

    /** 进回收站（30 天内可以恢复），然后关掉页面 */
    fun delete() {
        if (deleting) return
        deleting = true
        _uiState.update { it.copy(confirmDelete = false) }
        viewModelScope.launch {
            try {
                artifacts.moveToTrash(artifactId)
            } finally {
                deleting = false
            }
            _uiState.update { it.copy(done = true) }
        }
    }

    /** 把这个成果写成一个 Markdown 文件。成果已经不在了就没有东西可写，返回 false */
    suspend fun exportTo(stream: OutputStream): Boolean {
        val artifact = _uiState.value.detail?.artifact ?: return false
        val text = WorkspaceMarkdown.artifact(artifact)
        withContext(Dispatchers.IO) { stream.write(text.toByteArray(Charsets.UTF_8)) }
        return true
    }
}
