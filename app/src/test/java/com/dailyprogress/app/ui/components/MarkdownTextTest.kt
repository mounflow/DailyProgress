package com.dailyprogress.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.assertTextWhole
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class MarkdownTextTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `a reply with a heading, a list and a code block is drawn as such`() {
        compose.setContent {
            DailyProgressTheme { MarkdownText("## 要点\n\n- 第一项\n- 第二项\n\n1. 先做这个\n\n```\nval x = 1\n```\n\n**结论**：先做 `x`。") }
        }
        for (tag in (0..5).map { "markdown-$it" }) assertTextWhole(compose.onNodeWithTag(tag))
        compose.onNodeWithTag("markdown-0").assertTextEquals("要点")
        compose.onNodeWithTag("markdown-1").assertTextEquals("• 第一项")
        compose.onNodeWithTag("markdown-2").assertTextEquals("• 第二项")
        compose.onNodeWithTag("markdown-3").assertTextEquals("1. 先做这个")
        compose.onNodeWithTag("markdown-4").assertTextEquals("val x = 1")
        compose.onNodeWithTag("markdown-5").assertTextEquals("结论：先做 x。")
        // 标题用 onSurface；正文、列表项是另一种颜色
        assertColour(LightColors.onSurface, textColorOf(compose.onNodeWithTag("markdown-0")), "标题")
        for (tag in listOf("markdown-1", "markdown-3", "markdown-5")) assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithTag(tag)), tag)
        // 标题用 titleMedium，正文用 bodyLarge
        assertEquals(17, textLayoutOf(compose.onNodeWithTag("markdown-0")).layoutInput.style.fontSize.value.toInt())
        assertEquals(16, textLayoutOf(compose.onNodeWithTag("markdown-5")).layoutInput.style.fontSize.value.toInt())
        assertEquals(FontWeight.W700, textLayoutOf(compose.onNodeWithTag("markdown-0")).layoutInput.style.fontWeight)
        assertEquals(FontWeight.W400, textLayoutOf(compose.onNodeWithTag("markdown-5")).layoutInput.style.fontWeight)
        // 行内的：粗体加粗，行内代码等宽；标记符号本身不显示成字
        val spans = textLayoutOf(compose.onNodeWithTag("markdown-5")).layoutInput.text.spanStyles
        assertEquals(listOf(0 until 2, 6 until 7), spans.map { it.start until it.end })
        assertEquals(FontWeight.W700, spans[0].item.fontWeight)
        assertEquals(FontFamily.Monospace, spans[1].item.fontFamily)
        assertColour(LightColors.surfaceVariant, spans[1].item.background, "行内代码的底")
        // 代码块：等宽，一块 surfaceVariant 的圆角底
        val code = compose.onNodeWithTag("markdown-4")
        assertEquals(FontFamily.Monospace, textLayoutOf(code).layoutInput.style.fontFamily)
        assertColour(LightColors.onSurface, textColorOf(code), "代码块里的字")
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithTag("markdown-2")), "第二项")
        assertColour(LightColors.surfaceVariant, compose.px(code, dx = 12.dp, dy = 2.dp), "代码块的底")
        // 四个角是圆的：角上露出来的是底下的颜色，不是这一块的底
        val c = code.getBoundsInRoot()
        val (halfWidth, halfHeight) = ((c.right - c.left) / 2 - 0.5.dp) to ((c.bottom - c.top) / 2 - 0.5.dp)
        for ((dx, dy) in listOf(halfWidth to halfHeight, -halfWidth to halfHeight, halfWidth to -halfHeight, -halfWidth to -halfHeight)) {
            assertFalse("代码块的角还是方的", Px.same(LightColors.surfaceVariant, compose.px(code, dx = dx, dy = dy)))
        }
    }

    @Test fun `dense text is one size smaller, for a chat bubble`() {
        compose.setContent { DailyProgressTheme { MarkdownText("## 要点\n\n先找核心数据结构。", Modifier.testTag("md"), dense = true) } }
        assertEquals(15, textLayoutOf(compose.onNodeWithTag("markdown-0")).layoutInput.style.fontSize.value.toInt())
        assertEquals(14, textLayoutOf(compose.onNodeWithTag("markdown-1")).layoutInput.style.fontSize.value.toInt())
        assertEquals(FontWeight.W400, textLayoutOf(compose.onNodeWithTag("markdown-1")).layoutInput.style.fontWeight)
        assertTextWhole(compose.onNodeWithTag("markdown-1"))
    }
}
