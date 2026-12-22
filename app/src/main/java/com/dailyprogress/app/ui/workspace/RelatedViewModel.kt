package com.dailyprogress.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.domain.usecase.ai.RelatedKeywords
import com.dailyprogress.app.domain.usecase.workspace.FindRelated
import com.dailyprogress.app.domain.usecase.workspace.RelatedResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 最多勾几条一起讨论：连同当前这条正好是附带上限 5 条（决定 24） */
const val RELATED_MAX_CHECKED = 4

data class RelatedUiState(
    val result: RelatedResult? = null,       // null：还在找，或者当前这条记录已经不在了
    val checked: Set<Long> = emptySet(),
    val loading: Boolean = true,
    val aiLoading: Boolean = false,          // 正在用 AI 提取关键词
    val aiKeywords: List<String> = emptyList(), // AI 从当前这条记录里提取出来的关键词（只在这一个页面里用）
    val aiFailed: Boolean = false,           // AI 关键词没有提取出来：本机的结果照旧
    val askConsent: Boolean = false,         // 第一次用 AI 找相关记录：先问一句
    val aiConfigured: Boolean = false,       // 配置了 AI 服务没有：没配置时底部是“配置 AI”
) {
    val full: Boolean get() = checked.size >= RELATED_MAX_CHECKED
}

/**
 * 找相关记录（设计 4.5）：先出本机的结果；配置了 AI 而且关键词开关开着，再请 AI 从当前这条记录里提取关键词（设计 6.7），
 * 关键词到了重新算一遍。第一次提取前先问一句（会把这条记录发给服务商），同意过就不再问。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RelatedViewModel(
    private val entryId: Long,
    private val find: FindRelated,
    private val keywords: RelatedKeywords? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RelatedUiState())
    val uiState: StateFlow<RelatedUiState> = _uiState
    private val aiKeywords = MutableStateFlow<List<String>>(emptyList())
    private var extracting: Job? = null
    private var asked = false      // 这一个页面已经问过（设置流会重复给同样的值，问过的不再问；下次进页面再问）

    init {
        viewModelScope.launch {
            // 候选跟着记录和 AI 关键词变：本机结果先出来，关键词到了再给一遍（从候选点进去删掉一条再返回，它就不在了）
            launch {
                aiKeywords.flatMapLatest { find.observe(entryId, it) }.collect { result ->
                    _uiState.update { it.copy(result = result, loading = false) }
                }
            }
            val source = keywords ?: return@launch
            // 设置一直盯着：去设置页配好 AI 再回来（这个页面还留在返回栈里，不会重建），马上就能用
            source.observeSetting().collect { setting ->
                _uiState.update { it.copy(aiConfigured = setting.configured) }
                if (!setting.enabled) return@collect
                when {
                    setting.needsConsent -> if (!asked) {
                        asked = true
                        _uiState.update { it.copy(askConsent = true) }
                    }
                    aiKeywords.value.isEmpty() -> extract()
                }
            }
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

    /** 同意把这条记录发给 AI 提取关键词：以后不再问，现在就发 */
    fun onConsent() {
        if (!_uiState.value.askConsent) return
        _uiState.update { it.copy(askConsent = false) }
        viewModelScope.launch {
            keywords?.agree()
            extract()
        }
    }

    /** 这次不发；以后进这个页面还会再问 */
    fun onDeclineConsent() = _uiState.update { it.copy(askConsent = false) }

    private fun extract() {
        val source = keywords ?: return
        if (extracting != null) return
        _uiState.update { it.copy(aiLoading = true, aiFailed = false) }
        extracting = viewModelScope.launch {
            val content = find.find(entryId)?.current?.content
            if (content != null) {
                try {
                    val found = source.extract(content)
                    aiKeywords.value = found
                    _uiState.update { it.copy(aiLoading = false, aiKeywords = found) }
                } catch (e: AiException) {
                    _uiState.update { it.copy(aiLoading = false, aiFailed = true) }
                }
            } else {
                _uiState.update { it.copy(aiLoading = false) }
            }
            extracting = null
        }
    }
}
