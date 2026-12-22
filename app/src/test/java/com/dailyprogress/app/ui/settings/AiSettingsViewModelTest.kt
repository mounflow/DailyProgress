package com.dailyprogress.app.ui.settings

import com.dailyprogress.app.data.repository.AiConfigRepositoryImpl
import com.dailyprogress.app.data.security.ApiKeyCipher
import com.dailyprogress.app.data.security.KeyProvider
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import com.dailyprogress.app.testutil.testDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
class AiSettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-22T08:00:00Z"))
    private lateinit var container: AppContainer

    @After fun tearDown() { container.close() }

    /** 等界面变成这样：读设置文件是真的 IO，测试的虚拟时钟等不到它 */
    private suspend fun <T> await(flow: StateFlow<T>, ready: (T) -> Boolean): T = withContext(Dispatchers.Default) { withTimeout(5_000) { flow.first { ready(it) } } }

    private suspend fun secondProvider(): Long = container.aiConfigRepository.saveProvider(
        AiProvider(name = "第二家", baseUrl = "https://second.example/v1", models = listOf("a1", "a2"), defaultModel = "a1", hasKey = false, createdAt = clock.instant()),
        "sk-test-456",
    )

    @Test fun `the current model and the providers are listed`() = runTest(main.dispatcher) {
        container = createAiContainer(clock)
        val vm = AiSettingsViewModel(container.aiConfigRepository)
        assertTrue("还没读到的时候是 loading", vm.uiState.value.loading)
        val state = await(vm.uiState) { !it.loading }
        assertEquals("m1", state.currentModel)
        assertEquals("测试服务商", state.currentProviderName)
        assertEquals(listOf(ProviderRow(1, "测试服务商", listOf("m1", "m2"), "m1", inUse = true, needsKey = false)), state.providers)
        assertTrue(state.keywordExtraction)
        assertFalse(state.modelSheet)
    }

    @Test fun `picking a model switches the app to it`() = runTest(main.dispatcher) {
        container = createAiContainer(clock)
        val second = secondProvider()
        val vm = AiSettingsViewModel(container.aiConfigRepository)
        await(vm.uiState) { it.providers.size == 2 }
        vm.openModelSheet()
        assertTrue(vm.uiState.value.modelSheet)
        vm.pickModel(second, "a2")
        assertFalse("选完弹层先收起来", vm.uiState.value.modelSheet)
        val switched = await(vm.uiState) { it.currentModel == "a2" }
        assertFalse(switched.modelSheet)
        assertEquals("第二家", switched.currentProviderName)
        assertEquals(listOf(false, true), switched.providers.map { it.inUse })
        // 全 APP 用的是它
        assertEquals("a2", container.aiConfigRepository.requestConfig()!!.model)
        vm.openModelSheet()
        vm.dismissModelSheet()
        assertFalse(vm.uiState.value.modelSheet)
    }

    @Test fun `the keyword switch is remembered`() = runTest(main.dispatcher) {
        container = createAiContainer(clock)
        val vm = AiSettingsViewModel(container.aiConfigRepository)
        await(vm.uiState) { !it.loading }
        vm.setKeywordExtraction(false)
        await(vm.uiState) { !it.keywordExtraction }
        // 关掉页面再进来还是关着的
        val again = AiSettingsViewModel(container.aiConfigRepository)
        await(again.uiState) { !it.keywordExtraction }
        vm.setKeywordExtraction(true)
        assertTrue("两边看的是同一个设置", await(again.uiState) { it.keywordExtraction }.keywordExtraction)
    }

    @Test fun `a provider with an unusable key asks for the key`() = runTest(main.dispatcher) {
        // Review Focus 5：用密钥甲存的一家，换机以后密钥变成乙，同一个库里的密文解不开了
        container = createAiContainer(clock)
        val otherKey = KeyProvider { SecretKeySpec(ByteArray(32) { 7 }, "AES") }
        val store = testDataStore()
        try {
            val restored = AiConfigRepositoryImpl(container.database.aiDao(), ApiKeyCipher(otherKey), store.store, Dispatchers.Unconfined, clock)
            val vm = AiSettingsViewModel(restored)
            val state = await(vm.uiState) { !it.loading }
            assertEquals(1, state.providers.size)
            assertTrue("应该提示重新输入密钥", state.providers.single().needsKey)
            assertTrue(state.providers.single().inUse)
            // 按没有配置处理：没有当前模型
            assertEquals(null, state.currentModel)
            assertEquals(null, state.currentProviderName)
            assertFalse(restored.configured().first())
        } finally {
            store.close()
        }
    }

    @Test fun `nothing configured lists no model`() = runTest(main.dispatcher) {
        container = createAiContainer(clock, withProvider = false)
        val vm = AiSettingsViewModel(container.aiConfigRepository)
        val state = await(vm.uiState) { !it.loading }
        assertEquals(null, state.currentModel)
        assertEquals(null, state.currentProviderName)
        assertEquals(emptyList<ProviderRow>(), state.providers)
    }
}
