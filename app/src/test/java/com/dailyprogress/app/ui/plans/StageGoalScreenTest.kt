package com.dailyprogress.app.ui.plans

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.domain.stats.PlanHistoryCell
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.usecase.plan.StageGoalData
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class StageGoalScreenTest {
    @get:Rule val compose = createComposeRule()

    // 2026-12-20 开始，2027-12-19 截止，共 365 天。今天 2026-12-22；12-20、12-21 各记了 47，今天还没记
    private val today = d("2026-12-22")
    private val goal = StageGoal(1, "Pushup", ValueType.COUNT, "pcs", 94.0, 10000.0, d("2026-12-20"), d("2027-12-19"), 365, 3, 2, PlanStatus.ACTIVE)
    private fun data() = StageGoalData(
        title = "Pushup", goal = goal, today = today,
        months = StatsCalculator.goalMonths(
            goal, listOf(PlanHistoryCell(d("2026-12-20"), HistoryCellState.DONE), PlanHistoryCell(d("2026-12-21"), HistoryCellState.DONE), PlanHistoryCell(d("2026-12-22"), HistoryCellState.MISSED)),
        ),
    )
    private fun show(data: StageGoalData? = data(), actions: StageGoalActions = StageGoalActions()) {
        compose.setContent { DailyProgressTheme { StageGoalContent(StageGoalUiState(data = data, loaded = true), actions) } }
    }

    @Test fun `the page shows the plan name, the card, the range of the goal, and the grid`() {
        var backed = 0
        show(actions = StageGoalActions(onBack = { backed++ }))
        compose.onNodeWithText("Pushup").assertIsDisplayed()
        compose.onNodeWithText("阶段目标").assertIsDisplayed()
        compose.onNodeWithText("94 / 10000 pcs").assertIsDisplayed()
        compose.onNodeWithText("整个目标期的记录").assertIsDisplayed()
        compose.onNodeWithText("2026年12月20日–2027年12月19日 · 共 365 天").assertIsDisplayed()
        compose.onNodeWithTag("goal-grid").assertIsDisplayed()
        compose.onNodeWithTag("goal-today").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, backed)
    }

    @Test fun `the card here opens nothing, and the page offers no plan actions`() {
        show()
        compose.onNodeWithTag("stage-card").assertHasNoClickAction()
        compose.onNodeWithContentDescription("查看整个目标期的记录").assertDoesNotExist()
        listOf("编辑", "暂停", "结束", "删除").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test fun `a plan without a stage goal says so`() {
        show(data = data().copy(goal = null, months = emptyList()))
        compose.onNodeWithText("这个计划没有阶段目标").assertIsDisplayed()
        compose.onNodeWithTag("goal-grid").assertDoesNotExist()
    }

    @Test fun `a missing plan says so`() {
        show(data = null)
        compose.onNodeWithText("计划不存在").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w393dp-h873dp-xxhdpi")
    fun `a year fits on the phone without scrolling`() {
        // 这台手机是 393×873dp；状态栏 80px（29dp）、手势条 44px（16dp），Robolectric 里没有这两条，所以从页面高度里减掉
        show()
        val page = compose.onNodeWithTag("page-stage-goal").getBoundsInRoot()
        val grid = compose.onNodeWithTag("goal-grid")
        assertEquals(grid.getUnclippedBoundsInRoot().bottom.value, grid.getBoundsInRoot().bottom.value, 0.01f)   // 没被滚动区裁掉
        val spare = page.bottom - 29.dp - 16.dp - grid.getBoundsInRoot().bottom
        assertTrue("最后一行月历离手机屏幕底只剩 $spare，要滚动才看得全", spare >= 48.dp)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun `on a short screen with large text the last month can be scrolled to`() {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                DailyProgressTheme { StageGoalContent(StageGoalUiState(data = data(), loaded = true), StageGoalActions()) }
            }
        }
        compose.onNodeWithTag("goal-month-2027-12").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("goal-cell-2027-12-19").assertIsDisplayed()
    }
}
