package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.di.AppContainer
import java.time.DayOfWeek
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class SuggestPlanTest {
    @get:Rule val main = MainDispatcherRule()
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private val good = """{"title":"背单词","scheduleType":"DAILY","valueType":"COUNT","unit":"个","targetValue":20,"rationale":"从小处开始"}"""

    private suspend fun refusing(container: AppContainer): AiErrorKind {
        try {
            container.suggestPlan.suggest("想养成一个习惯")
        } catch (e: AiException) {
            return e.kind
        }
        throw AssertionError("应该出错")
    }

    @Test fun `a valid suggestion becomes a plan with its reason`() = runTest(main.dispatcher) {
        val ai = FakeAiService()
        val container = createAiContainer(clock, ai)
        try {
            ai.text(good)
            val advice = container.suggestPlan.suggest("我想养成背单词的习惯")
            assertEquals(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 20.0), advice.input)
            assertEquals("从小处开始", advice.rationale)
            val request = ai.calls.single().first
            assertEquals(AiMode.PLAN, request.mode)
            assertEquals("今天是 2026-12-21。\n我想养成背单词的习惯\n只输出一份计划建议的 JSON 对象。", request.userText)
            assertTrue(request.context.isEmpty() && request.history.isEmpty())
            // 模型写得不规整：枚举不分大小写，星期只要 1 到 7 的，空的截止日期和单位当没有，前后空白去掉
            ai.text("""{"title":" 拉伸 ","scheduleType":"weekly_days","weekDays":[1,9,3,0],"timesPerWeek":4,"valueType":"none","unit":"","endDate":"","targetValue":5}""")
            val loose = container.suggestPlan.suggest("想多拉伸").input
            assertEquals(PlanInput("拉伸", ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), valueType = ValueType.NONE), loose)
            ai.text("""{"title":"游泳","scheduleType":"WEEKLY_TIMES","timesPerWeek":3,"valueType":"DURATION","targetValue":30,"endDate":"2027-06-30","totalTarget":600}""")
            assertEquals(
                PlanInput("游泳", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.DURATION, targetValue = 30.0, endDate = d("2027-06-30"), totalTarget = 600.0),
                container.suggestPlan.suggest("想学游泳").input,
            )
            // 没截止日期却给了阶段总量：先带着纠正说明重试一次，第二次补上截止日期就能保留总量
            ai.text("""{"title":"半马","scheduleType":"DAILY","valueType":"DURATION","targetValue":10,"totalTarget":840}""")
            ai.text("""{"title":"半马","scheduleType":"DAILY","valueType":"DURATION","targetValue":10,"endDate":"2027-06-30","totalTarget":840}""")
            val withEnd = container.suggestPlan.suggest("想跑半马").input
            assertEquals(PlanInput("半马", ScheduleType.DAILY, valueType = ValueType.DURATION, targetValue = 10.0, endDate = d("2027-06-30"), totalTarget = 840.0), withEnd)
            val correction = ai.calls[4].first.userText
            assertTrue(correction, correction.contains("totalTarget") && correction.contains("endDate"))
            // 第二次还是没截止日期：忽略阶段总量，其余照用，不因此报错
            ai.text("""{"title":"半马","scheduleType":"DAILY","valueType":"DURATION","targetValue":10,"totalTarget":840}""")
            ai.text("""{"title":"半马","scheduleType":"DAILY","valueType":"DURATION","targetValue":10,"totalTarget":840}""")
            val noEnd = container.suggestPlan.suggest("想跑半马").input
            assertEquals(PlanInput("半马", ScheduleType.DAILY, valueType = ValueType.DURATION, targetValue = 10.0), noEnd)
            assertEquals(7, ai.calls.size)
        } finally {
            container.close()
        }
    }

    @Test fun `an unusable reply is retried once with a correction and then reported`() = runTest(main.dispatcher) {
        val ai = FakeAiService()
        val container = createAiContainer(clock, ai)
        try {
            // 第一次不是 JSON：带着纠正说明再问一次，第二次能用
            ai.text("好的，我来帮你设计一个计划：每天背 20 个单词……")
            ai.text(good)
            assertEquals("背单词", container.suggestPlan.suggest("想跑步").input.title)
            assertEquals(2, ai.calls.size)
            val second = ai.calls[1].first.userText
            assertTrue(second, second.startsWith("想跑步\n") && second.contains("上一次的输出不能用") && second.contains("只输出 JSON"))
            // 两次都不能用
            ai.text("不是 JSON")
            ai.text("还是不是")
            assertEquals(AiErrorKind.PARSE, refusing(container))
            assertEquals(4, ai.calls.size)
        } finally {
            container.close()
        }
    }

    @Test fun `a reply that breaks the editor's rules counts as unusable`() = runTest(main.dispatcher) {
        val ai = FakeAiService()
        val container = createAiContainer(clock, ai)
        try {
            // 按星期排期却一天没选：纠正说明就是编辑页的那句话
            ai.text("""{"title":"健身","scheduleType":"WEEKLY_DAYS","valueType":"NONE"}""")
            ai.text(good)
            assertEquals("背单词", container.suggestPlan.suggest("想健身").input.title)
            assertTrue(ai.calls[1].first.userText.contains("至少选择一天"))
            // 截止日期早于今天
            ai.text("""{"title":"跑步","scheduleType":"DAILY","valueType":"NONE","endDate":"2026-12-01"}""")
            ai.text(good)
            assertEquals("背单词", container.suggestPlan.suggest("想跑步").input.title)
            assertTrue(ai.calls[3].first.userText.contains("截止日期不能早于今天"))
            // 认不出来的枚举、读不出来的日期也是不能用
            ai.text("""{"title":"x","scheduleType":"SOMETIMES","valueType":"NONE"}""")
            ai.text("""{"title":"y","scheduleType":"DAILY","valueType":"STEPS"}""")
            assertEquals(AiErrorKind.PARSE, refusing(container))
            assertEquals(6, ai.calls.size)
            ai.text("""{"title":"z","scheduleType":"DAILY","valueType":"NONE","endDate":"2027-13-45"}""")
            ai.text(good)
            assertEquals("背单词", container.suggestPlan.suggest("想走路").input.title)
            assertTrue(ai.calls[7].first.userText.contains("认不出来"))
        } finally {
            container.close()
        }
    }

    @Test fun `nothing is asked when ai is not configured`() = runTest(main.dispatcher) {
        val ai = FakeAiService()
        val bare = createAiContainer(clock, ai, withProvider = false)
        try {
            assertEquals(AiErrorKind.NOT_CONFIGURED, refusing(bare))
            assertTrue(ai.calls.isEmpty())
        } finally {
            bare.close()
        }
    }
}
