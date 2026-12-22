package com.dailyprogress.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.domain.repository.AiAvailability
import com.dailyprogress.app.domain.usecase.ai.PlanAdvice
import com.dailyprogress.app.domain.usecase.ai.SuggestPlan
import com.dailyprogress.app.domain.usecase.plan.PlanSuggestionSlot
import com.dailyprogress.app.ui.ai.AiErrorText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

data class PlanAssistUiState(
    val description: String = "",
    val generating: Boolean = false,
    val advice: PlanAdvice? = null,
    val problem: String? = null,             // 红字：为什么没成（文案里不用“失败”）
    val settingsNeeded: Boolean = false,     // 问题出在设置上：旁边给“去设置”
    val aiConfigured: Boolean = false,
    val used: Boolean = false,               // 用了这个建议：回新建计划页
)

/**
 * AI 帮我制定（设计 4.11）：把一句描述交给 [SuggestPlan] 换成计划建议。
 * 生成中不能发、不能用；重新生成先清掉旧建议；没配置好不发。[clock] 留给以后按日期校验用，现在用不上
 */
class PlanAssistViewModel(
    availability: AiAvailability,
    private val suggest: SuggestPlan,
    private val slot: PlanSuggestionSlot,
    @Suppress("UNUSED_PARAMETER") clock: Clock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PlanAssistUiState())
    val uiState: StateFlow<PlanAssistUiState> = _uiState

    init {
        viewModelScope.launch {
            availability.configured().collect { ready -> _uiState.update { it.copy(aiConfigured = ready) } }
        }
    }

    fun onDescriptionChange(text: String) = _uiState.update { it.copy(description = text, problem = null, settingsNeeded = false) }

    /** 发一次：描述空白、正在生成、没配置好都不发；重新生成先清掉旧建议和上次的红字 */
    fun generate() {
        val state = _uiState.value
        if (state.generating || !state.aiConfigured) return
        val text = state.description.trim()
        if (text.isEmpty()) return
        _uiState.update { it.copy(generating = true, advice = null, problem = null, settingsNeeded = false) }
        viewModelScope.launch {
            try {
                val advice = suggest.suggest(text)
                _uiState.update { it.copy(generating = false, advice = advice) }
            } catch (e: AiException) {
                _uiState.update {
                    it.copy(generating = false, problem = AiErrorText.short(e.kind), settingsNeeded = AiErrorText.of(e.kind).settings)
                }
            }
        }
    }

    /** “使用这个计划”：把建议放进交接的地方，回新建计划页。交过一次就不再放（连点两下不会给下次新建计划留一份） */
    fun use() {
        val state = _uiState.value
        if (state.used) return
        val advice = state.advice ?: return
        slot.put(advice.input)
        _uiState.update { it.copy(used = true, advice = null) }
    }
}
