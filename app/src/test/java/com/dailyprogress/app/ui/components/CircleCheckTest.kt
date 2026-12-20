package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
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
class CircleCheckTest {
    @get:Rule val compose = createComposeRule()

    /** 和页面一样：铺着页面底色 */
    @Composable private fun page(content: @Composable () -> Unit) = DailyProgressTheme { Surface(color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) { content() } } }

    @Test fun `the three states look different`() {
        compose.setContent {
            page {
                Row {
                    CircleCheck(ItemState.DONE, true, {}, Modifier.testTag("done"))
                    CircleCheck(ItemState.PARTIAL, true, {}, Modifier.testTag("half"))
                    CircleCheck(ItemState.MISSED, true, {}, Modifier.testTag("missed"))
                }
            }
        }
        assertColour(LightColors.primary, compose.px(compose.onNodeWithTag("done"), dx = 8.dp), "完成的圆")
        assertColour(LightAppColors.attentionFill, compose.px(compose.onNodeWithTag("half"), dx = -8.dp), "部分完成的左半边")
        assertColour(LightColors.background, compose.px(compose.onNodeWithTag("half"), dx = 8.dp), "部分完成的右半边是空的")
        assertColour(LightAppColors.outlineSoft, compose.px(compose.onNodeWithTag("missed"), dx = 11.dp), "没做的描边")
        assertColour(LightColors.background, compose.px(compose.onNodeWithTag("missed"), dx = 7.dp), "没做的里面是空的")
    }

    @Test fun `tapping the circle calls back, and a disabled one does not`() {
        var clicks = 0
        compose.setContent {
            page {
                Row {
                    CircleCheck(ItemState.MISSED, true, { clicks++ }, Modifier.testTag("on"))
                    CircleCheck(null, false, { clicks++ }, Modifier.testTag("off"))
                }
            }
        }
        compose.onNodeWithTag("on").performClick()
        compose.onNodeWithTag("off").assertIsNotEnabled().performClick()
        compose.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test fun `a circle that is still open today wears the warm outline`() {
        compose.setContent { page { CircleCheck(ItemState.MISSED, true, {}, Modifier.testTag("c"), highlight = true) } }
        assertColour(LightAppColors.attentionOutline, compose.px(compose.onNodeWithTag("c"), dx = 11.dp), "待做的描边")
    }
}
