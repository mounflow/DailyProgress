package com.dailyprogress.app.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private class Recorder {
        var back = 0
        var ai = 0
        var data = 0
        var about = 0
        fun actions() = SettingsActions(onBack = { back++ }, onOpenAi = { ai++ }, onOpenData = { data++ }, onOpenAbout = { about++ })
    }

    private fun show(r: Recorder = Recorder()) {
        compose.setContent { DailyProgressTheme { SettingsContent(SettingsUiState(), r.actions()) } }
    }

    @Test fun `three rows lead to ai, data and about`() {
        val r = Recorder()
        show(r)
        compose.onNodeWithTag("page-settings").assertExists()
        compose.onNodeWithText("设置").assertIsDisplayed()
        compose.onNodeWithTag("settings-ai").assertIsDisplayed().performClick()
        compose.onNodeWithText("还没有配置").assertIsDisplayed()
        compose.onNodeWithText("导出、导入、回收站").assertIsDisplayed()
        compose.onNodeWithTag("settings-data").assertIsDisplayed().performClick()
        compose.onNodeWithTag("settings-about").assertIsDisplayed().performClick()
        assertEquals(1, r.ai)
        assertEquals(1, r.data)
        assertEquals(1, r.about)
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `the ai row names the current model`() {
        compose.setContent { DailyProgressTheme { SettingsContent(SettingsUiState(aiSubtitle = "deepseek-chat"), Recorder().actions()) } }
        compose.onNodeWithTag("settings-ai").assertIsDisplayed()
        compose.onNodeWithText("deepseek-chat").assertIsDisplayed()
        compose.onNodeWithText("还没有配置").assertDoesNotExist()
    }
}
