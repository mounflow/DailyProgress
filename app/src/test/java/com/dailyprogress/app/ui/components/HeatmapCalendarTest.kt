package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HeatmapCell
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class HeatmapCalendarTest {
    @get:Rule val compose = createComposeRule()
    private val month = YearMonth.of(2026, 12)
    private fun cell(day: Int, due: Int, done: Int) = HeatmapCell(LocalDate.of(2026, 12, day), due, done, false)
    private fun show(cells: List<HeatmapCell>, selected: LocalDate = LocalDate.of(2026, 12, 1), today: LocalDate? = null) =
        // 像素是直接画 Compose 这一层读出来的，窗口背景不在里面，所以页面自己铺一层背景，透明的格子才读得出“透出背景”
        compose.setContent {
            DailyProgressTheme {
                Box(Modifier.background(MaterialTheme.colorScheme.background)) {
                    HeatmapCalendar(month, cells, selected, {}, Modifier.width(379.dp), today = today)
                }
            }
        }

    @Test fun `finished days wear a red flower and unfinished days a sad face`() {
        // 12 月 1 日是周二；1 到 6 号在第一行
        show(listOf(cell(1, 0, 0), cell(2, 4, 0), cell(3, 4, 1), cell(4, 4, 4), cell(5, 2, 2), HeatmapCell(LocalDate.of(2026, 12, 6), 4, 0, true)))
        assertColour(LightAppColors.calNone, compose.px(compose.onNodeWithTag("heat-2026-12-01"), dx = -15.dp), "没有应做项是素格")
        assertColour(LightAppColors.calMiss, compose.px(compose.onNodeWithTag("heat-2026-12-02"), dx = -15.dp), "没做完是浅暖底")
        assertColour(LightAppColors.calMiss, compose.px(compose.onNodeWithTag("heat-2026-12-03"), dx = -15.dp), "部分完成也是伤心表情")
        assertColour(LightAppColors.calDone, compose.px(compose.onNodeWithTag("heat-2026-12-04"), dx = -15.dp), "按期完成是浅绿底")
        assertColour(LightColors.background, compose.px(compose.onNodeWithTag("heat-2026-12-06"), dx = -15.dp), "未来的日子是透明的")
        // 有章的日子：按期完成是小红花，其他是伤心表情
        compose.onNodeWithTag("heat-flower-2026-12-04", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("heat-flower-2026-12-05", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("heat-sad-2026-12-02", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("heat-sad-2026-12-03", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithTag("heat-sad-2026-12-01", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("heat-flower-2026-12-06", useUnmergedTree = true).assertCountEquals(0)
        for (day in 1..5) assertColour(LightColors.onSurface, textColorOf(compose.onNodeWithText("$day", useUnmergedTree = true)), "$day 号的字")
        assertColour(LightAppColors.muted, textColorOf(compose.onNodeWithText("6", useUnmergedTree = true)), "6 号的字")
        // 图例
        compose.onNodeWithTag("stamp-legend", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("按期完成", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("未完成", useUnmergedTree = true).assertExists()
    }

    @Test fun `the selected day is ringed in ink with a light gap, and today in green when it is not the selected day`() {
        show(listOf(cell(2, 4, 0), cell(4, 4, 2)), selected = LocalDate.of(2026, 12, 2), today = LocalDate.of(2026, 12, 4))
        val selected = compose.onNodeWithTag("heat-2026-12-02")
        val halfW = selected.getBoundsInRoot().let { (it.right - it.left) / 2 }
        assertColour(LightColors.onSurface, compose.px(selected, dx = -(halfW - 1.dp)), "选中那天的描边")
        assertColour(LightAppColors.card, compose.px(selected, dx = -(halfW - 3.5.dp)), "描边里面的一圈白")
        assertColour(LightAppColors.calMiss, compose.px(selected, dx = -(halfW - 6.dp)), "选中那天的格子")
        val today = compose.onNodeWithTag("heat-2026-12-04")
        val half = today.getBoundsInRoot().let { (it.right - it.left) / 2 }
        assertColour(LightColors.primary, compose.px(today, dx = -(half - 1.dp)), "今天的描边")
        assertColour(LightAppColors.card, compose.px(today, dx = -(half - 3.5.dp)), "今天的描边里面的一圈白")
        compose.onNodeWithTag("heat-2026-12-04").performClick()             // 今天的照旧能点
    }
}
