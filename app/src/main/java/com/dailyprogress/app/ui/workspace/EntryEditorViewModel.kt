package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.AppSettingsRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.model.EntryDraft
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant

data class EntryEditorUiState(
    val entryId: Long? = null,                 // null 是新建
    val loading: Boolean = false,              // 编辑已有记录：正在读
    val notFound: Boolean = false,             // 编辑时记录已经不在了
    val title: String = "",
    val content: String = "",
    val category: String? = null,
    val tags: List<String> = emptyList(),
    val categories: List<String> = emptyList(),   // 已有的分类，分类弹层里一行一行
    val allTags: List<String> = emptyList(),      // 已有的标签，标签弹层里的小标签
    val draftRestored: Boolean = false,           // 进来时填上了上次没写完的草稿
    val problem: String? = null,                  // 正文为空就按了保存
    val picker: EntryPicker? = null,              // 分类弹层、标签弹层开着哪个
    val confirm: EntryEditorConfirm? = null,      // 正在问丢弃草稿、放弃修改
    val done: Boolean = false,                     // 页面该关了：保存成功，或者没改就离开、放弃了修改
) {
    val isNew: Boolean get() = entryId == null

    /** 四样里有任何一样：决定“丢弃草稿”按钮出不出来、草稿存不存 */
    val hasContent: Boolean get() = title.isNotEmpty() || content.isNotEmpty() || category != null || tags.isNotEmpty()

    fun draft() = EntryDraft(title, content, category, tags)
}

enum class EntryPicker { CATEGORY, TAGS }
enum class EntryEditorConfirm { DISCARD_DRAFT, LEAVE_EDITED }

/** 编辑：记录刚打开时的样子。用来判断有没有改过，保存时带上原来的创建时间 */
private class Opened(val title: String, val content: String, val category: String?, val tags: List<String>, val createdAt: Instant) {
    fun sameAs(state: EntryEditorUiState) = title == state.title && content == state.content && category == state.category && tags == state.tags
}

