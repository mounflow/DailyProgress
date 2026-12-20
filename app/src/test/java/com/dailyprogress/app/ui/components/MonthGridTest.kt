package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.GoalMonth
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.domain.stats.PlanHistoryCell
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.testutil.Fixtures.d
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
import java.time.LocalDate
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class MonthGridTest {
    @get:Rule val compose = createComposeRule()

    // 2026-12-20 是周日。12 月 1 日是周二，所以 20 日在 12 月月历的第 3 行第 7 列
    private val goal = StageGoal(1, "Pushup", ValueType.COUNT, "pcs", 0.0, 10000.0, d("2026-12-20"), d("2027-12-19"), 365, 3, 0, PlanStatus.ACTIVE)
    private val today = d("2026-12-22")

    /** 没给格子的日子都还在“还没到”那边 */
    private fun months(vararg cells: Pair<String, HistoryCellState>) =
        StatsCalculator.goalMonths(goal, cells.map { PlanHistoryCell(d(it.first), it.second) })

    /** 宽 360dp 时格宽正好 12dp，一个月历 84dp 宽 */
    private fun show(m: List<GoalMonth> = months(), width: Dp = 360.dp, onWhite: Boolean = false, date: LocalDate = today) {
        compose.setContent {
            DailyProgressTheme {
                val grid = @Composable { MonthGrid(m, date, Modifier.width(width)) }
                if (onWhite) Surface(color = Color.White) { grid() } else grid()
            }
        }
    }
    private fun block(month: String) = compose.onNodeWithTag("goal-month-$month").getUnclippedBoundsInRoot()
    private fun cell(date: String) = compose.onNodeWithTag("goal-cell-$date").getUnclippedBoundsInRoot()
    private fun assertDp(expected: Float, actual: Dp) = assertEquals(expected, actual.value, 0.01f)

    @Test fun `calendars run four to a row, in order, with the year on the first one and on January`() {
        show()
        val labels = compose.onAllNodes(hasText("月", substring = true)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].first().text }
        assertEquals(listOf("2026年12月", "2027年1月", "2月", "3月", "4月", "5月", "6月", "7月", "8月", "9月", "10月", "11月", "12月"), labels)
        val dec = block("2026-12")
        assertDp(84f, dec.right - dec.left)
        // 第一行：1、2、3 月和 12 月顶边对齐，左边依次差 92dp（84 + 8）
        listOf("2027-01", "2027-02", "2027-03").forEachIndexed { i, m ->
            assertDp(dec.top.value, block(m).top)
            assertDp(((i + 1) * 92).toFloat(), block(m).left - dec.left)
        }
        // 第二行从头开始，在第一行最高的月历下面 12dp
        assertDp(0f, block("2027-04").left - dec.left)
        assertDp((dec.bottom - dec.top + 12.dp).value, block("2027-04").top - dec.top)
        // 第 13 个月历自己占第四行
        assertDp(0f, block("2027-12").left - dec.left)
        assertTrue((block("2027-12").top - block("2027-11").bottom) >= 12.dp)
        // 星期只在第一行月历的上方标一次
        listOf("一", "二", "三", "四", "五", "六", "日").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        assertTrue((dec.top - compose.onNodeWithText("一").getBoundsInRoot().bottom) >= 0.dp)
    }

    @Test fun `a day sits in the column of its weekday and the row of its week`() {
        show()
        val dec = block("2026-12"); val jan = block("2027-01")
        assertDp(12f, cell("2026-12-20").right - cell("2026-12-20").left)        // 一天占一格
        assertDp(72f, cell("2026-12-20").left - dec.left)                          // 周日：第 7 列
        assertDp(0f, cell("2026-12-21").left - dec.left)                           // 周一：第 1 列
        assertDp(12f, cell("2026-12-21").top - cell("2026-12-20").top)            // 下一周
        assertDp(48f, cell("2027-01-01").left - jan.left)                          // 2027-01-01 是周五：第 5 列
        assertTrue((cell("2027-01-01").top - jan.top) in 8.dp..32.dp)              // 第一周紧贴在月份标签下面
    }

    @Test fun `a six-week month pushes the next row of calendars down`() {
        show()
        val may = block("2027-05")
        assertDp(60f, cell("2027-05-31").top - cell("2027-05-01").top)           // 2027-05-01 是周六，在第 1 行；31 日在第 6 行
        assertDp(0f, cell("2027-05-31").left - may.left)                           // 周一
        assertDp(12f, may.bottom - block("2027-04").bottom)                       // 同一行里比 4 月（5 行）高一行
        assertDp(12f, block("2027-08").top - may.bottom)                           // 下一行在它下面 12dp
    }

    @Test fun `every day of the goal period is drawn and nothing outside it`() {
        show()
        listOf("2026-12-20", "2027-12-19").forEach { compose.onNodeWithTag("goal-cell-$it").assertExists() }
        listOf("2026-12-19", "2027-12-20").forEach { compose.onNodeWithTag("goal-cell-$it").assertDoesNotExist() }
        val tags = mutableListOf<String>()
        fun walk(node: SemanticsNode) { node.config.getOrNull(SemanticsProperties.TestTag)?.let(tags::add); node.children.forEach(::walk) }
        walk(compose.onNodeWithTag("goal-grid").fetchSemanticsNode())
        assertEquals(365, tags.count { it.startsWith("goal-cell-") })
    }

    @Test fun `cell colours follow the state, and days not yet reached look like days that do not count`() {
        show(
            months("2026-12-20" to HistoryCellState.DONE, "2026-12-21" to HistoryCellState.PARTIAL,
                "2026-12-22" to HistoryCellState.MISSED, "2026-12-23" to HistoryCellState.EXCLUDED),
            onWhite = true,
        )
        val primary = LightColors.primary
        assertColour(primary, "goal-cell-2026-12-20")
        assertColour(blend(primary, 0.45f), "goal-cell-2026-12-21")
        assertColour(LightColors.outlineVariant, "goal-cell-2026-12-22")
        assertColour(LightColors.surfaceContainerHigh, "goal-cell-2026-12-23")
        assertColour(LightColors.surfaceContainerHigh, "goal-cell-2026-12-24")            // 还没到
    }

    /** 白底上按 sRGB 分量混合出来的颜色 */
    private fun blend(fg: Color, alpha: Float) = Color(
        Color.White.red + (fg.red - Color.White.red) * alpha,
        Color.White.green + (fg.green - Color.White.green) * alpha,
        Color.White.blue + (fg.blue - Color.White.blue) * alpha,
    )

    private fun assertColour(expected: Color, tag: String) {
        val bitmap = compose.onNodeWithTag(tag).captureToImage()
        val actual = bitmap.toPixelMap()[bitmap.width / 2, bitmap.height / 2]
        assertTrue("$tag 的颜色是 $actual，应该是 $expected",
            abs(expected.red - actual.red) < 0.01f && abs(expected.green - actual.green) < 0.01f && abs(expected.blue - actual.blue) < 0.01f)
    }

    @Test fun `today is ringed once, around today's cell`() {
        show()
        compose.onAllNodesWithTag("goal-today").assertCountEquals(1)
        assertEquals(compose.onNodeWithTag("goal-cell-2026-12-22").getUnclippedBoundsInRoot(), compose.onNodeWithTag("goal-today").getUnclippedBoundsInRoot())
    }

    @Test fun `no day is ringed when today is outside the goal period`() {
        show(date = d("2027-12-20"))
        compose.onAllNodesWithTag("goal-today").assertCountEquals(0)
    }

    @Test fun `cells cannot be tapped`() {
        show()
        compose.onNodeWithTag("goal-cell-2026-12-20").assertHasNoClickAction()
        compose.onNodeWithTag("goal-grid").assertHasNoClickAction()
    }

    @Test fun `the row of calendars fills the width it is given`() {
        show(width = 300.dp)
        val dec = block("2026-12")
        assertDp(300f, block("2027-03").right - dec.left)
        assertDp(69f, dec.right - dec.left)
        assertDp(8f, block("2027-01").left - dec.right)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `on a narrow screen with large text the year drops out of the labels and the weekday row thins out`() {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                DailyProgressTheme { MonthGrid(months(), today, Modifier.width(328.dp)) }       // 360 − 16×2，格宽约 10.9dp
            }
        }
        compose.onNodeWithText("2026年12月").assertDoesNotExist()
        compose.onAllNodesWithText("12月").assertCountEquals(2)
        listOf("一", "四", "日").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        listOf("二", "三", "五", "六").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        // 13 个月份标签都是一行、没被裁；同一行的相邻两个不叠在一起
        val labels = compose.onAllNodes(hasText("月", substring = true)).fetchSemanticsNodes()
        assertEquals(13, labels.size)
        labels.forEach { whole(it) }
        labels.zipWithNext().forEach { (a, b) ->
            if (a.boundsInRoot.top == b.boundsInRoot.top) assertTrue("月份标签叠在一起: ${a.boundsInRoot} / ${b.boundsInRoot}", a.boundsInRoot.right <= b.boundsInRoot.left)
        }
    }

    /** 这行字只有一行、没有被省略，也没有比自己的位置宽 */
    private fun whole(node: SemanticsNode) {
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        assertTrue("折行了", layout.lineCount == 1)
        assertTrue("被省略了", !layout.isLineEllipsized(0))
        assertTrue("比自己的位置宽，伸出去的部分会被裁: ${layout.size.width} > ${node.size.width}", layout.size.width <= node.size.width + 1)
    }
}
