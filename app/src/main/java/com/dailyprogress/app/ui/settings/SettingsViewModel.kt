package com.dailyprogress.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.repository.AiConfigRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** 设置首页只跟着一样东西变：“AI 服务”那一行的小字是现在用的模型，没配置好是“还没有配置” */
class SettingsViewModel(config: AiConfigRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState

    init {
        viewModelScope.launch {
            combine(config.configured(), config.observeCurrent()) { configured, current -> configured to current?.model }
                .collect { (configured, model) -> _uiState.value = SettingsUiState(model?.takeIf { configured } ?: "还没有配置") }
        }
    }
}
