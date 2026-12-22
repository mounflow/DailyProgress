package com.dailyprogress.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.repository.AiConfigRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** 服务商列表里的一行。界面只知道“密钥还解不解得开”（[needsKey]），不知道密钥 */
data class ProviderRow(
    val id: Long,
    val name: String,
    val models: List<String>,
    val defaultModel: String?,
    val inUse: Boolean,
    val needsKey: Boolean,
)

/**
 * 设置 › AI 服务。[currentModel]、[currentProviderName] 只在现在真的能用的时候才有：
 * 正在用的那一家密钥解不开，按没有配置处理（设计 6.10），这一行不显示。
 * [modelSheet]：“选择模型”的弹层开着。
 */
data class AiSettingsUiState(
    val currentModel: String?,
    val currentProviderName: String?,
    val providers: List<ProviderRow>,
    val keywordExtraction: Boolean,
    val loading: Boolean = true,
    val modelSheet: Boolean = false,
)

data class AiSettingsActions(
    val onBack: () -> Unit = {},
    val onOpenProvider: (Long?) -> Unit = {},   // null：新增
    val onToggleKeywords: () -> Unit = {},
    val onOpenModelSheet: () -> Unit = {},
    val onDismissModelSheet: () -> Unit = {},
    val onPickModel: (Long, String) -> Unit = { _, _ -> },
)

class AiSettingsViewModel(private val config: AiConfigRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(AiSettingsUiState(currentModel = null, currentProviderName = null, providers = emptyList(), keywordExtraction = true))
    val uiState: StateFlow<AiSettingsUiState> = _uiState

    init {
        viewModelScope.launch {
            combine(config.observeProviders(), config.observeCurrent(), config.observeKeywordExtraction()) { providers, current, keywords ->
                val inUse = providers.firstOrNull { it.id == current?.providerId }
                val usable = inUse?.let { it.hasKey && !it.needsKey } == true
                AiSettingsUiState(
                    currentModel = current?.model?.takeIf { usable },
                    currentProviderName = inUse?.name?.takeIf { usable },
                    providers = providers.map { ProviderRow(it.id, it.name, it.models, it.defaultModel, inUse = it.id == current?.providerId, needsKey = it.needsKey) },
                    keywordExtraction = keywords,
                    loading = false,
                )
            }.collect { shown -> _uiState.update { shown.copy(modelSheet = it.modelSheet) } }
        }
    }

    fun openModelSheet() = _uiState.update { it.copy(modelSheet = true) }
    fun dismissModelSheet() = _uiState.update { it.copy(modelSheet = false) }

    /** 全 APP 换成这一家的这个模型。弹层先收起来 */
    fun pickModel(providerId: Long, model: String) {
        dismissModelSheet()
        viewModelScope.launch {
            try {
                config.selectModel(providerId, model)
            } catch (_: IllegalArgumentException) {
                // 这一家或者这个模型刚刚被改掉、删掉了：界面照实显示现在用的是哪个
            }
        }
    }

    fun setKeywordExtraction(enabled: Boolean) = viewModelScope.launch {
        try {
            config.setKeywordExtraction(enabled)
        } catch (_: IOException) {
            // 写不进去（磁盘正忙）：开关跟着设置里的值走，看起来就是没拨动
        }
    }
}
