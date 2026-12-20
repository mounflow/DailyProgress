package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.DailyProgressTheme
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
}
