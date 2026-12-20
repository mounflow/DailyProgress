package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class FormRowTest {
    @get:Rule val compose = createComposeRule()

    @Composable
    private fun page(content: @Composable () -> Unit) {
        DailyProgressTheme {
            AppCard {
                Column(Modifier.width(300.dp)) { content() }
            }
        }
    }

    @Test fun `a form row puts a small grey label above its content and a hairline between rows`() {
        compose.setContent {
            page {
                FormRow("名称", Modifier.testTag("row-1")) { FormTextField("背单词", {}, Modifier.testTag("field")) }
                FormRow("排期", Modifier.testTag("row-2"), last = true) { Text("每天", Modifier.testTag("next")) }
            }
        }
        val style = textLayoutOf(compose.onNodeWithText("名称")).layoutInput.style
        assertEquals(12.sp, style.fontSize); assertEquals(FontWeight.W600, style.fontWeight)
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("名称")), "标签")
        val field = compose.onNodeWithTag("field").getBoundsInRoot()
        val label = compose.onNodeWithText("名称").getBoundsInRoot()
        assertEquals(48f, (field.bottom - field.top).value, 0.01f)
        assertTrue("标签不在内容上面", field.top >= label.bottom)
        assertColour(LightAppColors.track, compose.px(compose.onNodeWithTag("field"), dy = -23.5.dp), "输入框的底")
        // 第一项的底边上是细分隔线；最后一项没有
        val first = compose.onNodeWithTag("row-1").getBoundsInRoot()
        assertColour(LightAppColors.hairline, compose.px(compose.onNodeWithTag("row-1"), dy = (first.bottom - first.top) / 2 - 0.5.dp), "分隔线")
        val second = compose.onNodeWithTag("row-2").getBoundsInRoot()
        assertFalse("最后一项下面不该有分隔线", Px.same(LightAppColors.hairline, compose.px(compose.onNodeWithTag("row-2"), dy = (second.bottom - second.top) / 2 - 0.5.dp)))
    }

    @Test fun `a field in error is outlined in red, and so is its label`() {
        compose.setContent {
            page {
                FormRow("名称", Modifier.testTag("row"), error = true, last = true) {
                    FormTextField("背", {}, Modifier.testTag("field"), error = true)
                }
            }
        }
        assertColour(LightColors.error, compose.px(compose.onNodeWithTag("field"), dy = -23.5.dp), "出错的输入框的边")
        assertColour(LightColors.error, textColorOf(compose.onNodeWithText("名称")), "出错的标签")
    }

    // 输入框用 TextFieldState，值归外面管：两边都要对得上
    @Test fun `typing in a field reports the new text, and a value changed from outside shows in the field`() {
        var value by mutableStateOf("背")
        compose.setContent {
            page {
                FormRow("名称", last = true) { FormTextField(value, { value = it }, Modifier.testTag("field"), suffix = "个") }
            }
        }
        val input = compose.onNode(hasSetTextAction(), useUnmergedTree = true)
        input.assertTextEquals("背")
        input.performTextReplacement("背单词")
        compose.waitForIdle()
        assertEquals("背单词", value)
        compose.runOnIdle { value = "跑步" }
        compose.onNode(hasSetTextAction(), useUnmergedTree = true).assertTextEquals("跑步")
        compose.onNodeWithText("个", useUnmergedTree = true).assertIsDisplayed()
    }
}
