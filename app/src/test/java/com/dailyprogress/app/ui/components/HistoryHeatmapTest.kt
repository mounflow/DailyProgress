package com.dailyprogress.app.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.domain.stats.PlanHistoryCell
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class HistoryHeatmapTest {
    @get:Rule val compose = createComposeRule()

    private val start = d("2026-09-21")      // 周一
    private val cells = (0..90).map { PlanHistoryCell(start.plusDays(it.toLong()), HistoryCellState.MISSED) }

    @Test fun `the heatmap names the months and the weekdays so it can be read`() {
        compose.setContent { DailyProgressTheme { HistoryHeatmap(cells, {}, Modifier.padding(8.dp)) } }
        // 9 月 21 日起，下一列就是 10 月 1 日：起始月份的标签和它挤在一起，只标后面三个月
        listOf("10月", "11月", "12月").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("9月").assertDoesNotExist()
        listOf("一", "二", "三", "四", "五", "六", "日").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test fun `the starting month is named when there is room before the next month`() {
        val start = d("2026-08-03")      // 周一
        val wide = (0..139).map { PlanHistoryCell(start.plusDays(it.toLong()), HistoryCellState.MISSED) }
        compose.setContent { DailyProgressTheme { HistoryHeatmap(wide, {}, Modifier.padding(8.dp)) } }
        listOf("8月", "9月", "10月", "11月", "12月").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        // 相邻的月份标签不叠在一起
        val labels = listOf("8月", "9月", "10月", "11月", "12月").map { compose.onNodeWithText(it).getBoundsInRoot() }
        for (pair in labels.zipWithNext()) assertTrue("月份标签叠在一起: ${pair.first} / ${pair.second}", pair.first.right <= pair.second.left)
    }

    @Test fun `cells keep their dates and stay clickable`() {
        var clicked: LocalDate? = null
        compose.setContent { DailyProgressTheme { HistoryHeatmap(cells, { clicked = it }, Modifier.padding(8.dp)) } }
        compose.onNodeWithTag("history-cell-2026-12-20").performClick()
        assertEquals(d("2026-12-20"), clicked)
    }

    @Test fun `a month label in the first column is not cut off at the left`() {
        val start = d("2026-09-28")      // 周一；10 月 1 日落在第一列
        val cells = (0..83).map { PlanHistoryCell(start.plusDays(it.toLong()), HistoryCellState.MISSED) }
        var fullWidth = 0.dp
        compose.setContent {
            DailyProgressTheme {
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                fullWidth = with(density) { measurer.measure(AnnotatedString("10月"), MaterialTheme.typography.labelSmall).size.width.toDp() }
                HistoryHeatmap(cells, {}, Modifier.padding(8.dp))
            }
        }
        val label = compose.onNodeWithText("10月").getBoundsInRoot()
        val grid = compose.onNodeWithTag("history-cell-2026-09-28").getBoundsInRoot()
        // 标签比一列宽：多出来的部分要向右伸，左边和格子区的左边对齐。居中的话左边会被滚动区裁掉，“10月” 剩下 “0月”
        assertTrue("标签比一列窄，这个测试测不到裁切", fullWidth > 16.dp + 1.dp)
        assertTrue("标签左边和格子区的左边不齐: $label / $grid", Math.abs((label.left - (grid.left - 1.dp)).value) < 1f)
        val shown = label.right - label.left
        assertTrue("标签被裁掉了: 显示 $shown，整行文字 $fullWidth", shown.value >= fullWidth.value - 0.5f)
    }

    @Test fun `a month label in the last column is not cut off at the right`() {
        val start = d("2026-09-28")      // 周一；到 12 月 6 日，12 月 1 日落在最后一列
        val cells = (0..69).map { PlanHistoryCell(start.plusDays(it.toLong()), HistoryCellState.MISSED) }
        var fullWidth = 0.dp
        compose.setContent {
            DailyProgressTheme {
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                fullWidth = with(density) { measurer.measure(AnnotatedString("12月"), MaterialTheme.typography.labelSmall).size.width.toDp() }
                HistoryHeatmap(cells, {}, Modifier.padding(8.dp))
            }
        }
        // 标签从这一列的左边缘起向右伸，滚动区要在右边给它留出地方
        val label = compose.onNodeWithText("12月").getBoundsInRoot()
        val shown = label.right - label.left
        assertTrue("标签比一列窄，这个测试测不到裁切", fullWidth > 16.dp + 1.dp)
        assertTrue("标签被裁掉了: 显示 $shown，整行文字 $fullWidth", shown.value >= fullWidth.value - 0.5f)
    }
}
