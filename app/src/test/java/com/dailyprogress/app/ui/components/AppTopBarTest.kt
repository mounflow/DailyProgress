package com.dailyprogress.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.ui.textLayoutOf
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
class AppTopBarTest {
    @get:Rule val compose = createComposeRule()

    private val long = "一个非常非常非常非常非常非常非常非常长的计划名称用来测试"
    private fun height(n: SemanticsNodeInteraction) = n.getBoundsInRoot().let { (it.bottom - it.top).value }
    private fun width(n: SemanticsNodeInteraction) = n.getBoundsInRoot().let { (it.right - it.left).value }

    @Test fun `a top-level title is 22pt bold, and a long one ends in an ellipsis on a single line`() {
        compose.setContent { DailyProgressTheme { AppTopBar(long, Modifier.testTag("bar"), actions = { RoundIconButton(Icons.Filled.Settings, "设置", {}) }) } }
        val layout = textLayoutOf(compose.onNodeWithText(long))
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))
        assertEquals(22.sp, layout.layoutInput.style.fontSize)
        assertEquals(FontWeight.W700, layout.layoutInput.style.fontWeight)
        assertEquals(64f, height(compose.onNodeWithTag("bar")), 0.01f)
        compose.onNodeWithContentDescription("设置").assertIsDisplayed()
    }

    @Test fun `with a back button the title is smaller and the button goes back`() {
        var backs = 0
        compose.setContent { DailyProgressTheme { AppTopBar("编辑计划", onBack = { backs++ }) } }
        val style = textLayoutOf(compose.onNodeWithText("编辑计划")).layoutInput.style
        assertEquals(17.sp, style.fontSize)
        assertEquals(FontWeight.W700, style.fontWeight)
        val back = compose.onNodeWithContentDescription("返回")
        assertEquals(38f, width(back), 0.01f)
        back.performClick()
        assertEquals(1, backs)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun `with the largest text a long title still ends in an ellipsis and its buttons stay`() {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2.0f)) {
                DailyProgressTheme { AppTopBar(long, onBack = {}, actions = { RoundIconButton(Icons.Filled.Settings, "设置", {}) }) }
            }
        }
        val title = compose.onNodeWithText(long)
        val layout = textLayoutOf(title)
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))
        val t = title.getBoundsInRoot()
        val back = compose.onNodeWithContentDescription("返回").getBoundsInRoot()
        val gear = compose.onNodeWithContentDescription("设置").getBoundsInRoot()
        assertTrue("标题压到了返回键: $t / $back", t.left >= back.right)
        assertTrue("标题压到了右边的按钮: $t / $gear", t.right <= gear.left)
        compose.onNodeWithContentDescription("设置").assertIsDisplayed()
    }
}
