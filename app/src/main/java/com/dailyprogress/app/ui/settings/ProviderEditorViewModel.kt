package com.dailyprogress.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.domain.model.ProviderPreset
import com.dailyprogress.app.domain.repository.AiConfigRepository
import com.dailyprogress.app.domain.usecase.ai.TestConnection
import com.dailyprogress.app.domain.usecase.settings.ProviderField
import com.dailyprogress.app.domain.usecase.settings.ProviderForm
import com.dailyprogress.app.domain.usecase.settings.ProviderForms
import com.dailyprogress.app.ui.ai.AiErrorText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.util.Locale

/**
 * 编辑服务商（设计 4.10）。[providerId] 是 null 就是新建。
 * 密钥只在 [ProviderForm.apiKey] 里放这一次新填的；库里存的那个界面永远拿着空的。
 * [done]：存好了、删掉了，回上一页。[notFound]：这一家已经不在了，页面关掉。
 */
data class ProviderEditorUiState(
    val form: ProviderForm = ProviderForm(),
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val showKey: Boolean = false,
    val newModel: String = "",
    val addingModel: Boolean = false,
    val testing: Boolean = false,
    val testResult: String? = null,
    val testFailed: Boolean = false,
    val confirmDelete: Boolean = false,
    val done: Boolean = false,
)

class ProviderEditorViewModel(
    providerId: Long?,
    private val config: AiConfigRepository,
    private val test: TestConnection,
    private val clock: Clock,
) : ViewModel() {
    /** 小于 1 的 id 当作没有这一家 */
    private val id = providerId?.takeIf { it > 0 }
    private val _uiState = MutableStateFlow(ProviderEditorUiState())
    val uiState: StateFlow<ProviderEditorUiState> = _uiState

    /** 同步的“正在存”的闸门：连点两下存会存出两家 */
    private var saving = false

    init {
        if (id == null) {
            _uiState.update { it.copy(loading = false) }
        } else {
            viewModelScope.launch {
                val provider = config.observeProviders().first().firstOrNull { it.id == id }
                _uiState.update {
                    if (provider == null) {
                        it.copy(loading = false, notFound = true)
                    } else {
                        it.copy(
                            loading = false,
                            form = ProviderForm(
                                name = provider.name, baseUrl = provider.baseUrl, models = provider.models, defaultModel = provider.defaultModel,
                                isNew = false, storedKeyUsable = provider.hasKey && !provider.needsKey,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun edit(change: (ProviderForm) -> ProviderForm) = _uiState.update { it.copy(form = change(it.form)) }

    fun onPreset(preset: ProviderPreset) = edit { ProviderForms.choosePreset(it, preset) }
    fun onNameChange(text: String) = edit { it.copy(name = text) }
    fun onBaseUrlChange(text: String) = edit { it.copy(baseUrl = text) }
    fun onKeyChange(text: String) = edit { it.copy(apiKey = text) }
    fun toggleKey() = _uiState.update { it.copy(showKey = !it.showKey) }
    fun onNewModelChange(text: String) = _uiState.update { it.copy(newModel = text) }
    fun startAddingModel() = _uiState.update { it.copy(addingModel = true, newModel = "") }

    /** 把输入框里的模型加进去。输入框还开着、里面清空，方便接着加下一个 */
    fun addModel() = _uiState.update { it.copy(form = ProviderForms.addModel(it.form, it.newModel), newModel = "") }
    fun removeModel(model: String) = edit { ProviderForms.removeModel(it, model) }

    /** “测试连接”：用表单现在的值发一条极短的请求。密钥用新填的，没填就是库里存的；模型是默认模型 */
    fun test() {
        val state = _uiState.value
        val form = state.form
        if (state.loading || state.testing || !form.valid) return
        _uiState.update { it.copy(testing = true, testResult = null, testFailed = false) }
        viewModelScope.launch {
            // 表单合格而密钥框是空的，只会是已有的一家：id 一定有
            val key = form.apiKey.trim().ifEmpty { config.storedKey(requireNotNull(id)) }
            val (text, failed) = if (key == null) {
                // 库里存的密钥刚刚读不出来了：和表单里的说法一样，要重新填
                "请填写 API Key" to true
            } else {
                val request = ProviderConfig(form.baseUrl.trim(), key, form.defaultModel ?: form.models.first())
                try {
                    val took = test.test(request)
                    "连接成功，用时 ${String.format(Locale.ROOT, "%.1f", took.toMillis() / 1000.0)} 秒" to false
                } catch (e: AiException) {
                    AiErrorText.short(e.kind) to true
                }
            }
            _uiState.update { it.copy(testing = false, testResult = text, testFailed = failed) }
        }
    }

    /** 存下来：密钥框是空的就是不改密钥。存好了回上一页 */
    fun save() {
        val state = _uiState.value
        val form = state.form
        if (state.loading || state.testing || state.done || saving || !form.valid) return
        saving = true
        viewModelScope.launch {
            try {
                config.saveProvider(
                    AiProvider(
                        id = id ?: 0, name = form.name, baseUrl = form.baseUrl, models = form.models, defaultModel = form.defaultModel,
                        hasKey = false, createdAt = clock.instant(),
                    ),
                    form.apiKey.ifEmpty { null },     // 首尾的空白由仓库去掉；空的就是不改密钥
                )
                _uiState.update { it.copy(done = true) }
            } catch (_: IllegalArgumentException) {
                // 仓库的规矩和表单是同一套，走到这里说明这一家刚好在别处被改了：留在这一页，改一改再存
            } finally {
                saving = false
            }
        }
    }

    /** 删除要先问一句；新建的没有可删的 */
    fun requestDelete() {
        if (id != null) _uiState.update { it.copy(confirmDelete = true) }
    }

    fun cancelDelete() = _uiState.update { it.copy(confirmDelete = false) }

    fun delete() {
        val target = id ?: return
        // 没先问过就不删
        if (!_uiState.value.confirmDelete) return
        _uiState.update { it.copy(confirmDelete = false) }
        viewModelScope.launch {
            config.deleteProvider(target)
            _uiState.update { it.copy(done = true) }
        }
    }
}