class EntryEditorViewModel(
    private val entryId: Long?,
    private val workspace: WorkspaceRepository,
    private val settings: AppSettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    private var opened: Opened? = null
    private var draftJob: Job? = null
    private var saving = false
    private val _uiState = MutableStateFlow(EntryEditorUiState(entryId = entryId, loading = entryId != null))
    val uiState: StateFlow<EntryEditorUiState> = _uiState

    init {
        viewModelScope.launch {
            if (entryId == null) {
                // 只读这一次：之后的改动都由自己写回去，不用跟着别人变
                val draft = settings.observeDraft().first()
                if (!draft.isEmpty) {
                    update { it.copy(title = draft.title, content = draft.content, category = draft.category, tags = draft.tags, draftRestored = true) }
                }
            } else {
                val entry = workspace.get(entryId)
                if (entry == null || entry.deletedAt != null) {
                    update { it.copy(loading = false, notFound = true) }
                    return@launch
                }
                // 没有标题的记录在这里就是空输入框：记下空字符串，这样“没改过”才判断得对
                val title = entry.title ?: ""
                opened = Opened(title, entry.content, entry.category, entry.tags, entry.createdAt)
                update { it.copy(loading = false, title = title, content = entry.content, category = entry.category, tags = entry.tags) }
            }
            launch { workspace.observeCategories().collect { list -> update { it.copy(categories = list) } } }
            launch { workspace.observeTags().collect { list -> update { it.copy(allTags = list) } } }
        }
    }

    fun onTitleChange(text: String) = change { it.copy(title = EntryRules.limit(text, EntryRules.MAX_TITLE)) }

    fun onContentChange(text: String) = change {
        // “写点内容再保存”只留到正文真的有字为止：接着敲空格不把提示弄没，免得看起来像已经能保存了
        val limit = EntryRules.MAX_CONTENT
        val kept = EntryRules.limit(text, limit)
        it.copy(content = kept, problem = if (EntryRules.problem(kept) == null) null else it.problem)
    }

    fun openPicker(picker: EntryPicker) = update { it.copy(picker = picker) }
    fun closePicker() = update { it.copy(picker = null) }

    fun setCategory(name: String) = change { it.copy(category = name) }
    fun clearCategory() = change { it.copy(category = null) }

    /** 分类弹层里“添加”：超过 20 字的部分不要 */
    fun addCategory(text: String) {
        EntryRules.cleanLine(text)?.let { name -> change { it.copy(category = EntryRules.limit(name, EntryRules.MAX_CATEGORY)) } }
    }

    /** 标签弹层里的小标签：选了的取消，没选的加上 */
    fun toggleTag(tag: String) {
        val name = EntryRules.cleanLine(tag) ?: return
        change { state ->
            when {
                name in state.tags -> state.copy(tags = state.tags - name)
                state.tags.size >= EntryRules.MAX_TAGS -> state
                else -> state.copy(tags = state.tags + EntryRules.limit(name, EntryRules.MAX_TAG_LENGTH))
            }
        }
    }

    /** 标签弹层里“添加”：只加不减（已经选了的不动） */
    fun addTag(text: String) {
        val name = EntryRules.cleanLine(text) ?: return
        change { state ->
            when {
                name in state.tags -> state
                state.tags.size >= EntryRules.MAX_TAGS -> state
                else -> state.copy(tags = state.tags + EntryRules.limit(name, EntryRules.MAX_TAG_LENGTH))
            }
        }
    }

    fun save() {
        val state = uiState.value
        if (saving || state.done || state.loading) return
        if (EntryRules.problem(state.content) != null) {
            update { it.copy(problem = "写点内容再保存") }
            return
        }
        saving = true
        viewModelScope.launch {
            try {
                val now = clock.instant()
                workspace.save(
                    WorkspaceEntry(
                        id = entryId ?: 0L, title = state.title, content = state.content, category = state.category, tags = state.tags,
                        createdAt = opened?.createdAt ?: now, updatedAt = now,
                    ),
                )
                if (entryId == null) {
                    // 定时存草稿的那一个不能再跑：不然刚存好的记录会被当成草稿留下来
                    draftJob?.cancel()
                    settings.clearDraft()
                }
                update { it.copy(problem = null, done = true) }
            } catch (_: IllegalArgumentException) {
                // 编辑到一半记录没了（进了回收站或者被清掉）：存不了，关掉页面
                update { it.copy(notFound = true) }
            } finally {
                saving = false
            }
        }
    }

    /** 顶栏“丢弃草稿”点了、确认了以后：四个字段清空，草稿也清掉 */
    fun discardDraft() {
        draftJob?.cancel()
        viewModelScope.launch { settings.clearDraft() }
        update { EntryEditorUiState(entryId = it.entryId, categories = it.categories, allTags = it.allTags) }
    }

    fun requestDiscard() = update { it.copy(confirm = EntryEditorConfirm.DISCARD_DRAFT) }

    /** 返回键和顶栏的返回 */
    fun requestLeave() {
        val state = uiState.value
        if (!state.isNew) {
            // 编辑：没改过直接走；改过先问一句
            val start = opened
            update { if (start == null || start.sameAs(state)) it.copy(done = true) else it.copy(confirm = EntryEditorConfirm.LEAVE_EDITED) }
            return
        }
        // 新建：页面马上要关，最后打的字可能还不到 500 毫秒，现在就存下再走
        draftJob?.cancel()
        viewModelScope.launch {
            storeDraft(uiState.value)
            update { it.copy(done = true) }
        }
    }

    fun confirm() {
        when (uiState.value.confirm) {
            EntryEditorConfirm.DISCARD_DRAFT -> {
                update { it.copy(confirm = null) }
                discardDraft()
            }
            EntryEditorConfirm.LEAVE_EDITED -> update { it.copy(confirm = null, done = true) }
            null -> Unit
        }
    }

    fun cancelConfirm() = update { it.copy(confirm = null) }

    private fun update(edit: (EntryEditorUiState) -> EntryEditorUiState) = _uiState.update(edit)

    /** 新建时任何一样改了都重新计时：停下来 500 毫秒再存草稿 */
    private fun change(edit: (EntryEditorUiState) -> EntryEditorUiState) {
        update(edit)
        if (entryId == null) {
            draftJob?.cancel()
            draftJob = viewModelScope.launch {
                delay(DRAFT_DELAY_MS)
                storeDraft(uiState.value)
            }
        }
    }

    private suspend fun storeDraft(state: EntryEditorUiState) {
        if (state.hasContent) settings.setDraft(state.draft()) else settings.clearDraft()
    }

    private companion object {
        const val DRAFT_DELAY_MS = 500L
    }
}
