package com.dailyprogress.app.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.ui.theme.DailyProgressTheme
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
class AboutScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `shows the app name, version and the privacy note`() {
        var back = 0
        compose.setContent { DailyProgressTheme { AboutContent(onBack = { back++ }) } }
        compose.onNodeWithTag("page-about").assertExists()
        compose.onNodeWithText("关于").assertIsDisplayed()
        compose.onNodeWithText("日拱一足").assertIsDisplayed()
        val version = compose.onNodeWithTag("about-version").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
        assertTrue(version, Regex("版本 \\d+\\.\\d+\\.\\d+").matches(version))
        compose.onNodeWithText("数据全部保存在本机。只有你使用 AI 功能时，才会把你选中的内容发给你配置的服务商。").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, back)
    }
}
