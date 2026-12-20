package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.domain.stats.StageGoal
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.domain.stats.PlanHistoryCell
import com.dailyprogress.app.domain.stats.TrendPoint
import com.dailyprogress.app.domain.usecase.plan.PlanDetailData
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    private val cells = listOf(PlanHistoryCell(d("2026-12-14"), HistoryCellState.MISSED), PlanHistoryCell(d("2026-12-15"), HistoryCellState.DONE))

    private fun data(status: PlanStatus): PlanDetailData {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0, status = status), title = "背单词", logs = logs(1, d("2026-12-15") to 50.0))
        return PlanDetailData(plan = h.plan, history = h, status = status, scheduleSummary = "每天 · 50 个", targetSummary = "数量 · 每次 50 个",
            weekProgress = "本周 已记 1/6", stage = null, cells = cells, trend = listOf(TrendPoint(d("2026-12-14"), d("2026-12-20"), 6, 1)), totalDone = 1, totalValue = 50.0)
    }
    private fun state(status: PlanStatus = PlanStatus.ACTIVE, confirm: ConfirmRequest? = null) =
        PlanDetailUiState(data = data(status), loaded = true, confirm = confirm, sheet = null, message = null, deleted = false)

    @Test fun `an active plan shows the overview, totals, trend, and all actions`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("每天 · 50 个").assertIsDisplayed()
        compose.onNodeWithText("数量 · 每次 50 个").assertIsDisplayed()
        compose.onNodeWithText("本周 已记 1/6").assertIsDisplayed()
        compose.onNodeWithText("最近 12 周").assertIsDisplayed()
        compose.onNodeWithText("累计完成 1 次").assertIsDisplayed()
        compose.onNodeWithText("累计 50 个").assertIsDisplayed()
        compose.onNodeWithTag("trend-bar-0").assertExists()
        compose.onNodeWithTag("detail-edit").assertExists()
        compose.onNodeWithTag("detail-pause").assertExists()
        compose.onNodeWithTag("detail-end").assertExists()
        compose.onNodeWithTag("detail-delete").assertExists()
        compose.onNodeWithTag("detail-resume").assertDoesNotExist()
    }

    @Test fun `the actions sit on one row`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        compose.onNodeWithTag("detail-delete").performScrollTo()
        val tags = listOf("detail-edit", "detail-pause", "detail-end", "detail-delete")
        tags.forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
        val rows = tags.map { compose.onNodeWithTag(it).getBoundsInRoot() }
        for (b in rows) assertTrue("按钮 $b 太窄", b.right - b.left >= 56.dp)
        rows.zipWithNext().forEach { (a, b) ->
            assertTrue("按钮没有排在同一行: $a / $b", abs((a.top - b.top).value) < 0.01f && abs((a.bottom - b.bottom).value) < 0.01f)
        }
    }

    @Test fun `a paused plan offers resume and an ended plan offers only edit and delete`() {
        var resumed = 0
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(PlanStatus.PAUSED), PlanDetailActions(onResume = { resumed++ })) } }
        compose.onNodeWithTag("detail-resume").performClick()
        assertEquals(1, resumed)
        compose.onNodeWithTag("detail-pause").assertDoesNotExist()
    }

    @Test fun `an ended plan has no pause, resume, or end buttons`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(PlanStatus.ENDED), PlanDetailActions()) } }
        compose.onNodeWithTag("detail-edit").assertExists()
        compose.onNodeWithTag("detail-delete").assertExists()
        compose.onNodeWithTag("detail-pause").assertDoesNotExist()
        compose.onNodeWithTag("detail-resume").assertDoesNotExist()
        compose.onNodeWithTag("detail-end").assertDoesNotExist()
    }

    @Test fun `clicking a history cell passes its date and edit calls back`() {
        var clicked: LocalDate? = null
        var edited = 0
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions(onEdit = { edited++ }, onDayClick = { clicked = it })) } }
        compose.onNodeWithTag("history-cell-2026-12-15").performClick()
        assertEquals(d("2026-12-15"), clicked)
        compose.onNodeWithTag("detail-edit").performClick()
        assertEquals(1, edited)
    }

    @Test fun `the confirm dialog shows the delete message and calls back`() {
        var confirmed = 0
        val request = ConfirmRequest(ConfirmKind.DELETE, "删除计划？", "会同时删除 2 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。", "删除")
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(confirm = request), PlanDetailActions(onConfirm = { confirmed++ })) } }
        compose.onNodeWithText("会同时删除 2 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-ok").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `bar labels stay whole and never overlap on a narrow screen with large text`() {
        val start = d("2026-09-28")
        val trend = (0 until 12).map { i -> val from = start.plusWeeks(i.toLong()); TrendPoint(from, from.plusDays(6), 6, 3) }
        val s = state().copy(data = data(PlanStatus.ACTIVE).copy(trend = trend))
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                DailyProgressTheme { PlanDetailContent(s, PlanDetailActions()) }
            }
        }
        val labels = listOf("9/28", "10/5", "10/12", "10/19", "10/26", "11/2", "11/9", "11/16", "11/23", "11/30", "12/7", "12/14")
        val rootWidth = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
        compose.onNodeWithTag("trend-bar-11").performScrollTo()
        val shown = labels.mapNotNull { label ->
            compose.onAllNodes(hasText(label)).fetchSemanticsNodes().firstOrNull()?.let { label to it.boundsInRoot }
        }
        assertTrue("至少要有首尾两个标签", shown.size >= 2)
        assertEquals("最后一根柱子要有标签", "12/14", shown.last().first)
        shown.zip(shown.drop(1)).forEach { (a, b) ->
            assertTrue("'${a.first}' 和 '${b.first}' 挤在一起", a.second.right + 2f < b.second.left)
        }
        assertTrue("第一个标签超出屏幕左边", shown.first().second.left >= 0f)
        assertTrue("最后一个标签超出屏幕右边", shown.last().second.right <= rootWidth)
        for ((label, _) in shown) {
            val node = compose.onNode(hasText(label), useUnmergedTree = true)
            assertTrue("'$label' 被截断", fitsOnOneLine(node))
        }
    }

    /** 文字有没有被截断或折行 */
    private fun fitsOnOneLine(node: SemanticsNodeInteraction): Boolean {
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        return layout.lineCount == 1 && !layout.isLineEllipsized(0) && layout.getLineRight(0) <= layout.size.width + 1f
    }


    @Test fun `a plan with a stage total leads with the goal card`() {
        val g = StageGoal(1, "背单词", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
        compose.setContent { DailyProgressTheme { PlanDetailContent(state().copy(data = data(PlanStatus.ACTIVE).copy(stage = g)), PlanDetailActions()) } }
        compose.onNodeWithText("2350 / 10000 个").assertIsDisplayed()
        val card = compose.onNodeWithTag("stage-card").getBoundsInRoot()
        val summary = compose.onNodeWithText("每天 · 50 个").getBoundsInRoot()
        assertTrue("卡片要在概览上面: $card / $summary", card.bottom <= summary.top)
        // 标题栏已经写着计划名，卡片不再重复一遍；原来 “阶段 x%” 那行文字去掉了
        compose.onAllNodesWithText("背单词").assertCountEquals(1)
        // 卡片能点以后在语义上合并成一点，要到没合并的那棵树里才找得到卡片里自己的文字
        compose.onAllNodes(hasText("阶段", substring = true), useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodes(hasText("阶段", substring = true), useUnmergedTree = true)[0].assertTextEquals("阶段目标")
        compose.onNodeWithText("本周 已记 1/6").assertIsDisplayed()
    }
    @Test fun `tapping the goal card opens the goal page`() {
        var opened = 0
        val g = StageGoal(1, "背单词", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
        compose.setContent { DailyProgressTheme { PlanDetailContent(state().copy(data = data(PlanStatus.ACTIVE).copy(stage = g)), PlanDetailActions(onOpenGoal = { opened++ })) } }
        compose.onNodeWithTag("stage-card").performClick()
        assertEquals(1, opened)
    }
}
