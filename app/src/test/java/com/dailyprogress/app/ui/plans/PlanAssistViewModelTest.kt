package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class PlanAssistViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private val ai = FakeAiService()
    private lateinit var container: AppContainer
    private val good = """{"title":"背单词","scheduleType":"DAILY","valueType":"COUNT","unit":"个","targetValue":20,"rationale":"从小处开始"}"""

    @After fun tearDown() { if (::container.isInitialized) container.close() }

    private suspend fun start(withProvider: Boolean = true) {
        container = createAiContainer(clock, ai, withProvider)
    }

    private fun vm() = PlanAssistViewModel(container.aiConfigRepository, container.suggestPlan, container.planSuggestionSlot, clock)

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
        runCurrent()
        withContext(Dispatchers.Default) { delay(100) }
    }

    @Test fun `a description becomes a plan card`() = runTest(main.dispatcher) {
        start()
        val vm = vm()
        val ready = until(vm.uiState) { it.aiConfigured }
        assertNull(ready.advice)
        assertFalse(ready.generating)
        vm.onDescriptionChange("  想养成背单词的习惯  ")
        assertEquals("  想养成背单词的习惯  ", vm.uiState.value.description)
        ai.text(good)
        vm.generate()
        assertTrue("点了马上在生成中", vm.uiState.value.generating)
        val done = until(vm.uiState) { !it.generating && it.advice != null }
        assertFalse(done.used)
        assertNull(done.problem)
        assertFalse(done.settingsNeeded)
        val advice = done.advice!!
        assertEquals(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 20.0), advice.input)
        assertEquals("从小处开始", advice.rationale)
        // 发的是去掉前后空白的描述
        val request = ai.calls.single().first
        assertEquals(AiMode.PLAN, request.mode)
        assertEquals("今天是 2026-12-21。\n想养成背单词的习惯\n只输出一份计划建议的 JSON 对象。", request.userText)
    }

    @Test fun `an unusable reply explains what to do`() = runTest(main.dispatcher) {
        start()
        val vm = vm()
        until(vm.uiState) { it.aiConfigured }
        vm.onDescriptionChange("想跑步")
        ai.text("不是 JSON")
        ai.text("还是不是")
        vm.generate()
        val failed = until(vm.uiState) { !it.generating && it.problem != null }
        assertEquals("没能生成可用的计划，请换个说法重试", failed.problem)
        assertFalse("不是设置的问题，不给“去设置”", failed.settingsNeeded)
        assertNull(failed.advice)
        assertEquals(2, ai.calls.size)
        // 改了描述，红字收起来
        vm.onDescriptionChange("想每天跑步")
        assertNull(vm.uiState.value.problem)
        assertFalse(vm.uiState.value.settingsNeeded)
    }

    @Test fun `a key problem offers the way to settings`() = runTest(main.dispatcher) {
        start()
        val vm = vm()
        until(vm.uiState) { it.aiConfigured }
        vm.onDescriptionChange("想跑步")
        ai.fail(AiException(AiErrorKind.AUTH))
        vm.generate()
        val failed = until(vm.uiState) { !it.generating && it.problem != null }
        assertEquals("API Key 无效", failed.problem)
        assertTrue(failed.settingsNeeded)
        assertNull(failed.advice)
    }

    @Test fun `using the plan hands it over and goes back`() = runTest(main.dispatcher) {
        start()
        val vm = vm()
        until(vm.uiState) { it.aiConfigured }
        vm.onDescriptionChange("想背单词")
        ai.text(good)
        vm.generate()
        until(vm.uiState) { it.advice != null }
        vm.use()
        assertTrue(vm.uiState.value.used)
        val handed = container.planSuggestionSlot.take()!!
        assertEquals(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 20.0), handed)
        assertNull("取一次就没了", container.planSuggestionSlot.take())
        // 没有建议时点“使用”什么也不做
        val plain = vm()
        plain.use()
        assertFalse(plain.uiState.value.used)
        assertNull(container.planSuggestionSlot.take())
    }

    @Test fun `blank input and busy states do not send`() = runTest(main.dispatcher) {
        start()
        val vm = vm()
        until(vm.uiState) { it.aiConfigured }
        // 空白、只有空格：不发
        vm.generate()
        vm.onDescriptionChange("   ")
        vm.generate()
        settle()
        assertTrue(ai.calls.isEmpty())
        assertFalse(vm.uiState.value.generating)
        // 第一次成了
        vm.onDescriptionChange("想背单词")
        ai.text(good)
        vm.generate()
        val first = until(vm.uiState) { !it.generating && it.advice != null }
        assertNotNull(first.advice)
        // 重新生成：先清掉旧建议；正在生成时再点不发、也不能用
        ai.hang("")
        vm.generate()
        assertTrue(vm.uiState.value.generating)
        assertNull("重新生成先清掉旧建议", vm.uiState.value.advice)
        vm.generate()
        vm.use()
        settle()
        assertEquals(2, ai.calls.size)
        assertFalse(vm.uiState.value.used)
        assertTrue(vm.uiState.value.generating)
        assertNull(container.planSuggestionSlot.take())
    }

    @Test fun `without ai nothing is sent`() = runTest(main.dispatcher) {
        start(withProvider = false)
        val vm = vm()
        settle()
        assertFalse(vm.uiState.value.aiConfigured)
        vm.onDescriptionChange("想背单词")
        vm.generate()
        settle()
        assertTrue(ai.calls.isEmpty())
        assertFalse(vm.uiState.value.generating)
        assertNull(vm.uiState.value.problem)
        assertNull(vm.uiState.value.advice)
    }

    @Test fun `using the plan twice hands it over only once`() = runTest(main.dispatcher) {
        start()
        val vm = vm()
        until(vm.uiState) { it.aiConfigured }
        vm.onDescriptionChange("想背单词")
        ai.text(good)
        vm.generate()
        until(vm.uiState) { it.advice != null }
        vm.use()
        assertNotNull(container.planSuggestionSlot.take())
        // 已经交出去了（新建计划页拿走了）：这一页再点一次“使用”不会又放一份进去，不然下次新建计划会被悄悄填上
        vm.use()
        assertTrue(vm.uiState.value.used)
        assertNull(container.planSuggestionSlot.take())
    }
}
