package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.repository.AiAvailability
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.usecase.workspace.EntryDetailData
import com.dailyprogress.app.domain.usecase.workspace.ObserveEntryDetail
import com.dailyprogress.app.domain.workspace.EntryMarkdown
import com.dailyprogress.app.domain.workspace.RelatedEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Clock
import java.time.LocalDate

/** “整理成”的弹层里选的：整理成什么类型，带上哪些可能相关的记录（可以一条都不带） */
data class OrganizeState(
    val type: ArtifactType = ArtifactType.TECH_NOTE,
    val picked: Set<Long> = emptySet(),
    val related: List<RelatedEntry> = emptyList(),
)

data class EntryDetailUiState(
    val data: EntryDetailData? = null,        // null：还在读，或者记录已经不在了
    val loading: Boolean = true,
    val confirmDelete: Boolean = false,
    val done: Boolean = false,                // 删完了，页面该关了
    val today: LocalDate = LocalDate.now(),
    val aiConfigured: Boolean = false,        // 配置了 AI 服务没有：配置了才有“讨论”“整理”
    val organize: OrganizeState? = null,      // “整理成”的弹层开着
)

class EntryDetailViewModel(
    private val entryId: Long,
    observe: ObserveEntryDetail,
    private val workspace: WorkspaceRepository,
    clock: Clock,
    availability: AiAvailability = AiAvailability { flowOf(false) },
) : ViewModel() {
    private var deleting = false
    private val _uiState = MutableStateFlow(EntryDetailUiState(today = LocalDate.now(clock)))
    val uiState: StateFlow<EntryDetailUiState> = _uiState

    init {
        viewModelScope.launch {
            observe.observe(entryId).collect { data ->
                // 记录没了就把“删除”“整理成”的问话收起来；“可能相关”变了，勾的只留还在的
                _uiState.update { state ->
                    state.copy(
                        data = data,
                        loading = false,
                        confirmDelete = if (data == null) false else state.confirmDelete,
                        organize = data?.let { d ->
                            state.organize?.let { sheet ->
                                val ids = d.related.map { it.entry.id }.toSet()
                                sheet.copy(related = d.related, picked = sheet.picked.filter { it in ids }.toSet())
                            }
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            availability.configured().collect { ready -> _uiState.update { it.copy(aiConfigured = ready) } }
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

    /** 打开“整理成”：一开始是技术笔记，可能相关的记录一条都没勾上 */
    fun openOrganize() {
        val data = _uiState.value.data ?: return
        if (_uiState.value.organize != null) return
        _uiState.update { it.copy(organize = OrganizeState(related = data.related)) }
    }

    fun pickType(type: ArtifactType) = _uiState.update { it.copy(organize = it.organize?.copy(type = type)) }

    /** 勾或取消一条可能相关的记录；不在可能相关里的不理 */
    fun togglePick(id: Long) = _uiState.update { state ->
        val sheet = state.organize ?: return@update state
        if (sheet.related.none { it.entry.id == id }) return@update state
        state.copy(organize = sheet.copy(picked = if (id in sheet.picked) sheet.picked - id else sheet.picked + id))
    }

    fun closeOrganize() = _uiState.update { it.copy(organize = null) }

    /** 弹层里选的类型和勾的记录（按“可能相关”里的顺序）；弹层没开着是 null */
    fun organizeRequest(): Pair<ArtifactType, List<Long>>? {
        val sheet = _uiState.value.organize ?: return null
        return sheet.type to sheet.related.map { it.entry.id }.filter { it in sheet.picked }
    }

    /** 把这条记录写成一个 Markdown 文件。记录已经不在了就没有东西可写，返回 false */
    suspend fun exportTo(stream: OutputStream): Boolean {
        val data = _uiState.value.data ?: return false
        val text = EntryMarkdown.render(data.entry, data.artifacts)
        withContext(Dispatchers.IO) { stream.write(text.toByteArray(Charsets.UTF_8)) }
        return true
    }
}
