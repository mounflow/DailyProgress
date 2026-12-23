package com.dailyprogress.app.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.assertTextWhole
import com.dailyprogress.app.ui.fitsOnOneLine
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
class AiSettingsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private class Recorder {
        var back = 0
        var sheet = 0
        var dismiss = 0
        var keywords = 0
        val opened = mutableListOf<Long?>()
        val picked = mutableListOf<Pair<Long, String>>()
        fun actions() = AiSettingsActions(
            onBack = { back++ }, onOpenProvider = { opened += it }, onToggleKeywords = { keywords++ },
            onOpenModelSheet = { sheet++ }, onDismissModelSheet = { dismiss++ }, onPickModel = { provider, model -> picked += provider to model },
        )
    }

    private val deepseek = ProviderRow(1, "DeepSeek", listOf("deepseek-chat", "deepseek-reasoner"), "deepseek-chat", inUse = true, needsKey = false)
    private val minimax = ProviderRow(2, "MiniMax", listOf("MiniMax-M1"), "MiniMax-M1", inUse = false, needsKey = false)
    private fun configured() = AiSettingsUiState(
        currentModel = "deepseek-chat", currentProviderName = "DeepSeek", providers = listOf(deepseek, minimax), keywordExtraction = true, loading = false,
    )
    private val nothing = AiSettingsUiState(currentModel = null, currentProviderName = null, providers = emptyList(), keywordExtraction = true, loading = false)

    private fun show(state: AiSettingsUiState, r: Recorder = Recorder()) {
        compose.setContent { DailyProgressTheme { AiSettingsContent(state, r.actions()) } }
    }

    @Test fun `configured state shows the model, the providers, the switch and the explanations`() {
        val r = Recorder()
        show(configured(), r)
        compose.onNodeWithTag("page-ai-settings").assertIsDisplayed()
        compose.onNodeWithText("AI 服务").assertIsDisplayed()
        compose.onNodeWithTag("ai-current-model").assertIsDisplayed()
        // 这一行点了会弹层，里面的字并进了这一行：要从不合并的树里找
        assertTextWhole(compose.onNodeWithTag("ai-current-name", useUnmergedTree = true))
        compose.onNodeWithTag("ai-current-name", useUnmergedTree = true).assertTextEquals("deepseek-chat")
        compose.onNodeWithText("当前模型 · 全 APP 使用这一个").assertIsDisplayed()
        compose.onNodeWithText("服务商 DeepSeek · 默认模型").assertIsDisplayed()
        compose.onNodeWithText("服务商", substring = false).assertIsDisplayed()
        compose.onNodeWithTag("ai-provider-1").assertIsDisplayed()
        compose.onNodeWithText("deepseek-chat · deepseek-reasoner").assertIsDisplayed()
        compose.onNodeWithTag("ai-provider-2").assertIsDisplayed()
        compose.onNodeWithText("MiniMax-M1", substring = false).assertIsDisplayed()
        compose.onNodeWithTag("ai-add-provider").assertIsDisplayed()
        compose.onNodeWithText("找相关记录时用 AI 提取关键词").assertIsDisplayed()
        compose.onNodeWithText("只把当前记录的前 2000 字发给 AI").assertIsDisplayed()
        compose.onNodeWithTag("ai-keyword-toggle").assertIsOn()
        compose.onNodeWithText("哪些功能会发送哪些数据").assertIsDisplayed()
        for ((what, data) in listOf(
            "对话" to "全部数据概览和工具查询", "修改数据" to "仅最近7天，先经你确认",
            "找关键词" to "当前记录前 2000 字", "制定计划" to "你输入的目标描述",
        )) {
            compose.onNodeWithText(what, substring = false).assertIsDisplayed()
            compose.onNodeWithText(data).assertIsDisplayed()
        }
        compose.onNodeWithTag("ai-current-model").performClick()
        compose.onNodeWithTag("ai-add-provider").performClick()
        compose.onNodeWithTag("ai-provider-2").performClick()
        compose.onNodeWithTag("ai-keyword-toggle").performClick()
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.sheet)
        assertEquals(listOf<Long?>(null, 2L), r.opened)
        assertEquals(1, r.keywords)
        assertEquals(1, r.back)
    }

    @Test fun `with large text each data row stays on one line`() {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                DailyProgressTheme { AiSettingsContent(configured(), Recorder().actions()) }
            }
        }
        for (what in listOf("对话", "修改数据", "找关键词", "制定计划")) {
            assertTrue("$what 折行了", fitsOnOneLine(compose.onNodeWithText(what)))
        }
        for (data in listOf("全部数据概览和工具查询", "仅最近7天，先经你确认", "当前记录前 2000 字", "你输入的目标描述")) {
            assertTrue("$data 折行了", fitsOnOneLine(compose.onNodeWithText(data)))
        }
    }

    @Test fun `nothing configured says so and offers to add one`() {
        val r = Recorder()
        show(nothing, r)
        compose.onNodeWithText("还没有配置 AI 服务").assertIsDisplayed()
        compose.onNodeWithTag("ai-current-model").assertDoesNotExist()
        compose.onNodeWithText("服务商", substring = false).assertIsDisplayed()
        compose.onNodeWithTag("ai-keyword-toggle").assertIsOn()
        compose.onNodeWithText("新增服务商").assertIsDisplayed().performClick()
        assertEquals(listOf<Long?>(null), r.opened)
    }

    @Test fun `nothing is claimed while the page is still loading`() {
        show(AiSettingsUiState(null, null, emptyList(), keywordExtraction = true))
        compose.onNodeWithTag("page-ai-settings").assertIsDisplayed()
        compose.onNodeWithText("还没有配置 AI 服务").assertDoesNotExist()
        compose.onNodeWithTag("ai-add-provider").assertDoesNotExist()
        compose.onNodeWithTag("ai-current-model").assertDoesNotExist()
    }

    @Test fun `the model sheet lists every model and marks the current one`() {
        val r = Recorder()
        show(configured().copy(modelSheet = true), r)
        compose.onNodeWithText("选择模型").assertIsDisplayed()
        compose.onNodeWithTag("ai-model-provider-1").assertTextEquals("DeepSeek")
        compose.onNodeWithTag("ai-model-provider-2").assertTextEquals("MiniMax")
        compose.onNodeWithTag("ai-model-1-deepseek-chat").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("ai-model-1-deepseek-reasoner").assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithTag("ai-model-2-MiniMax-M1").assertIsDisplayed().assertIsNotSelected().performClick()
        assertEquals(listOf(2L to "MiniMax-M1"), r.picked)
        // 点弹层外面，弹层收起
        compose.onNodeWithContentDescription("Close sheet").performClick()
        compose.waitForIdle()
        assertEquals(1, r.dismiss)
    }

    @Test fun `one provider is marked as in use`() {
        val state = mutableStateOf(configured())
        compose.setContent { DailyProgressTheme { AiSettingsContent(state.value, Recorder().actions()) } }
        fun usedTagIsIn(rowTag: String) {
            val tag = compose.onNodeWithText("使用中").getBoundsInRoot()
            val row = compose.onNodeWithTag(rowTag).getBoundsInRoot()
            assertTrue("“使用中”不在 $rowTag 这一行里：$tag / $row", tag.left >= row.left && tag.right <= row.right && tag.top >= row.top && tag.bottom <= row.bottom)
        }
        compose.onAllNodesWithText("使用中").assertCountEquals(1)
        usedTagIsIn("ai-provider-1")
        state.value = configured().copy(
            currentModel = "MiniMax-M1", currentProviderName = "MiniMax", providers = listOf(deepseek.copy(inUse = false), minimax.copy(inUse = true)),
        )
        compose.onAllNodesWithText("使用中").assertCountEquals(1)
        usedTagIsIn("ai-provider-2")
        // 一家也没有在用的
        state.value = configured().copy(providers = listOf(deepseek.copy(inUse = false), minimax.copy(inUse = false)))
        compose.onAllNodesWithText("使用中").assertCountEquals(0)
    }

    @Test fun `the switch is off when the setting is off`() {
        show(configured().copy(keywordExtraction = false))
        compose.onNodeWithTag("ai-keyword-toggle").assertIsOff()
    }

    @Test fun `a model that is not the default of its provider does not say default`() {
        show(configured().copy(currentModel = "deepseek-reasoner"))
        compose.onNodeWithTag("ai-current-name", useUnmergedTree = true).assertTextEquals("deepseek-reasoner")
        compose.onNodeWithText("服务商 DeepSeek", substring = false).assertIsDisplayed()
        compose.onAllNodesWithText("默认模型").assertCountEquals(0)
    }

    @Test fun `a broken key is shown in red`() {
        show(configured().copy(currentModel = null, currentProviderName = null, providers = listOf(deepseek.copy(needsKey = true), minimax)))
        compose.onNodeWithTag("ai-current-model").assertDoesNotExist()
        val hint = compose.onNodeWithText("需要重新输入 API Key", useUnmergedTree = true)
        hint.assertIsDisplayed()
        assertColour(LightColors.error, textColorOf(hint), "需要重新输入 API Key 这一行")
        compose.onNodeWithText("deepseek-chat · deepseek-reasoner").assertDoesNotExist()
        // 别家照常
        compose.onNodeWithText("MiniMax-M1", substring = false).assertIsDisplayed()
    }
}
