package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.usecase.workspace.EntryDetailData
import com.dailyprogress.app.domain.usecase.workspace.ObserveEntryDetail
import com.dailyprogress.app.domain.workspace.EntryMarkdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Clock
import java.time.LocalDate

data class EntryDetailUiState(
    val data: EntryDetailData? = null,        // null：还在读，或者记录已经不在了
    val loading: Boolean = true,
    val confirmDelete: Boolean = false,
    val done: Boolean = false,                // 删完了，页面该关了
    val today: LocalDate = LocalDate.now(),
)

class EntryDetailViewModel(
    private val entryId: Long,
    observe: ObserveEntryDetail,
    private val workspace: WorkspaceRepository,
    clock: Clock,
) : ViewModel() {
    private var deleting = false
    private val _uiState = MutableStateFlow(EntryDetailUiState(today = LocalDate.now(clock)))
    val uiState: StateFlow<EntryDetailUiState> = _uiState

    init {
        viewModelScope.launch {
            observe.observe(entryId).collect { data ->
                // 记录没了就把“删除”的那个问话收起来
                _uiState.update { it.copy(data = data, loading = false, confirmDelete = if (data == null) false else it.confirmDelete) }
            }
        }
    }

    fun requestDelete() = _uiState.update { it.copy(confirmDelete = true) }
    fun cancelDelete() = _uiState.update { it.copy(confirmDelete = false) }

    /** 进回收站（30 天内可以恢复），然后关掉页面 */
    fun delete() {
        if (deleting) return
        deleting = true
        _uiState.update { it.copy(confirmDelete = false) }       // 问话先收起来，免得连点两下
        viewModelScope.launch {
            try {
                workspace.moveToTrash(entryId)
            } finally {
                deleting = false
            }
            _uiState.update { it.copy(confirmDelete = false, done = true) }
        }
    }

    /** 把这条记录写成一个 Markdown 文件。记录已经不在了就没有东西可写，返回 false */
    suspend fun exportTo(stream: OutputStream): Boolean {
        val data = _uiState.value.data ?: return false
        val text = EntryMarkdown.render(data.entry, data.artifacts)
        withContext(Dispatchers.IO) { stream.write(text.toByteArray(Charsets.UTF_8)) }
        return true
    }
}
