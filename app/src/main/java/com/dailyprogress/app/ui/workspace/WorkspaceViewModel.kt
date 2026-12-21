package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.usecase.workspace.ArtifactRow
import com.dailyprogress.app.domain.usecase.workspace.EntryRow
import com.dailyprogress.app.domain.usecase.workspace.ObserveWorkspace
import com.dailyprogress.app.domain.usecase.workspace.WorkspaceFilter
import com.dailyprogress.app.domain.usecase.workspace.WorkspacePickers
import com.dailyprogress.app.domain.workspace.EntryFilters
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

enum class WorkspaceTab { ENTRIES, ARTIFACTS }

data class WorkspaceUiState(
    val tab: WorkspaceTab = WorkspaceTab.ENTRIES,
    val query: String = "",                     // 输入框里的字，马上跟着变
    val filters: EntryFilters = EntryFilters(),
    val rows: List<EntryRow> = emptyList(),     // 记录分页搜过、筛过以后剩下的行
    val artifacts: List<ArtifactRow> = emptyList(),   // 成果分页搜过、筛过以后剩下的行
    val artifactTotal: Int = 0,                  // 不在回收站里的成果数：决定是“还没有成果”还是“没有找到”
    val type: ArtifactType? = null,             // 成果分页的类型筛选；null 是全部
    val total: Int = 0,                         // 不在回收站里的记录数：决定是“还没有记录”还是“没有找到”
    val categories: List<String> = emptyList(),   // 筛选弹层里可选的
    val tags: List<String> = emptyList(),
    val filterOpen: Boolean = false,
    val loaded: Boolean = false,                // 第一次读到数据库以后才是 true：之前不亮“还没有记录”
    val today: LocalDate = LocalDate.now(),
) {
    val hasQueryOrFilters: Boolean get() = query.isNotEmpty() || !filters.isEmpty
}

/** 数据库里有的东西，和（停笔 200 毫秒以后）真正拿去搜的关键词 */
private data class Source(val entries: List<EntryRow>, val artifacts: List<ArtifactRow>, val pickers: WorkspacePickers, val search: String, val today: LocalDate)

private data class Controls(val tab: WorkspaceTab, val query: String, val filters: EntryFilters, val type: ArtifactType?, val filterOpen: Boolean)

class WorkspaceViewModel(
    observe: ObserveWorkspace,
    private val clock: Clock,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _tab = MutableStateFlow(WorkspaceTab.ENTRIES)
    private val _query = MutableStateFlow("")
    private val _filters = MutableStateFlow(EntryFilters())
    private val _type = MutableStateFlow<ArtifactType?>(null)
    private val _filterOpen = MutableStateFlow(false)
    private val _today = MutableStateFlow(LocalDate.now(clock))
    private val _uiState = MutableStateFlow(WorkspaceUiState(today = _today.value))
    val uiState: StateFlow<WorkspaceUiState> = _uiState

    init {
        viewModelScope.launch {
            val source = combine(
                observe.entries(), observe.artifacts(), observe.pickers(),
                // 清空关键词时立刻回到全部，不用等
                _query.debounce { if (it.isEmpty()) 0L else SEARCH_DELAY_MS },
                _today,
            ) { entries, artifacts, pickers, search, today -> Source(entries, artifacts, pickers, search, today) }
            val controls = combine(_tab, _query, _filters, _type, _filterOpen) { tab, query, filters, type, open ->
                Controls(tab, query, filters, type, open)
            }
            combine(source, controls) { src, ctl -> build(src, ctl) }
                .flowOn(computeDispatcher)
                .collect { _uiState.value = it }
        }
    }

    fun onTabChange(tab: WorkspaceTab) { _tab.value = tab }
    fun onQueryChange(text: String) { _query.value = text }
    fun setFilter(filters: EntryFilters) { _filters.value = filters }
    fun setType(type: ArtifactType?) { _type.value = type }
    fun openFilter() { _filterOpen.value = true }
    fun closeFilter() { _filterOpen.value = false }

    /** 关键词、筛选、类型都回到空 */
    fun clearFilters() {
        _query.value = ""
        _filters.value = EntryFilters()
        _type.value = null
    }

    /** 回到前台时调：过了零点，“今年”可能变了 */
    fun refreshToday() { _today.value = LocalDate.now(clock) }

    private fun build(src: Source, ctl: Controls) = WorkspaceUiState(
        tab = ctl.tab,
        query = ctl.query,
        filters = ctl.filters,
        // 当前分页上的那一页才搜：换过来再搜，不白算
        rows = if (ctl.tab == WorkspaceTab.ENTRIES) WorkspaceFilter.entries(src.entries, src.search, ctl.filters) else emptyList(),
        artifacts = if (ctl.tab == WorkspaceTab.ARTIFACTS) WorkspaceFilter.artifacts(src.artifacts, src.search, ctl.type) else emptyList(),
        type = ctl.type,
        total = src.entries.size,
        artifactTotal = src.artifacts.size,
        categories = src.pickers.categories,
        tags = src.pickers.tags,
        filterOpen = ctl.filterOpen,
        loaded = true,
        today = src.today,
    )

    private companion object {
        const val SEARCH_DELAY_MS = 200L
    }
}
