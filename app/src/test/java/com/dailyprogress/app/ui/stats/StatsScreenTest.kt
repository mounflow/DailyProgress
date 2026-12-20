package com.dailyprogress.app.ui.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.*
import com.dailyprogress.app.domain.usecase.stats.DayViewData
import com.dailyprogress.app.domain.usecase.stats.PeriodViewData
import com.dailyprogress.app.domain.usecase.stats.StatsData
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class StatsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = d("2026-12-19")
    private fun dayItem(refId: Long, title: String, state: ItemState?, value: Double? = null) =
        DayItem(ItemKind.PLAN, refId, title, ValueType.COUNT, "个", 50.0, value, state)
    private fun data(isEmpty: Boolean = false): StatsData {
        val heat = (1..31).map { HeatmapCell(d("2026-12-%02d".format(it)), if (it <= 19) 1 else 0, if (it <= 19) 1 else 0, it > 19) }
        val selected = DayStats(today, 2, 1, listOf(dayItem(1, "背单词", ItemState.DONE, 50.0), dayItem(2, "阅读", ItemState.PARTIAL, 20.0)), emptyList(), listOf(UnitTotal("个", 70.0)))
        val empty = PeriodStats(d("2026-12-14"), d("2026-12-20"), 0, 0, emptyList(), 0, 0, emptyList())
        return StatsData(isEmpty, today, today, DayViewData(YearMonth.of(2026, 12), heat, selected),
            PeriodViewData(TrendUnit.WEEK, DateRange(d("2026-12-14"), d("2026-12-20")), empty, emptyList()),
            PeriodViewData(TrendUnit.MONTH, DateRange(d("2026-12-01"), d("2026-12-31")), empty, emptyList()))
    }
    private fun uiState(data: StatsData, tab: StatsTab = StatsTab.DAY, anchor: LocalDate = today) = StatsUiState(tab, today, anchor, data)

    @Test fun `the day tab shows the heatmap, the rate, totals, and items`() {
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions()) } }
        compose.onNodeWithText("2026年12月").assertIsDisplayed()
        compose.onNodeWithTag("heat-2026-12-19").assertExists()
        compose.onNodeWithText("今天 · 12月19日 周六").assertIsDisplayed()
        compose.onNodeWithText("1/2 · 50%").assertIsDisplayed()
        compose.onNodeWithText("70 个").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("完成").assertIsDisplayed()
        compose.onNodeWithText("部分完成").assertIsDisplayed()
        compose.onNodeWithText("50/50 个").assertIsDisplayed()
        compose.onNodeWithText("20/50 个").assertIsDisplayed()
    }

    @Test fun `the day overview says what the rate and the totals are`() {
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions()) } }
        compose.onNodeWithText("完成率").assertIsDisplayed()
        compose.onNodeWithText("1/2 · 50%").assertIsDisplayed()
        compose.onNodeWithText("累计").assertIsDisplayed()
        compose.onNodeWithText("70 个").assertIsDisplayed()
    }

    @Test fun `a day with nothing due says so instead of a rate`() {
        val base = data()
        val day = base.day.copy(selected = base.day.selected.copy(due = 0, done = 0, totals = emptyList()))
        val s = base.copy(day = day)
        compose.setContent { DailyProgressTheme { StatsContent(uiState(s), StatsActions()) } }
        compose.onNodeWithText("这天没有应做项").assertIsDisplayed()
        compose.onNodeWithTag("stats-rate").assertDoesNotExist()
        compose.onNodeWithText("累计").assertDoesNotExist()
    }

    @Test fun `tapping a day and a plan item calls back`() {
        var selected: LocalDate? = null
        var opened: Long? = null
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions(onSelectDate = { selected = it }, onOpenPlan = { opened = it })) } }
        compose.onNodeWithTag("heat-2026-12-15").performClick()
        assertEquals(d("2026-12-15"), selected)
        compose.onNodeWithTag("stats-item-1").performClick()
        assertEquals(1L, opened)
    }

    @Test fun `future days are not clickable`() {
        var selected: LocalDate? = null
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions(onSelectDate = { selected = it })) } }
        compose.onNodeWithTag("heat-2026-12-25").performClick()
        assertNull(selected)
    }

    @Test fun `tabs and the back-to-today button call back`() {
        var tab: StatsTab? = null
        var back = 0
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data(), anchor = d("2026-12-01")), StatsActions(onSelectTab = { tab = it }, onBackToToday = { back++ })) } }
        compose.onNodeWithContentDescription("上一个月").assertExists()        // 日视图的箭头翻月，不是翻天
        compose.onNodeWithContentDescription("下一个月").assertExists()
        compose.onNodeWithContentDescription("前一天").assertDoesNotExist()
        compose.onNodeWithContentDescription("后一天").assertDoesNotExist()
        compose.onNodeWithTag("stats-tab-week").performClick()
        assertEquals(StatsTab.WEEK, tab)
        compose.onNodeWithTag("stats-tab-month").performClick()
        assertEquals(StatsTab.MONTH, tab)
        compose.onNodeWithTag("stats-back-to-today").performClick()
        assertEquals(1, back)
    }

    @Test fun `an empty state guides to a new plan`() {
        var created = 0
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data(isEmpty = true)), StatsActions(onNewPlan = { created++ })) } }
        compose.onNodeWithText("还没有计划，先去新建一个吧。").assertIsDisplayed()
        compose.onNodeWithText("新建计划").performClick()
        assertEquals(1, created)
    }

    @Test fun `day, week, and month are a segmented control`() {
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions()) } }
        compose.onNodeWithTag("stats-tab-day").assertIsSelected()
        compose.onNodeWithTag("stats-tab-week").assertIsNotSelected()
        assertColour(LightAppColors.card, compose.px(compose.onNodeWithTag("stats-tab-day"), dy = -14.dp), "选中的“日”")
        assertColour(LightAppColors.track, compose.px(compose.onNodeWithTag("stats-tab-week"), dy = -14.dp), "没选中的“周”")
        // 月历的星期行里也有一个“日”，所以限定在标签栏那一格里找
        val dayLabel = compose.onNode(hasText("日") and hasAnyAncestor(hasTestTag("stats-tab-day")), useUnmergedTree = true)
        assertColour(LightAppColors.onTint, textColorOf(dayLabel), "选中的“日”的字")
    }

    @Test fun `the overview card puts the rate big on the left and the totals on the right`() {
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions()) } }
        val rate = compose.onNodeWithTag("stats-rate")
        assertEquals(28.sp, textLayoutOf(rate).layoutInput.style.fontSize)
        assertColour(LightColors.onSurface, textColorOf(rate), "完成率")
        val left = compose.onNodeWithText("完成率").getBoundsInRoot()
        val right = compose.onNodeWithText("累计").getBoundsInRoot()
        assertTrue("“完成率”和“累计”没有左右分开: $left / $right", right.left > left.right + 16.dp && abs((right.top - left.top).value) < 1f)
        val total = compose.onNodeWithText("70 个").getBoundsInRoot()
        assertTrue("累计量不在“累计”下面: $total / $right", total.top >= right.bottom && abs((total.left - right.left).value) < 1f)
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("完成率")), "小标签")
    }

    @Test fun `each item's state is coloured and its value sits on the right`() {
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions()) } }
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("完成", useUnmergedTree = true)), "完成")
        assertColour(LightAppColors.onAttention, textColorOf(compose.onNodeWithText("部分完成", useUnmergedTree = true)), "部分完成")
        val row = compose.onNodeWithTag("stats-item-2").getBoundsInRoot()
        val value = compose.onNodeWithText("20/50 个", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("数值没有靠右: $row / $value", (row.right - value.right).value in 11.5f..12.5f)
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("20/50 个", useUnmergedTree = true)), "数值")
    }

    @Test fun `the calendar sits in a card under a row of weekday squares`() {
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions()) } }
        val card = compose.onNodeWithTag("stats-calendar")
        val c = card.getBoundsInRoot()
        assertFalse("月历卡片左上角还是方的", Px.same(LightAppColors.card, compose.px(card, dx = -((c.right - c.left) / 2 - 0.5.dp), dy = -((c.bottom - c.top) / 2 - 0.5.dp))))
        val squares = compose.onAllNodesWithTag("heat-weekday")
        assertEquals(7, squares.fetchSemanticsNodes().size)
        assertTrue("星期格子要在月历上面", squares[0].getBoundsInRoot().bottom <= compose.onNodeWithTag("heat-2026-12-01").getBoundsInRoot().top)
        assertTrue("月历要在卡片里", compose.onNodeWithTag("heat-2026-12-31").getBoundsInRoot().bottom <= c.bottom)
    }

    @Test fun `a day with nothing due still shows the totals when something was recorded`() {
        val base = data()
        val day = base.day.copy(selected = base.day.selected.copy(due = 0, done = 0))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(base.copy(day = day)), StatsActions()) } }
        compose.onNodeWithTag("stats-no-due").assertIsDisplayed()
        compose.onNodeWithTag("stats-rate").assertDoesNotExist()
        compose.onNodeWithText("累计").assertIsDisplayed()
        compose.onNodeWithText("70 个").assertIsDisplayed()
        // 累计接在“这天没有应做项”后面，中间要留出空
        val message = compose.onNodeWithTag("stats-no-due").getBoundsInRoot()
        val label = compose.onNodeWithText("累计").getBoundsInRoot()
        assertTrue("累计紧贴着上面一行: $message / $label", label.top >= message.bottom + 8.dp)
    }
}
