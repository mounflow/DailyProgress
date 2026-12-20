package com.dailyprogress.app.ui.plans

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.usecase.plan.PlanListData
import com.dailyprogress.app.domain.usecase.plan.PlanRow
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanListScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun row(id: Long, title: String, summary: String = "每天 · 50 个", week: String = "本周 已记 0/3", stage: String? = null) =
        PlanRow(id, title, summary, week, stage)
    private fun state(active: List<PlanRow> = emptyList(), paused: List<PlanRow> = emptyList(), ended: List<PlanRow> = emptyList(), expanded: Boolean = false) =
        PlanListUiState(d("2026-12-19"), PlanListData(active, paused, ended), expanded)

    @Test fun `plans are grouped into active, paused, and a collapsed ended section`() {
        val s = state(
            active = listOf(row(1, "背单词", stage = "阶段 45%")),
            paused = listOf(row(2, "跑步", summary = "每周一三五", week = "本周不计入")),
            ended = listOf(row(3, "阅读", summary = "每天 · 30 分钟", week = "本周不计入")),
        )
        var toggled = 0
        compose.setContent { DailyProgressTheme { PlanListContent(s, PlanListActions(onToggleEnded = { toggled++ })) } }
        compose.onNodeWithText("进行中").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("阶段 45%").assertIsDisplayed()
        compose.onNodeWithText("已暂停").assertIsDisplayed()
        compose.onNodeWithText("跑步").assertIsDisplayed()
        compose.onNodeWithText("已结束 (1)").assertIsDisplayed()
        compose.onNodeWithText("阅读").assertDoesNotExist()
        compose.onNodeWithTag("ended-header").performClick()
        assertEquals(1, toggled)
    }

    @Test fun `the expanded ended section shows its rows`() {
        val s = state(ended = listOf(row(3, "阅读", summary = "每天 · 30 分钟", week = "本周不计入")), expanded = true)
        compose.setContent { DailyProgressTheme { PlanListContent(s, PlanListActions()) } }
        compose.onNodeWithText("阅读").assertIsDisplayed()
        compose.onNodeWithText("本周不计入").assertIsDisplayed()
    }

    @Test fun `clicking a plan row and the new button calls back`() {
        var opened: Long? = null
        var created = 0
        compose.setContent { DailyProgressTheme { PlanListContent(state(active = listOf(row(7, "背单词"))), PlanListActions(onOpenPlan = { opened = it }, onNewPlan = { created++ })) } }
        compose.onNodeWithTag("plan-row-7").performClick()
        assertEquals(7L, opened)
        compose.onNodeWithTag("plan-new").performClick()
        assertEquals(1, created)
    }

    @Test fun `an empty list shows the empty state`() {
        var created = 0
        compose.setContent { DailyProgressTheme { PlanListContent(state(), PlanListActions(onNewPlan = { created++ })) } }
        compose.onNodeWithText("还没有计划。新建一个，从今天开始。").assertIsDisplayed()
        compose.onNodeWithText("新建计划").performClick()
        assertEquals(1, created)
    }
}
