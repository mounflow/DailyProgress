package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.repository.ArtifactRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

/**
 * 编辑成果页（设计 4.7）。[changed] 是和刚打开时比标题或正文改没改过；[confirmLeave] 是改过以后要离开，在问“放弃这次修改？”；
 * [saved] 是存好了；[notFound] 成果已经不在了（删掉了、进了回收站）；[done] 页面该关了（存好了、没改就返回、放弃了修改、成果不在了）
 */
data class ArtifactEditorUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val title: String = "",
    val content: String = "",
    val changed: Boolean = false,
    val confirmLeave: Boolean = false,
    val saved: Boolean = false,
    val done: Boolean = false,
)

data class ArtifactEditorActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onContentChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCancelLeave: () -> Unit = {},
    val onConfirmLeave: () -> Unit = {},
)

class ArtifactEditorViewModel(
    private val artifactId: Long,
    private val artifacts: ArtifactRepository,
    clock: Clock,
) : ViewModel() {
    /** 刚打开时的样子：判断有没有改过、保存时带上原来的来源、类型、创建时间 */
    private var opened: Artifact? = null
    private var saving = false
    private val _uiState = MutableStateFlow(ArtifactEditorUiState())
    val uiState: StateFlow<ArtifactEditorUiState> = _uiState

    init {
        viewModelScope.launch {
            val artifact = artifacts.get(artifactId)
            if (artifact == null || artifact.deletedAt != null) {
                _uiState.update { it.copy(loading = false, notFound = true, done = true) }
            } else {
                opened = artifact
                _uiState.update { it.copy(loading = false, title = artifact.title, content = artifact.content, changed = false) }
            }
        }
    }

    /** 标题最多 100 个字 */
    fun onTitleChange(text: String) = change { it.copy(title = EntryRules.limit(text, EntryRules.MAX_TITLE)) }

    fun onContentChange(text: String) = change { it.copy(content = text) }

    /** 顶栏的返回和系统返回键：改过先问一句，没改过直接关 */
    fun onBack() {
        val state = _uiState.value
        if (state.done) return
        if (state.loading || state.notFound || !state.changed) {
            _uiState.update { it.copy(done = true) }
        } else {
            _uiState.update { it.copy(confirmLeave = true) }
        }
    }

    fun cancelLeave() = _uiState.update { it.copy(confirmLeave = false) }

    fun confirmLeave() = _uiState.update { it.copy(confirmLeave = false, done = true) }

    /** 保存：只改标题、正文和更新时间（来源、类型、创建时间都不动）。标题空白不存。成果已经不在了就关掉页面 */
    fun save() {
        val state = _uiState.value
        val original = opened ?: return
        if (saving || state.done || state.loading || state.notFound) return
        if (state.title.isBlank()) return
        saving = true
        viewModelScope.launch {
            try {
                // 先看一眼现在的样子：进了回收站、被删掉的不能改（仓库的 save 不看 deletedAt）
                val current = artifacts.get(artifactId)
                if (current == null || current.deletedAt != null) {
                    _uiState.update { it.copy(saved = false, notFound = true, done = true) }
                    return@launch
                }
                artifacts.save(original.copy(title = state.title, content = state.content))
                _uiState.update { it.copy(saved = true, done = true) }
            } catch (_: IllegalArgumentException) {
                _uiState.update { it.copy(saved = false, notFound = true, done = true) }
            } finally {
                saving = false
            }
        }
    }

    private fun change(edit: (ArtifactEditorUiState) -> ArtifactEditorUiState) {
        val start = opened ?: return
        _uiState.update { state ->
            val next = edit(state)
            next.copy(changed = start.title != next.title || start.content != next.content)
        }
    }
}
