package com.dailyprogress.app.ui.stats

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.midX
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.*
import com.dailyprogress.app.domain.usecase.stats.DayViewData
import com.dailyprogress.app.domain.usecase.stats.PeriodViewData
import com.dailyprogress.app.domain.usecase.stats.StatsData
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
import java.time.YearMonth
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class StatsPeriodScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = d("2026-12-19")
    private fun period(due: Int, done: Int, plans: List<PlanStats> = emptyList(), tasksDue: Int = 0, tasksDone: Int = 0, totals: List<UnitTotal> = emptyList()) =
        PeriodStats(d("2026-12-14"), d("2026-12-20"), due, done, plans, tasksDue, tasksDone, totals)

    private fun data(week: PeriodStats, month: PeriodStats = week): StatsData {
        val heat = (1..31).map { HeatmapCell(d("2026-12-%02d".format(it)), 0, 0, it > 19) }
        val emptyDay = DayStats(today, 0, 0, emptyList(), emptyList(), emptyList())
        return StatsData(
            isEmpty = false, today = today, anchor = today,
            day = DayViewData(YearMonth.of(2026, 12), heat, emptyDay),
            week = PeriodViewData(TrendUnit.WEEK, DateRange(d("2026-12-14"), d("2026-12-20")), week, listOf(TrendPoint(d("2026-12-14"), d("2026-12-20"), 6, 3))),
            month = PeriodViewData(TrendUnit.MONTH, DateRange(d("2026-12-01"), d("2026-12-31")), month, listOf(TrendPoint(d("2026-12-01"), d("2026-12-31"), 19, 10))),
        )
    }
    private fun uiState(tab: StatsTab, data: StatsData, anchor: LocalDate = today) = StatsUiState(tab, today, anchor, data)

    @Test fun `the week view shows the rate, each plan's progress, the tasks row, and the trend`() {
        val plans = listOf(
            PlanStats(1, "背单词", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 6, 3, 1, 160.0, null),
            PlanStats(2, "健身", ScheduleType.WEEKLY_TIMES, ValueType.NONE, null, null, 3, 2, 0, null, null),
        )
        val s = data(period(due = 9, done = 5, plans = plans, tasksDue = 2, tasksDone = 1, totals = listOf(UnitTotal("个", 150.0))))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s), StatsActions()) } }
        compose.onNodeWithText("12月14日–12月20日").assertIsDisplayed()
        compose.onNodeWithText("5/9 · 56%").assertIsDisplayed()
        compose.onNodeWithText("150 个").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("3/6 · 50%").assertIsDisplayed()
        compose.onNodeWithText("160 个").assertIsDisplayed()
        compose.onNodeWithText("健身").assertIsDisplayed()
        compose.onNodeWithText("2/3 · 67%").assertIsDisplayed()
        compose.onNodeWithText("临时任务").assertIsDisplayed()
        compose.onNodeWithText("1/2").assertIsDisplayed()
        compose.onNodeWithText("最近 8 周").assertIsDisplayed()
        compose.onNodeWithTag("stats-bar-0").assertExists()
    }

    @Test fun `the breakdown lines its columns up whether or not a row has a total`() {
        val plans = listOf(
            PlanStats(1, "背单词", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 6, 3, 1, 160.0, null),
            PlanStats(2, "健身", ScheduleType.WEEKLY_TIMES, ValueType.NONE, null, null, 3, 2, 0, null, null),
        )
        val s = data(period(due = 9, done = 5, plans = plans, tasksDue = 2, tasksDone = 1, totals = listOf(UnitTotal("个", 150.0))))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s), StatsActions()) } }
        compose.onNodeWithText("完成情况").assertIsDisplayed()
        compose.onNodeWithText("本期累计").assertIsDisplayed()
        val withTotal = compose.onNodeWithText("3/6 · 50%", useUnmergedTree = true).getBoundsInRoot()
        val withoutTotal = compose.onNodeWithText("2/3 · 67%", useUnmergedTree = true).getBoundsInRoot()
        // 有没有累计量，完成情况都在同一列
        assertTrue(abs((withTotal.right - withoutTotal.right).value) < 0.01f)
        val total = compose.onNodeWithText("160 个", useUnmergedTree = true).getBoundsInRoot()
        // 完成率和累计量之间留出清楚的空隙
        assertTrue("完成率和累计量挤在一起了: $withTotal / $total", total.left - withTotal.right >= 16.dp)
        // 列标题、数值、临时任务都对齐在同一列的右边缘
        val tasksRate = compose.onNodeWithText("1/2", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(abs((tasksRate.right - withTotal.right).value) < 0.01f)
        assertTrue(abs((compose.onNodeWithText("本期累计", useUnmergedTree = true).getBoundsInRoot().right - total.right).value) < 0.01f)
    }

    @Test fun `a period with nothing due shows the message, hides the breakdown, and keeps the trend`() {
        val s = data(period(due = 0, done = 0))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.MONTH, s), StatsActions()) } }
        compose.onNodeWithText("2026年12月").assertIsDisplayed()
        compose.onNodeWithText("本期没有应做项").assertIsDisplayed()
        compose.onNodeWithTag("stats-tasks").assertDoesNotExist()
        compose.onNodeWithText("最近 6 个月").assertIsDisplayed()
    }

    @Test fun `clicking a plan row, the arrows, and back to this week calls back`() {
        var opened: Long? = null
        var prev = 0; var next = 0; var back = 0
        val plans = listOf(PlanStats(1, "背单词", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 6, 3, 1, 160.0, null))
        val s = data(period(due = 6, done = 3, plans = plans))
        compose.setContent {
            DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s, anchor = d("2026-12-01")), StatsActions(onOpenPlan = { opened = it }, onPrevious = { prev++ }, onNext = { next++ }, onBackToToday = { back++ })) }
        }
        compose.onNodeWithTag("stats-plan-1").performClick()
        assertEquals(1L, opened)
        compose.onNodeWithContentDescription("上一周").performClick()
        compose.onNodeWithContentDescription("下一周").performClick()
        assertEquals(1, prev); assertEquals(1, next)
        compose.onNodeWithText("回到本周").assertIsDisplayed()
        compose.onNodeWithTag("stats-back-to-today").performClick()
        assertEquals(1, back)
    }

    @Test fun `the month view shows the month label, the month trend, and back to this month`() {
        val s = data(period(due = 19, done = 10), month = period(due = 19, done = 10))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.MONTH, s, anchor = d("2026-11-10")), StatsActions()) } }
        compose.onNodeWithText("2026年12月").assertIsDisplayed()
        compose.onNodeWithText("回到本月").assertIsDisplayed()
        compose.onNodeWithText("最近 6 个月").assertIsDisplayed()
        compose.onNodeWithText("10/19 · 53%").assertIsDisplayed()
        compose.onNodeWithContentDescription("上一个月").assertExists()
        compose.onNodeWithContentDescription("下一个月").assertExists()
    }

    @Test fun `the arrows are plain round buttons on either side of a bold period title`() {
        val s = data(period(due = 6, done = 3))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s), StatsActions()) } }
        val prev = compose.onNodeWithContentDescription("上一周").getBoundsInRoot()
        val next = compose.onNodeWithContentDescription("下一周").getBoundsInRoot()
        val title = compose.onNodeWithText("12月14日–12月20日")
        assertEquals(38f, (prev.right - prev.left).value, 0.01f)
        assertEquals(38f, (next.bottom - next.top).value, 0.01f)
        assertTrue("标题没有夹在两个按钮中间: $prev / $next", prev.right <= title.getBoundsInRoot().left && title.getBoundsInRoot().right <= next.left)
        val style = textLayoutOf(title).layoutInput.style
        assertEquals(17.sp, style.fontSize); assertEquals(FontWeight.W700, style.fontWeight)
    }

    @Test fun `away from the current period a small outlined pill shows the way back`() {
        val s = data(period(due = 6, done = 3))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s, anchor = d("2026-12-01")), StatsActions()) } }
        val pill = compose.onNodeWithTag("stats-back-to-today")
        assertEquals(44f, pill.getBoundsInRoot().let { (it.bottom - it.top).value }, 0.01f)
        assertColour(LightAppColors.card, compose.px(pill, dy = 15.dp), "回到本周")
        assertColour(LightColors.onSurface, textColorOf(compose.onNodeWithText("回到本周", useUnmergedTree = true)), "回到本周的字")
        val page = compose.onNodeWithTag("page-stats").getBoundsInRoot()
        assertTrue("没有居中", abs((pill.getBoundsInRoot().midX - page.midX).value) < 1f)
    }

    @Test fun `the week view offers a review`() {
        var reviewed: LocalDate? = null
        val s = data(period(due = 9, done = 5))
        compose.setContent {
            DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s).copy(aiConfigured = true), StatsActions(onWeeklyReview = { reviewed = it })) }
        }
        compose.onNodeWithTag("stats-configure-ai").assertDoesNotExist()
        compose.onNodeWithTag("stats-ai-notice").assertDoesNotExist()
        val pill = compose.onNodeWithTag("stats-week-review").assertIsDisplayed().assertTextEquals("周复盘")
        // 在概览下面、完成情况上面
        assertTrue(compose.onNodeWithText("5/9 · 56%").getBoundsInRoot().bottom < pill.getBoundsInRoot().top)
        assertTrue(pill.getBoundsInRoot().bottom < compose.onNodeWithText("完成情况").getBoundsInRoot().top)
        // 实心绿
        assertColour(LightColors.primary, compose.px(pill, dx = (-60).dp, dy = (-8).dp), "周复盘的底")
        pill.performClick()
        compose.runOnIdle { assertEquals(d("2026-12-14"), reviewed) }
    }

    @Test fun `a week without due items cannot be reviewed`() {
        var reviewed: LocalDate? = null
        val s = data(period(due = 0, done = 0))
        compose.setContent {
            DailyProgressTheme {
                StatsContent(
                    uiState(StatsTab.WEEK, s).copy(aiConfigured = true, aiNotice = "还没有应做项"),
                    StatsActions(onWeeklyReview = { reviewed = it }),
                )
            }
        }
        val pill = compose.onNodeWithTag("stats-week-review").assertIsDisplayed().assertTextEquals("周复盘")
        // 那一周应做是 0：胶囊淡到四成
        assertColour(lerp(LightColors.background, LightColors.primary, 0.4f), compose.px(pill, dx = (-60).dp, dy = (-8).dp), "淡下去的周复盘")
        // 淡了也照样能点：点了由视图模型写提示
        pill.performClick()
        compose.runOnIdle { assertEquals(d("2026-12-14"), reviewed) }
        compose.onNodeWithTag("stats-ai-notice").assertIsDisplayed().assertTextEquals("还没有应做项")
    }

    @Test fun `without ai the pill configures`() {
        var configure = 0
        val s = data(period(due = 9, done = 5))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s), StatsActions(onConfigureAi = { configure++ })) } }
        compose.onNodeWithTag("stats-week-review").assertDoesNotExist()
        compose.onNodeWithTag("stats-configure-ai").assertIsDisplayed().assertTextEquals("配置 AI").performClick()
        assertEquals(1, configure)
    }

    @Test fun `the month view has no ai pill`() {
        val s = data(period(due = 9, done = 5))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.MONTH, s).copy(aiConfigured = true), StatsActions()) } }
        compose.onNodeWithTag("stats-week-review").assertDoesNotExist()
        compose.onNodeWithTag("stats-configure-ai").assertDoesNotExist()
    }
}
