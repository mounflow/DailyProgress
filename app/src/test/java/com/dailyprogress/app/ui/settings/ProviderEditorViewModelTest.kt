package com.dailyprogress.app.ui.settings

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.data.repository.AiConfigRepositoryImpl
import com.dailyprogress.app.data.security.ApiKeyCipher
import com.dailyprogress.app.data.security.KeyProvider
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.domain.model.ProviderPreset
import com.dailyprogress.app.domain.usecase.settings.ProviderField
import com.dailyprogress.app.domain.usecase.settings.ProviderForm
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import com.dailyprogress.app.testutil.testDataStore
import com.dailyprogress.app.ui.ai.AiErrorText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
class ProviderEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-22T08:00:00Z"))
    private val ai = FakeAiService()
    private lateinit var container: AppContainer

    @After fun tearDown() { container.close() }

    /** 等界面变成这样：读写设置文件、数据库是真的 IO，测试的虚拟时钟等不到它 */
    private suspend fun <T> await(flow: StateFlow<T>, ready: (T) -> Boolean): T = withContext(Dispatchers.Default) { withTimeout(5_000) { flow.first { ready(it) } } }

    private suspend fun ready(withProvider: Boolean = true) {
        container = createAiContainer(clock, ai, withProvider)
    }

    private fun vm(id: Long?) = ProviderEditorViewModel(id, container.aiConfigRepository, container.testConnection, container.fetchModels, clock)

    /** 填好一张能存的新表单：预设 DeepSeek、一个密钥、一个模型 */
    private fun filled(vm: ProviderEditorViewModel) {
        vm.onPreset(ProviderPreset.DEEPSEEK)
        vm.onKeyChange(" sk-test-abc ")
        vm.startAddingModel()
        vm.onNewModelChange(" deepseek-chat ")
        vm.addModel()
    }

    private suspend fun providers() = container.aiConfigRepository.observeProviders().first()

    /**
     * 用来确认“没有存进去”：存库是真的 IO，要让它在真实的时间里跑完，
     * 再把等在测试调度器上的后续工作放出来（做完 IO 以后要回到测试的调度器上才会收尾）。来回几轮
     */
    private suspend fun TestScope.settle() = repeat(6) {
        advanceUntilIdle()
        withContext(Dispatchers.Default) { delay(150) }
    }

    @Test fun `a new provider starts empty`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(null)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(ProviderForm(), state.form)
        assertFalse(state.loading)
        assertFalse(state.notFound)
        assertFalse(state.showKey)
        assertEquals("", state.newModel)
        assertFalse(state.addingModel)
        assertNull(state.testResult)
        assertFalse(state.confirmDelete)
        assertFalse(state.done)
        vm.toggleKey()
        assertTrue(vm.uiState.value.showKey)
        vm.toggleKey()
        assertFalse(vm.uiState.value.showKey)
    }

    @Test fun `an existing provider is loaded without its key`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(1)
        val state = await(vm.uiState) { !it.loading }
        assertEquals(
            ProviderForm(name = "测试服务商", baseUrl = "https://ai.example/v1", models = listOf("m1", "m2"), defaultModel = "m1", isNew = false, storedKeyUsable = true),
            state.form,
        )
        assertFalse(state.notFound)
        // Review Focus 5：密钥解不开了——密钥框还是空的，但要求重新填
        val store = testDataStore()
        try {
            val otherKey = KeyProvider { SecretKeySpec(ByteArray(32) { 7 }, "AES") }
            val restored = AiConfigRepositoryImpl(container.database.aiDao(), ApiKeyCipher(otherKey), store.store, Dispatchers.Unconfined, clock)
            val broken = ProviderEditorViewModel(1, restored, container.testConnection, container.fetchModels, clock)
            val shown = await(broken.uiState) { !it.loading }
            assertEquals(state.form.copy(storedKeyUsable = false), shown.form)
            assertEquals(listOf(ProviderField.API_KEY to "请填写 API Key"), shown.form.problems())
        } finally {
            store.close()
        }
    }

    @Test fun `choosing a preset fills the name and address`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(null)
        vm.onPreset(ProviderPreset.MINIMAX)
        assertEquals(ProviderForm(name = "MiniMax", baseUrl = "https://api.minimaxi.com/v1"), vm.uiState.value.form)
    }

    @Test fun `saving a new provider stores the key and it can be used`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val vm = vm(null)
        filled(vm)
        assertEquals(ProviderForm(name = "DeepSeek", baseUrl = "https://api.deepseek.com", apiKey = " sk-test-abc ", models = listOf("deepseek-chat"), defaultModel = "deepseek-chat"), vm.uiState.value.form)
        // 添加模型的框还开着，里面清空了
        assertTrue(vm.uiState.value.addingModel)
        assertEquals("", vm.uiState.value.newModel)
        vm.save()
        await(vm.uiState) { it.done }
        val saved = providers().single()
        assertEquals("DeepSeek", saved.name)
        assertEquals("https://api.deepseek.com", saved.baseUrl)
        assertEquals(listOf("deepseek-chat"), saved.models)
        assertEquals("deepseek-chat", saved.defaultModel)
        assertTrue(saved.hasKey)
        assertFalse(saved.needsKey)
        // 第一家就是当前用的：首尾的空白去掉了
        assertEquals(ProviderConfig("https://api.deepseek.com", "sk-test-abc", "deepseek-chat"), container.aiConfigRepository.requestConfig())
    }

    @Test fun `saving an existing provider without a new key keeps the old one`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(1)
        await(vm.uiState) { !it.loading }
        vm.onNameChange("改了名")
        vm.onKeyChange("   ")
        vm.removeModel("m2")
        vm.save()
        await(vm.uiState) { it.done }
        val saved = providers().single()
        assertEquals("改了名", saved.name)
        assertEquals(listOf("m1"), saved.models)
        assertEquals("sk-test-123", container.aiConfigRepository.requestConfig()!!.apiKey)
        // 填了新的就换成新的
        val again = vm(1)
        await(again.uiState) { !it.loading }
        again.onKeyChange("sk-test-999")
        again.save()
        await(again.uiState) { it.done }
        assertEquals(ProviderConfig("https://ai.example/v1", "sk-test-999", "m1"), container.aiConfigRepository.requestConfig())
    }

    @Test fun `an invalid form is not saved`() = runTest(main.dispatcher) {
        ready()
        val empty = vm(null)
        empty.save()
        advanceUntilIdle()
        assertFalse(empty.uiState.value.done)
        assertEquals(1, providers().size)
        // 已有的：名称清空了也存不进去
        val existing = vm(1)
        await(existing.uiState) { !it.loading }
        existing.onNameChange("  ")
        existing.save()
        advanceUntilIdle()
        assertFalse(existing.uiState.value.done)
        assertEquals("测试服务商", providers().single().name)
        // 只有地址不是 https：仓库不管这一条，得靠表单拦住
        val insecure = vm(null)
        insecure.onNameChange("甲")
        insecure.onBaseUrlChange("http://a.example/v1")
        insecure.onKeyChange("sk-test-1")
        insecure.onNewModelChange("m1")
        insecure.addModel()
        insecure.save()
        advanceUntilIdle()
        settle()
        assertFalse(insecure.uiState.value.done)
        assertEquals(1, providers().size)
    }

    @Test fun `testing a connection reports the time or the reason`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(null)
        vm.test()
        advanceUntilIdle()
        assertEquals("表单没填全不测", 0, ai.calls.size)
        filled(vm)
        ai.pingTime = Duration.ofMillis(1234)
        vm.test()
        advanceUntilIdle()
        val ok = vm.uiState.value
        assertFalse(ok.testing)
        assertEquals("连接成功，用时 1.2 秒", ok.testResult)
        assertFalse(ok.testFailed)
        assertEquals(ProviderConfig("https://api.deepseek.com", "sk-test-abc", "deepseek-chat"), ai.calls.last().second)
        // 出错：说的是哪一种错
        ai.pingError = AiException(AiErrorKind.AUTH)
        vm.test()
        advanceUntilIdle()
        assertEquals("API Key 无效", vm.uiState.value.testResult)
        assertTrue(vm.uiState.value.testFailed)
        ai.pingError = null
        // 已有的一家没填新密钥：用库里存的，模型是默认的
        val existing = vm(1)
        await(existing.uiState) { !it.loading }
        ai.pingTime = Duration.ofMillis(61_060)
        existing.test()
        advanceUntilIdle()
        assertEquals(ProviderConfig("https://ai.example/v1", "sk-test-123", "m1"), ai.calls.last().second)
        assertEquals("连接成功，用时 61.1 秒", existing.uiState.value.testResult)
    }

    @Test fun `nothing else happens while a connection test is running`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val vm = vm(null)
        filled(vm)
        ai.pingOverride = { awaitCancellation() }
        vm.test()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.testing)
        assertNull(vm.uiState.value.testResult)
        vm.test()
        vm.save()
        advanceUntilIdle()
        settle()
        assertEquals("测试的时候不再发第二条", 1, ai.calls.size)
        assertFalse("测试的时候不能存", vm.uiState.value.done)
        assertEquals(0, providers().size)
    }

    @Test fun `deleting asks first and then goes back`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(1)
        await(vm.uiState) { !it.loading }
        vm.delete()
        advanceUntilIdle()
        assertFalse("没先问过，什么也不发生", vm.uiState.value.done)
        assertEquals(1, providers().size)
        vm.requestDelete()
        assertTrue(vm.uiState.value.confirmDelete)
        vm.cancelDelete()
        assertFalse(vm.uiState.value.confirmDelete)
        vm.requestDelete()
        vm.delete()
        assertFalse("问话先收起来", vm.uiState.value.confirmDelete)
        await(vm.uiState) { it.done }
        assertEquals(emptyList<AiProvider>(), providers())
        // 新建的没有可删的
        val fresh = vm(null)
        fresh.requestDelete()
        assertFalse(fresh.uiState.value.confirmDelete)
        fresh.delete()
        advanceUntilIdle()
        assertFalse(fresh.uiState.value.done)
    }

    @Test fun `a provider that is not there any more closes the page`() = runTest(main.dispatcher) {
        ready()
        val vm = vm(99)
        val state = await(vm.uiState) { !it.loading }
        assertTrue(state.notFound)
        assertEquals(ProviderForm(), state.form)
    }

    @Test fun `tapping save twice quickly stores only one provider`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val vm = vm(null)
        filled(vm)
        vm.save()
        vm.save()
        await(vm.uiState) { it.done }
        settle()
        assertEquals(1, providers().size)
        // 已经存好回上一页了：再点也不会再存一家
        vm.save()
        settle()
        assertEquals(1, providers().size)
    }

    @Test fun `models are fetched from the provider and added to the form`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val vm = vm(null)
        filled(vm)
        ai.models = listOf("deepseek-flash", "deepseek-v4-pro")
        vm.fetchModels()
        assertTrue("点了马上在获取中", vm.uiState.value.fetchingModels)
        vm.fetchModels()                                    // 连点只发一次
        val found = await(vm.uiState) { it.fetchedModels != null }
        assertEquals(listOf("deepseek-flash", "deepseek-v4-pro"), found.fetchedModels)
        assertFalse(found.fetchingModels)
        assertNull(found.modelsProblem)
        assertEquals(1, ai.modelCalls.size)
        val asked = ai.modelCalls.single()
        assertEquals("https://api.deepseek.com", asked.baseUrl)
        assertEquals("sk-test-abc", asked.apiKey)
        // 弹层里点一个就加进表单；已有的不重复加；默认模型不变
        vm.addFetchedModel("deepseek-v4-pro")
        vm.addFetchedModel("deepseek-chat")
        assertEquals(listOf("deepseek-chat", "deepseek-v4-pro"), vm.uiState.value.form.models)
        assertEquals("deepseek-chat", vm.uiState.value.form.defaultModel)
        vm.closeFetchedModels()
        assertNull(vm.uiState.value.fetchedModels)
    }

    @Test fun `fetching models without a good address or key explains what is missing`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val vm = vm(null)
        vm.fetchModels()
        assertEquals("Base URL 必须以 https:// 开头", vm.uiState.value.modelsProblem)
        assertTrue(ai.modelCalls.isEmpty())
        // 地址有了、密钥没填
        vm.onPreset(ProviderPreset.DEEPSEEK)
        assertNull("改了表单，红字收起来", vm.uiState.value.modelsProblem)
        vm.fetchModels()
        assertEquals("请填写 API Key", vm.uiState.value.modelsProblem)
        // 只有 http 的不行
        vm.onBaseUrlChange("http://a.example/v1")
        vm.onKeyChange("sk-test-abc")
        assertNull(vm.uiState.value.modelsProblem)
        vm.fetchModels()
        assertEquals("Base URL 必须以 https:// 开头", vm.uiState.value.modelsProblem)
        assertTrue(ai.modelCalls.isEmpty())
        assertFalse(vm.uiState.value.fetchingModels)
        assertNull(vm.uiState.value.fetchedModels)
    }

    @Test fun `an existing provider fetches models with its stored key`() = runTest(main.dispatcher) {
        ready()
        val stored = providers().single()
        ai.modelsError = AiException(AiErrorKind.NETWORK)
        val vm = vm(stored.id)
        await(vm.uiState) { !it.loading }
        vm.fetchModels()
        val failed = await(vm.uiState) { it.modelsProblem != null }
        assertEquals(AiErrorText.short(AiErrorKind.NETWORK), failed.modelsProblem)
        assertFalse(failed.fetchingModels)
        assertNull(failed.fetchedModels)
        assertEquals("sk-test-123", ai.modelCalls.single().apiKey)
        assertEquals("https://ai.example/v1", ai.modelCalls.single().baseUrl)
        // 服务商一个模型都没有：说一声，不开弹层
        ai.modelsError = null
        ai.models = emptyList()
        vm.fetchModels()
        val empty = await(vm.uiState) { it.modelsProblem == "服务商没有返回模型" }
        assertNull(empty.fetchedModels)
        assertFalse(empty.fetchingModels)
    }

    @Test fun `tapping a model chip makes it the default model`() = runTest(main.dispatcher) {
        ready(withProvider = false)
        val vm = vm(null)
        filled(vm)
        vm.addFetchedModel("deepseek-flash")
        assertEquals("deepseek-chat", vm.uiState.value.form.defaultModel)
        vm.selectDefaultModel("deepseek-flash")
        assertEquals("deepseek-flash", vm.uiState.value.form.defaultModel)
        assertEquals(listOf("deepseek-chat", "deepseek-flash"), vm.uiState.value.form.models)
        // 不在列表里的不算
        vm.selectDefaultModel("deepseek-v4-pro")
        assertEquals("deepseek-flash", vm.uiState.value.form.defaultModel)
        // 测试连接用的是新的默认模型
        vm.test()
        await(vm.uiState) { it.testResult != null }
        assertEquals("deepseek-flash", ai.calls.last().second.model)
    }
}
