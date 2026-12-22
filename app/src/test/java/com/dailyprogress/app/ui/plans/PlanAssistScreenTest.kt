package com.dailyprogress.app.ui.plans

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.usecase.ai.PlanAdvice
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanAssistScreenTest {
    @get:Rule val compose = createComposeRule()

    private val advice = PlanAdvice(
        PlanInput(
            "背单词", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.COUNT, unit = "个",
            targetValue = 50.0, endDate = d("2027-12-19"), totalTarget = 10000.0,
        ),
        "单词少而频繁才记得住",
    )

    private fun state(
        description: String = "", generating: Boolean = false, advice: PlanAdvice? = null, problem: String? = null,
        settingsNeeded: Boolean = false, aiConfigured: Boolean = true, used: Boolean = false,
    ) = PlanAssistUiState(description, generating, advice, problem, settingsNeeded, aiConfigured, used)

    private class Recorder {
        var back = 0
        var configureAi = 0
        var openSettings = 0
        var generate = 0
        var use = 0
        val descriptions = mutableListOf<String>()
        fun actions() = PlanAssistActions(
            onBack = { back++ }, onConfigureAi = { configureAi++ }, onOpenSettings = { openSettings++ },
            onDescriptionChange = { descriptions += it }, onGenerate = { generate++ }, onUse = { use++ },
        )
    }

    private fun show(s: PlanAssistUiState, r: Recorder = Recorder()) {
        compose.setContent { DailyProgressTheme { PlanAssistContent(s, r.actions()) } }
    }

    @Test fun `the goal box and a disabled send come first`() {
        val r = Recorder()
        show(state(), r)
        compose.onNodeWithTag("page-plan-assist").assertExists()
        compose.onNodeWithText("AI 帮我制定").assertIsDisplayed()
        compose.onNodeWithText("描述你的目标").assertIsDisplayed()
        compose.onNodeWithText("一年内做完 10000 个俯卧撑。平时晚上有空，周末不太想动。").assertIsDisplayed()
        compose.onNodeWithTag("assist-input").assertIsDisplayed()
        compose.onNodeWithText("描述你想养成的一个习惯").assertIsDisplayed()
        // 没写东西：发送键不能点
        compose.onNodeWithTag("assist-send").assertIsNotEnabled().performClick()
        compose.onNodeWithTag("assist-configure-ai").assertDoesNotExist()
        compose.onNodeWithTag("assist-advice").assertDoesNotExist()
        compose.onNodeWithTag("assist-use").assertDoesNotExist()
        compose.onNodeWithTag("assist-problem").assertDoesNotExist()
        compose.onNodeWithText("还要在计划编辑页确认、保存，计划才会生效。").assertIsDisplayed()
        // 写字回传
        compose.onNodeWithTag("assist-input").performTextReplacement("想背单词")
        compose.runOnIdle { assertEquals(listOf("想背单词"), r.descriptions) }
        assertEquals("不能点的时候点了也不发", 0, r.generate)
    }

    @Test fun `a suggestion is drawn as a card with its reason`() {
        val r = Recorder()
        show(state(description = "想背单词", advice = advice), r)
        compose.onNodeWithTag("assist-advice").assertIsDisplayed()
        compose.onNodeWithText("计划建议").assertIsDisplayed()
        compose.onNodeWithTag("assist-title").assertTextEquals("背单词")
        compose.onNodeWithText("排期").assertIsDisplayed()
        compose.onNodeWithText("每周 3 次 · 50 个").assertIsDisplayed()
        compose.onNodeWithText("数量 · 每次 50 个").assertIsDisplayed()
        compose.onNodeWithText("2027年12月19日").assertIsDisplayed()
        compose.onNodeWithText("10000 个").assertIsDisplayed()
        compose.onNodeWithTag("assist-rationale").assertTextEquals("理由：单词少而频繁才记得住")
        // 卡片在目标卡片下面，两个按钮在卡片下面
        val goal = compose.onNodeWithTag("assist-input").getBoundsInRoot()
        val card = compose.onNodeWithTag("assist-advice").getBoundsInRoot()
        val regenerate = compose.onNodeWithTag("assist-regenerate").assertIsDisplayed().assertTextEquals("重新生成")
        val use = compose.onNodeWithTag("assist-use").assertIsDisplayed().assertTextEquals("使用这个计划")
        assertTrue("建议在目标下面、按钮在建议下面", goal.bottom < card.top && card.bottom < use.getBoundsInRoot().top)
        regenerate.performClick()
        use.performClick()
        compose.onNodeWithTag("assist-send").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals("重新生成和发送键都是再生成一次", 2, r.generate)
            assertEquals(1, r.use)
        }
    }

    @Test fun `missing dates and totals show dashes`() {
        val simple = PlanAdvice(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), "从最简单的开始")
        show(state(advice = simple))
        compose.onNodeWithTag("assist-title").assertTextEquals("早起")
        compose.onNodeWithText("每天").assertIsDisplayed()
        compose.onNodeWithText("仅打卡").assertIsDisplayed()
        // 没有截止日期、没有阶段总量：两行都是“—”
        compose.onNodeWithText("截止日期").assertIsDisplayed()
        compose.onAllNodesWithText("—").assertCountEquals(2)
        compose.onNodeWithTag("assist-rationale").assertTextEquals("理由：从最简单的开始")
        // 有建议、输入框还空着：占位改成“改一改，再生成一次”，发送键还是不能点
        compose.onNodeWithText("改一改，再生成一次").assertIsDisplayed()
        compose.onNodeWithTag("assist-send").assertIsNotEnabled()
    }

    @Test fun `while generating the send is off and it says so`() {
        val r = Recorder()
        show(state(description = "想背单词", generating = true), r)
        compose.onNodeWithTag("assist-send").assertIsNotEnabled().performClick()
        compose.onNodeWithTag("assist-generating").assertIsDisplayed().assertTextEquals("正在生成…")
        compose.onNodeWithTag("assist-advice").assertDoesNotExist()
        assertEquals(0, r.generate)
    }

    @Test fun `without ai the input is off and there is a configure button`() {
        val r = Recorder()
        show(state(description = "想背单词", aiConfigured = false), r)
        compose.onNodeWithTag("assist-input").assertIsNotEnabled()
        compose.onNodeWithTag("assist-send").assertIsNotEnabled().performClick()
        compose.onNodeWithTag("assist-configure-ai").assertIsDisplayed().assertTextEquals("配置 AI").performClick()
        compose.runOnIdle {
            assertEquals(1, r.configureAi)
            assertEquals(0, r.generate)
            assertTrue("不能输入", r.descriptions.isEmpty())
        }
    }

    @Test fun `a problem is shown in red`() {
        val r = Recorder()
        show(state(description = "想跑步", problem = "API Key 无效", settingsNeeded = true), r)
        val problem = compose.onNodeWithTag("assist-problem").assertIsDisplayed().assertTextEquals("API Key 无效")
        assertColour(LightColors.error, textColorOf(problem), "出错说明的字")
        compose.onNodeWithTag("assist-settings").assertIsDisplayed().assertTextEquals("去设置").performClick()
        compose.runOnIdle { assertEquals(1, r.openSettings) }
    }

    @Test fun `a problem that is not about settings has no settings link`() {
        show(state(description = "想跑步", problem = "网络连接失败", settingsNeeded = false))
        compose.onNodeWithTag("assist-problem").assertIsDisplayed().assertTextEquals("网络连接失败")
        compose.onNodeWithTag("assist-settings").assertDoesNotExist()
    }
}
