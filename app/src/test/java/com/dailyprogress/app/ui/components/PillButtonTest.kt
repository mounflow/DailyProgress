package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.midY
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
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
class PillButtonTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `a disabled pill ignores clicks and is dimmed`() {
        var clicks = 0
        compose.setContent {
            DailyProgressTheme {
                // 透明度是压在页面底色上的，底色要先画出来
                Box(Modifier.background(LightColors.surface)) {
                    PillButton("保存", { clicks++ }, Modifier.testTag("pill"), kind = PillKind.SOLID, enabled = false)
                }
            }
        }
        compose.onNodeWithTag("pill").assertIsDisplayed().performClick()
        assertEquals(0, clicks)
        // 实心绿压上 40% 的不透明度，铺在页面底色上
        val scheme = LightColors
        fun mix(a: Float, b: Float) = a * 0.4f + b * 0.6f
        val background = scheme.surface
        val expected = androidx.compose.ui.graphics.Color(mix(scheme.primary.red, background.red), mix(scheme.primary.green, background.green), mix(scheme.primary.blue, background.blue))
        assertColour(expected, compose.px(compose.onNodeWithTag("pill"), dx = 4.dp, dy = 14.dp), "不能点的实心胶囊")
    }

    @Test fun `a pill can carry an icon before its label`() {
        compose.setContent {
            DailyProgressTheme { PillButton("记录", {}, Modifier.testTag("pill"), icon = Icons.Filled.Edit, kind = PillKind.SOLID) }
        }
        compose.onNodeWithText("记录").assertIsDisplayed()
        compose.onNodeWithTag("pill").assertContentDescriptionEquals()   // 图标是装饰，读屏只读到字
        val icon = compose.onNodeWithTag("pill-icon", useUnmergedTree = true).getBoundsInRoot()
        val label = compose.onNodeWithText("记录", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("图标要在字的左边: $icon / $label", icon.right < label.left && kotlin.math.abs((icon.midY - label.midY).value) < 3f)
    }
}
