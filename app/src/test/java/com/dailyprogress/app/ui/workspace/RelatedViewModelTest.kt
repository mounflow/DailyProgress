package com.dailyprogress.app.ui.workspace

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.ai.RelatedKeywords
import com.dailyprogress.app.domain.usecase.workspace.FindRelated
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class RelatedViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun save(title: String?, content: String, category: String? = null, tags: List<String> = emptyList()): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, category = category, tags = tags, createdAt = now, updatedAt = now))
    }

    private val ai = FakeAiService()

    /** 换成配好服务商的容器（AI 是假的），原来的关掉 */
    private suspend fun useAi(withProvider: Boolean = true) {
        container.close()
        container = createAiContainer(clock, ai, withProvider)
    }

    private fun vm(id: Long, keywords: RelatedKeywords? = null) = RelatedViewModel(id, FindRelated(container.workspaceRepository, main.dispatcher), keywords)

    /** 等界面变成这样：设置文件、数据库是真的 IO，放一轮、等一小会儿真实时间，来回几轮 */
    private suspend fun <T> TestScope.until(flow: StateFlow<T>, ready: (T) -> Boolean): T {
        repeat(50) {
            advanceUntilIdle()
            flow.value.let { if (ready(it)) return it }
            withContext(Dispatchers.Default) { delay(100) }
        }
        throw AssertionError("等不到要的样子，现在是：${flow.value}")
    }

    /** 确认“后来什么也没发生” */
    private suspend fun TestScope.settle() = repeat(4) {
        advanceUntilIdle()
        withContext(Dispatchers.Default) { delay(150) }
    }

    @Test fun `candidates come from the local match without the entry itself`() = runTest(main.dispatcher) {
        val current = save("C语言笔记", "malloc 和 free 的用法", category = "技术", tags = listOf("C语言"))
        val friend = save("内存泄漏", "free 之后别再用", category = "技术", tags = listOf("C语言"))
        save("周末爬山", "天气很好")
        val gone = save("回收站里的", "malloc free", tags = listOf("C语言"))
        container.workspaceRepository.moveToTrash(gone)
        val vm = vm(current)
        assertTrue(vm.uiState.value.loading)
        assertNull(vm.uiState.value.result)
        advanceUntilIdle()
        val result = vm.uiState.value.result!!
        assertFalse(vm.uiState.value.loading)
        assertEquals(current, result.current.id)
        assertEquals(listOf(friend), result.candidates.map { it.entry.id })
        assertEquals(listOf("C语言"), result.candidates.single().hits.tags)
        assertEquals("技术", result.candidates.single().hits.category)
        // 一条都没先替用户勾上
        assertTrue(vm.uiState.value.checked.isEmpty())
    }

    @Test fun `candidates are at most eight and the best come first`() = runTest(main.dispatcher) {
        // 当前这条有“C语言”“内存”两个标签：同时有这两个标签的那条分最高
        val current = save("C语言笔记", "malloc free", tags = listOf("C语言", "内存"))
        val best = save("最相关", "malloc free", tags = listOf("C语言", "内存"))
        val rest = (1..10).map { save("相关 $it", "malloc free", tags = listOf("C语言")) }
        val vm = vm(current)
        advanceUntilIdle()
        val ids = vm.uiState.value.result!!.candidates.map { it.entry.id }
        assertEquals(8, ids.size)
        assertEquals(best, ids.first())
        assertTrue(ids.drop(1).all { it in rest })           // 其余的按分数、新旧排，凑满 8 条
    }

    @Test fun `at most four can be checked`() = runTest(main.dispatcher) {
        val current = save("C语言笔记", "malloc", tags = listOf("C语言"))
        val ids = (1..6).map { save("相关 $it", "free", tags = listOf("C语言")) }
        val vm = vm(current)
        advanceUntilIdle()
        // 没勾满的时候，不在候选里的也勾不上
        vm.toggle(999L)
        vm.toggle(current)
        assertEquals(emptySet<Long>(), vm.uiState.value.checked)
        ids.take(4).forEach(vm::toggle)
        assertEquals(ids.take(4).toSet(), vm.uiState.value.checked)
        assertTrue(vm.uiState.value.full)
        vm.toggle(ids[4])                                   // 勾满了，第五个勾不上
        assertEquals(ids.take(4).toSet(), vm.uiState.value.checked)
        vm.toggle(ids[0])                                   // 取消一个
        assertEquals(ids.take(4).drop(1).toSet(), vm.uiState.value.checked)
        vm.toggle(ids[4])
        assertEquals((ids.take(4).drop(1) + ids[4]).toSet(), vm.uiState.value.checked)
        vm.toggle(999L)                                     // 不在候选里的勾不上
        vm.toggle(current)
        assertFalse(999L in vm.uiState.value.checked)
        assertFalse(current in vm.uiState.value.checked)
    }

    @Test fun `an entry that is gone finds nothing`() = runTest(main.dispatcher) {
        val id = save("C语言笔记", "malloc", tags = listOf("C语言"))
        container.workspaceRepository.moveToTrash(id)
        for (gone in listOf(id, 99L)) {
            val vm = vm(gone)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.loading)
            assertNull(vm.uiState.value.result)
        }
    }

    @Test fun `ai keywords widen the search`() = runTest(main.dispatcher) {
        useAi()
        container.aiConfigRepository.agreeKeywordExtraction()
        val current = save("部署笔记", "今天试了试 python 的 web 服务")
        val friend = save("启动很慢", "服务起来要等一分多钟")
        save("周末爬山", "天气很好")
        ai.text("""{"keywords": ["服务"]}""")
        val vm = vm(current, container.relatedKeywords)
        val found = until(vm.uiState) { !it.loading && it.aiKeywords.isNotEmpty() }
        assertEquals(listOf("服务"), found.aiKeywords)
        assertEquals(listOf(friend), found.result!!.candidates.map { it.entry.id })
        assertEquals(listOf("服务"), found.result!!.candidates.single().hits.keywords)
        assertFalse(found.aiFailed)
        assertFalse(found.aiLoading)
        assertTrue(found.aiConfigured)
        assertFalse(found.askConsent)
        val request = ai.calls.single().first
        assertEquals(AiMode.KEYWORDS, request.mode)
        assertEquals("今天试了试 python 的 web 服务", request.userText)
    }

    @Test fun `the first time asks before anything is sent`() = runTest(main.dispatcher) {
        useAi()
        val long = (1..3000).joinToString("") { (it % 10).toString() }
        val current = save("部署笔记", long)
        val friend = save("启动很慢", "服务起来要等一分多钟")
        val vm = vm(current, container.relatedKeywords)
        val asking = until(vm.uiState) { it.askConsent }
        // 本机结果已经出来了；没同意之前一个字都没发
        assertFalse(asking.loading)
        assertTrue(asking.aiConfigured)
        assertTrue(asking.aiKeywords.isEmpty())
        assertFalse(asking.aiLoading)
        assertTrue(asking.result!!.candidates.isEmpty())
        settle()
        assertTrue(ai.calls.isEmpty())
        // 点了“继续”才发：发的是前 2000 个字
        ai.text("""{"keywords": ["服务"]}""")
        vm.onConsent()
        val done = until(vm.uiState) { it.aiKeywords.isNotEmpty() }
        assertFalse(done.askConsent)
        assertEquals(listOf(friend), done.result!!.candidates.map { it.entry.id })
        val request = ai.calls.single().first
        assertEquals(AiMode.KEYWORDS, request.mode)
        assertEquals(long.take(2000), request.userText)
        // 已经同意过了：再调一次“继续”不会又发一遍
        vm.onConsent()
        settle()
        assertEquals(1, ai.calls.size)
        // 以后不再问：再进这个页面直接提取
        ai.text("""{"keywords": ["服务"]}""")
        val again = vm(current, container.relatedKeywords)
        val extracted = until(again.uiState) { it.aiKeywords.isNotEmpty() }
        assertFalse(extracted.askConsent)
        assertEquals(2, ai.calls.size)
    }

    @Test fun `declining sends nothing and asks again next time`() = runTest(main.dispatcher) {
        useAi()
        val current = save("部署笔记", "今天试了试 python 的 web 服务")
        val vm = vm(current, container.relatedKeywords)
        until(vm.uiState) { it.askConsent }
        vm.onDeclineConsent()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.askConsent)
        assertFalse(vm.uiState.value.aiLoading)
        settle()
        assertTrue(ai.calls.isEmpty())
        val again = vm(current, container.relatedKeywords)
        assertTrue(until(again.uiState) { it.askConsent }.askConsent)
        assertTrue(ai.calls.isEmpty())
    }

    @Test fun `a failed extraction keeps the local results`() = runTest(main.dispatcher) {
        useAi()
        container.aiConfigRepository.agreeKeywordExtraction()
        val current = save("C语言笔记", "malloc 和 free 的用法", category = "技术", tags = listOf("C语言"))
        val friend = save("内存泄漏", "free 之后别再用", category = "技术", tags = listOf("C语言"))
        ai.fail(AiException(AiErrorKind.NETWORK))
        val vm = vm(current, container.relatedKeywords)
        val failed = until(vm.uiState) { it.aiFailed }
        assertFalse(failed.aiLoading)
        assertTrue(failed.aiKeywords.isEmpty())
        assertEquals(listOf(friend), failed.result!!.candidates.map { it.entry.id })
        assertTrue(failed.aiConfigured)
        assertFalse(failed.askConsent)
        assertEquals(1, ai.calls.size)
    }

    @Test fun `the switch off means local only`() = runTest(main.dispatcher) {
        useAi()
        container.aiConfigRepository.agreeKeywordExtraction()
        container.aiConfigRepository.setKeywordExtraction(false)
        val current = save("C语言笔记", "malloc 和 free 的用法", category = "技术", tags = listOf("C语言"))
        val friend = save("内存泄漏", "free 之后别再用", category = "技术", tags = listOf("C语言"))
        val vm = vm(current, container.relatedKeywords)
        val state = until(vm.uiState) { !it.loading }
        settle()
        assertTrue(state.aiConfigured)                      // 配置了 AI，所以底部还是“一起讨论”
        assertFalse(state.askConsent)
        assertTrue(state.aiKeywords.isEmpty())
        assertFalse(state.aiLoading)
        assertEquals(listOf(friend), state.result!!.candidates.map { it.entry.id })
        assertTrue(ai.calls.isEmpty())
    }

    @Test fun `without ai it is local only and says configure`() = runTest(main.dispatcher) {
        useAi(withProvider = false)
        val current = save("C语言笔记", "malloc 和 free 的用法", category = "技术", tags = listOf("C语言"))
        val friend = save("内存泄漏", "free 之后别再用", category = "技术", tags = listOf("C语言"))
        val vm = vm(current, container.relatedKeywords)
        val state = until(vm.uiState) { !it.loading }
        settle()
        assertFalse(state.aiConfigured)
        assertFalse(state.askConsent)
        assertTrue(state.aiKeywords.isEmpty())
        assertEquals(listOf(friend), state.result!!.candidates.map { it.entry.id })
        assertTrue(ai.calls.isEmpty())
        // 没接 AI 的那套东西也是只做本机
        val plain = vm(current)
        advanceUntilIdle()
        assertFalse(plain.uiState.value.aiConfigured)
        assertEquals(listOf(friend), plain.uiState.value.result!!.candidates.map { it.entry.id })
    }

    @Test fun `a candidate that was deleted does not come back`() = runTest(main.dispatcher) {
        val current = save("C语言笔记", "malloc 和 free 的用法", category = "技术", tags = listOf("C语言"))
        val friend = save("内存泄漏", "free 之后别再用", category = "技术", tags = listOf("C语言"))
        val other = save("指针和链表", "malloc", tags = listOf("C语言"))
        val vm = vm(current)
        advanceUntilIdle()
        assertEquals(listOf(friend, other), vm.uiState.value.result!!.candidates.map { it.entry.id })
        assertEquals(setOf(friend, other), vm.uiState.value.result!!.candidates.map { it.entry.id }.toSet())
        container.workspaceRepository.moveToTrash(friend)
        advanceUntilIdle()
        assertEquals(listOf(other), vm.uiState.value.result!!.candidates.map { it.entry.id })
        // 当前这条进了回收站：没有结果了
        container.workspaceRepository.moveToTrash(current)
        advanceUntilIdle()
        assertNull(vm.uiState.value.result)
        assertFalse(vm.uiState.value.loading)
    }

    @Test fun `configuring ai while the page is open makes it usable`() = runTest(main.dispatcher) {
        useAi(withProvider = false)
        container.aiConfigRepository.agreeKeywordExtraction()
        val current = save("部署笔记", "今天试了试 python 的 web 服务")
        val friend = save("启动很慢", "服务起来要等一分多钟")
        ai.text("""{"keywords": ["服务"]}""")
        val vm = vm(current, container.relatedKeywords)
        val before = until(vm.uiState) { !it.loading }
        settle()
        assertFalse(before.aiConfigured)
        assertTrue(ai.calls.isEmpty())
        // 用户去设置页配好了 AI 再回来（找相关记录这个页面一直在返回栈里，不会重新建）
        container.aiConfigRepository.saveProvider(
            AiProvider(name = "新的一家", baseUrl = "https://new.example/v1", models = listOf("m1"), defaultModel = "m1", hasKey = true, createdAt = clock.instant()),
            "sk-test-123",
        )
        val after = until(vm.uiState) { it.aiConfigured && it.aiKeywords.isNotEmpty() }
        assertEquals(listOf("服务"), after.aiKeywords)
        assertEquals(listOf(friend), after.result!!.candidates.map { it.entry.id })
        assertEquals(1, ai.calls.size)
    }
}
