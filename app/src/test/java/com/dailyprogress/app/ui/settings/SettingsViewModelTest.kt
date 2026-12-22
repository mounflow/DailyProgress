package com.dailyprogress.app.ui.settings

import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.domain.model.CurrentModel
import com.dailyprogress.app.domain.repository.AiConfigRepository
import com.dailyprogress.app.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    /** 只记着几样东西的假仓库：这些用例只测那一行小字怎么跟着变 */
    private class FakeConfig : AiConfigRepository {
        val providers = MutableStateFlow<List<AiProvider>>(emptyList())
        val current = MutableStateFlow<CurrentModel?>(null)
        val keywords = MutableStateFlow(true)

        fun add(name: String, vararg models: String, hasKey: Boolean = true, needsKey: Boolean = false): Long {
            val id = providers.value.size + 1L
            providers.value += AiProvider(id, name, "https://$name.example/v1", models.toList(), models.first(), hasKey, needsKey, Instant.EPOCH)
            return id
        }

        override fun configured(): Flow<Boolean> = combine(providers, current) { list, now ->
            list.firstOrNull { it.id == now?.providerId }?.let { it.hasKey && !it.needsKey } == true
        }
        override fun observeProviders(): Flow<List<AiProvider>> = providers
        override fun observeCurrent(): Flow<CurrentModel?> = current
        override fun observeKeywordExtraction(): Flow<Boolean> = keywords
        override fun observeKeywordConsent(): Flow<Boolean> = MutableStateFlow(false)
        override suspend fun setKeywordExtraction(enabled: Boolean) { keywords.value = enabled }
        override suspend fun agreeKeywordExtraction() {}
        override suspend fun saveProvider(provider: AiProvider, apiKey: String?): Long = throw UnsupportedOperationException()
        override suspend fun deleteProvider(id: Long) { providers.value -= providers.value.filter { it.id == id } }
        override suspend fun selectModel(providerId: Long, model: String) { current.value = CurrentModel(providerId, model) }
        override suspend fun requestConfig(): ProviderConfig? = null
        override suspend fun storedKey(providerId: Long): String? = null
    }

    @Test fun `the ai row names the current model`() = runTest(main.dispatcher) {
        val config = FakeConfig()
        val vm = SettingsViewModel(config)
        advanceUntilIdle()
        assertEquals("还没有配置", vm.uiState.value.aiSubtitle)
        val id = config.add("甲", "x", "y")
        advanceUntilIdle()
        assertEquals("还没有配置", vm.uiState.value.aiSubtitle)   // 有服务商了，但还没选中哪一家
        config.selectModel(id, "x")
        advanceUntilIdle()
        assertEquals("x", vm.uiState.value.aiSubtitle)
        // 在“AI 服务”里换了模型，这里跟着换
        config.selectModel(id, "y")
        advanceUntilIdle()
        assertEquals("y", vm.uiState.value.aiSubtitle)
        // 删掉这一家又没有了
        config.deleteProvider(id)
        advanceUntilIdle()
        assertEquals("还没有配置", vm.uiState.value.aiSubtitle)
    }

    @Test fun `a key that cannot be read any more counts as not configured`() = runTest(main.dispatcher) {
        // Review Focus 5：密钥解不开了，按没有配置处理
        val config = FakeConfig()
        val id = config.add("甲", "x")
        config.selectModel(id, "x")
        val vm = SettingsViewModel(config)
        advanceUntilIdle()
        assertEquals("x", vm.uiState.value.aiSubtitle)
        // 换机以后密钥解不开了
        config.providers.value = config.providers.value.map { it.copy(needsKey = true) }
        advanceUntilIdle()
        assertEquals("还没有配置", vm.uiState.value.aiSubtitle)
        // 重新存好密钥
        config.providers.value = config.providers.value.map { it.copy(needsKey = false) }
        advanceUntilIdle()
        assertEquals("x", vm.uiState.value.aiSubtitle)
    }
}
