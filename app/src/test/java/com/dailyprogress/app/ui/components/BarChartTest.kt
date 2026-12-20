package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
class BarChartTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `a bar with data shows its rate above it, empty and zero bars show no rate`() {
        val bars = listOf(Bar("10/26", 20, "bar-a"), Bar("11/2", 0, "bar-b"), Bar("11/9", null, "bar-c"), Bar("11/16", 100, "bar-d"))
        compose.setContent { DailyProgressTheme { BarChart(bars, Modifier.padding(8.dp)) } }
        compose.onNodeWithTag("bar-a-value").assertTextEquals("20%")
        compose.onNodeWithTag("bar-d-value").assertTextEquals("100%")
        compose.onNodeWithTag("bar-b-value").assertDoesNotExist()
        compose.onNodeWithTag("bar-c-value").assertDoesNotExist()
        // 数值在柱子上方，不和下面的日期标签挤在一起
        assertTrue(
            "数值标签要贴在柱子上方",
            compose.onNodeWithTag("bar-a-value").getBoundsInRoot().bottom < compose.onNodeWithTag("bar-a").getBoundsInRoot().let { (it.top + it.bottom) / 2 },
        )
    }

    @Test
    @Config(qualifiers = "w320dp-h891dp-xxhdpi")      // 12 列，每列不到 26dp，“100%”放不下相邻两个
    fun `value labels never overlap on a narrow screen`() {
        val bars = (0 until 12).map { Bar("${10 + it / 4}/${1 + it}", if (it == 2) 7 else 100, "bar-$it") }
        compose.setContent { DailyProgressTheme { BarChart(bars, Modifier.padding(8.dp)) } }
        // 最后一个有数据的柱子一定标出来
        compose.onNodeWithTag("bar-11-value").assertIsDisplayed()
        compose.onNodeWithTag("bar-2-value").assertTextEquals("7%")
        val values = (0 until 12).filter { compose.onAllNodesWithTag("bar-$it-value").fetchSemanticsNodes().isNotEmpty() }
            .map { compose.onNodeWithTag("bar-$it-value").getBoundsInRoot() }.sortedBy { it.left }
        assertTrue("至少要有数值标签: $values", values.size >= 2)
        for (pair in values.zipWithNext()) {
            assertTrue("数值标签重叠了: ${pair.first} 和 ${pair.second}", pair.first.right <= pair.second.left)
        }
    }

    @Test fun `a week with nothing done leaves a low stub, a week with nothing due leaves a faint line`() {
        val bars = listOf(Bar("10/26", 0, "bar-a"), Bar("11/2", null, "bar-b"), Bar("11/9", 50, "bar-c"))
        compose.setContent { DailyProgressTheme { BarChart(bars, Modifier.padding(8.dp)) } }
        // px(node, dy = 正数) 是从节点中点往下量：贴着绘图区的底边
        val stub = compose.onNodeWithTag("bar-a-plot")
        val stubH = stub.getBoundsInRoot().let { (it.bottom - it.top) / 2 }
        assertColour(LightAppColors.chartStub, compose.px(stub, dy = stubH - 1.5.dp), "完成率是 0 的那一道")
        assertFalse("那一道比 3dp 高", Px.same(LightAppColors.chartStub, compose.px(stub, dy = stubH - 3.5.dp)))
        val none = compose.onNodeWithTag("bar-b-plot")
        val noneH = none.getBoundsInRoot().let { (it.bottom - it.top) / 2 }
        assertColour(LightAppColors.hairline, compose.px(none, dy = noneH - 1.dp), "没有应做项的那一道")
        assertFalse("那道细线比 2dp 粗", Px.same(LightAppColors.hairline, compose.px(none, dy = noneH - 2.5.dp)))
    }

    @Test fun `bars are half as wide as their column, as tall as their rate, and the rate above is small and green`() {
        val bars = listOf(Bar("10/26", 25, "bar-a"), Bar("11/2", 100, "bar-b"))
        compose.setContent { DailyProgressTheme { BarChart(bars, Modifier.padding(8.dp)) } }
        val plot = compose.onNodeWithTag("bar-a-plot")
        val b = plot.getBoundsInRoot()
        val halfW = (b.right - b.left) / 2
        val halfH = (b.bottom - b.top) / 2
        assertColour(LightColors.primary, compose.px(plot, dy = halfH - 4.dp), "柱子的底下")
        assertFalse("柱子比半列宽", Px.same(LightColors.primary, compose.px(plot, dx = -(halfW - 2.dp), dy = halfH - 4.dp)))
        assertColour(LightColors.primary, compose.px(plot, dx = -(halfW / 2 - 3.dp), dy = halfH - 4.dp), "柱子贴着半列的边")
        assertColour(LightColors.primary, compose.px(plot, dy = halfH - 20.dp), "柱子里")
        assertFalse("柱子比 25% 高", Px.same(LightColors.primary, compose.px(plot, dy = halfH - 40.dp)))
        val value = compose.onNodeWithText("25%", useUnmergedTree = true)
        val style = textLayoutOf(value).layoutInput.style
        assertEquals(11.sp, style.fontSize); assertEquals(FontWeight.W700, style.fontWeight)
        assertColour(LightAppColors.onTint, textColorOf(value), "柱子上面的百分比")
        assertTrue("百分比没有贴在柱子上方", compose.onNodeWithTag("bar-a-value").getBoundsInRoot().bottom <= b.top + 0.5.dp)
    }
}
