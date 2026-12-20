package com.dailyprogress.app.ui.plans

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.domain.usecase.plan.PlanListData
import com.dailyprogress.app.domain.usecase.plan.PlanRow
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.dailyprogress.app.ui.assertTextWhole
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanListScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun row(id: Long, title: String, summary: String = "每天 · 50 个", week: String = "本周 已记 0/3", stage: String? = null) =
        PlanRow(id, title, summary, week, stage)
    private fun state(active: List<PlanRow> = emptyList(), paused: List<PlanRow> = emptyList(), ended: List<PlanRow> = emptyList(), expanded: Boolean = false) =
        PlanListUiState(d("2026-12-19"), PlanListData(active, paused, ended), expanded)
    private fun height(n: SemanticsNodeInteraction) = n.getBoundsInRoot().let { (it.bottom - it.top).value }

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

    @Test fun `each group is a white card with a small title above it`() {
        val s = state(active = listOf(row(1, "背单词"), row(2, "阅读")), ended = listOf(row(3, "写作")))
        compose.setContent { DailyProgressTheme { PlanListContent(s, PlanListActions()) } }
        val card = compose.onNodeWithTag("plan-card-active")
        val c = card.getBoundsInRoot()
        assertFalse("卡片左上角还是方的", Px.same(LightAppColors.card, compose.px(card, dx = -((c.right - c.left) / 2 - 0.5.dp), dy = -((c.bottom - c.top) / 2 - 0.5.dp))))
        assertColour(LightAppColors.card, compose.px(card, dx = 2.dp), "卡片")
        val style = textLayoutOf(compose.onNodeWithText("进行中")).layoutInput.style
        assertEquals(15.sp, style.fontSize); assertEquals(FontWeight.W700, style.fontWeight)
        assertTrue("小标题要在卡片上面", compose.onNodeWithText("进行中").getBoundsInRoot().bottom <= c.top)
        // 两个计划在同一张卡片里，行间只有 3dp
        val first = compose.onNodeWithTag("plan-row-1").getBoundsInRoot()
        val second = compose.onNodeWithTag("plan-row-2").getBoundsInRoot()
        assertTrue("两行之间空得太多: $first / $second", (second.top - first.bottom).value in 0f..6f)
        compose.onNodeWithTag("plan-card-ended").assertDoesNotExist()          // 已结束的那组收着，只有标题
    }

    @Test fun `a plan with a stage goal shows a green tag after its schedule, and the week's progress on the right`() {
        val s = state(active = listOf(row(7, "背单词", stage = "阶段 45%")))
        compose.setContent { DailyProgressTheme { PlanListContent(s, PlanListActions()) } }
        val row = compose.onNodeWithTag("plan-row-7").getBoundsInRoot()
        val title = compose.onNodeWithText("背单词", useUnmergedTree = true).getBoundsInRoot()
        val schedule = compose.onNodeWithText("每天 · 50 个", useUnmergedTree = true).getBoundsInRoot()
        val tag = compose.onNodeWithText("阶段 45%", useUnmergedTree = true).getBoundsInRoot()
        val week = compose.onNodeWithText("本周 已记 0/3", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("排期不在名字下面", schedule.top >= title.bottom - 1.dp)
        assertTrue("小标签不在排期右边: $schedule / $tag", tag.left >= schedule.right && abs((tag.midY - schedule.midY).value) < 3f)
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("阶段 45%", useUnmergedTree = true)), "小标签的字")
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("每天 · 50 个", useUnmergedTree = true)), "排期")
        assertTrue("本周进度没有靠右: $row / $week", (row.right - week.right).value in 11.5f..12.5f)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text and a long schedule the stage tag stays whole`() {
        val density = compose.density.density
        val s = state(active = listOf(row(7, "背单词", summary = "每周一三五 · 30 分钟", stage = "阶段 45%")))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                DailyProgressTheme { PlanListContent(s, PlanListActions()) }
            }
        }
        compose.onNodeWithText("阶段 45%", useUnmergedTree = true).assertIsDisplayed()
        assertTextWhole(compose.onNodeWithText("阶段 45%", useUnmergedTree = true))
        // 排期让位：在标签左边结束
        val schedule = compose.onNodeWithText("每周一三五 · 30 分钟", useUnmergedTree = true).getBoundsInRoot()
        val tag = compose.onNodeWithText("阶段 45%", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("排期压到了小标签上: $schedule / $tag", tag.left >= schedule.right - 1.dp)
    }

    @Test fun `the new button is a green pill that calls back`() {
        var created = 0
        compose.setContent { DailyProgressTheme { PlanListContent(state(), PlanListActions(onNewPlan = { created++ })) } }
        val fab = compose.onNodeWithTag("plan-new")
        assertEquals(56f, height(fab), 0.01f)
        assertColour(LightColors.primary, compose.px(fab, dy = 20.dp), "悬浮按钮")
        assertColour(LightColors.onPrimary, textColorOf(compose.onNodeWithText("新建", useUnmergedTree = true)), "悬浮按钮的字")
        fab.performClick()
        assertEquals(1, created)
    }
}
