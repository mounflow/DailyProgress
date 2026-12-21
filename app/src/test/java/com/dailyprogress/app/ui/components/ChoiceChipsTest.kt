package com.dailyprogress.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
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
class ChoiceChipsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `chips wrap onto a new line when they do not fit`() {
        compose.setContent {
            DailyProgressTheme { ChoiceChips((1..6).map { "标签$it" }, emptySet(), {}, Modifier.width(200.dp)) }
        }
        val tops = (1..6).map { compose.onNodeWithTag("chip-标签$it").getBoundsInRoot().top }
        assertTrue("六个标签在 200dp 宽里至少要排成两行: $tops", tops.toSet().size >= 2)
    }

    @Test fun `a chip shows whether it is on and toggles`() {
        var toggled: String? = null
        compose.setContent {
            DailyProgressTheme { ChoiceChips(listOf("a", "b"), setOf("b"), { toggled = it }) }
        }
        compose.onNodeWithTag("chip-a").assertIsNotSelected()
        compose.onNodeWithTag("chip-b").assertIsSelected()
        compose.onNodeWithTag("chip-b").performClick()
        assertEquals("b", toggled)
        compose.onNodeWithTag("chip-a").performClick()
        assertEquals("a", toggled)
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("b", useUnmergedTree = true)), "选中的标签的字")
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("a", useUnmergedTree = true)), "没选中的标签的字")
    }

    @Test fun `the caller can name the chips and use them as a single choice`() {
        compose.setContent {
            DailyProgressTheme { ChoiceChips(listOf("全部", "技术", "生活"), setOf("技术"), {}, tagFor = { "type-$it" }) }
        }
        compose.onNodeWithTag("type-全部").assertIsNotSelected()
        compose.onNodeWithTag("type-技术").assertIsSelected()
        compose.onNodeWithTag("type-生活").assertIsNotSelected()
        compose.onNodeWithTag("chip-技术").assertDoesNotExist()
    }

    @Test fun `inside a row that scrolls sideways the chips stay on one line`() {
        compose.setContent {
            DailyProgressTheme {
                Row(Modifier.width(200.dp).horizontalScroll(rememberScrollState())) {
                    ChoiceChips((1..6).map { "类型$it" }, emptySet(), {})
                }
            }
        }
        val tops = (1..6).map { compose.onNodeWithTag("chip-类型$it").getBoundsInRoot().top }
        assertEquals(1, tops.toSet().size)
        // getBoundsInRoot 给的是裁到可见范围以内的；要量滑到外面去的标签，用不裁的
        val all = (1..6).map { compose.onNodeWithTag("chip-类型$it").getUnclippedBoundsInRoot() }
        assertTrue("后面的标签排在看不见的右边：$all", compose.onNodeWithTag("chip-类型6").getUnclippedBoundsInRoot().left > 200.dp)
    }
}
