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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertTextWhole
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.midX
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.Dimens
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
        PlanDetailUiState(data = data(status), loaded = true, confirm = confirm, sheet = null, message = null, deleted = false, today = d("2026-12-19"))

    @Test fun `an active plan shows the overview, totals, trend, and all actions`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("每天 · 50 个").assertIsDisplayed()
        compose.onNodeWithText("数量 · 每次 50 个").assertIsDisplayed()
        compose.onNodeWithText("本周 已记 1/6").assertIsDisplayed()
        compose.onNodeWithText("最近 12 周").assertIsDisplayed()
        compose.onNodeWithText("累计完成").assertIsDisplayed()        // 小卡片：标签和数字是两个节点
        compose.onNodeWithText("1 次").assertIsDisplayed()
        compose.onNodeWithText("累计").assertIsDisplayed()
        compose.onNodeWithText("50 个").assertIsDisplayed()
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
        // 页面上操作里的“删除”也是这两个字：找对话框里确认按钮上的那一个
        assertColour(LightColors.error, textColorOf(compose.onNode(hasText("删除") and hasAnyAncestor(hasTestTag("confirm-ok")), useUnmergedTree = true)), "删除按钮的字")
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

    @Test
    @Config(qualifiers = "w393dp-h873dp-xxhdpi")
    fun `a duration total keeps its whole text in the small tile`() {
        // 时长计划每天 30 分钟，记了 3 天：累计是“1 小时 30 分钟”，在小卡片里一行放不下
        val h = history(
            d("2026-12-01") to config(valueType = ValueType.DURATION, unit = "分钟", targetValue = 30.0, status = PlanStatus.ACTIVE),
            title = "阅读", logs = logs(1, d("2026-12-15") to 30.0),
        )
        val s = state().copy(data = data(PlanStatus.ACTIVE).copy(
            plan = h.plan, history = h, scheduleSummary = "每天 · 30 分钟", targetSummary = "时长 · 每次 30 分钟", totalDone = 3, totalValue = 90.0,
        ))
        compose.setContent { DailyProgressTheme { PlanDetailContent(s, PlanDetailActions()) } }
        compose.onNodeWithTag("detail-total-value").performScrollTo()
        val value = compose.onNodeWithText("1 小时 30 分钟", useUnmergedTree = true)
        assertTextWhole(value)
        assertTrue("两行放不下这个累计", textLayoutOf(value).lineCount <= 2)
        // 一张卡片里的字折成两行时，旁边那张跟着一样高
        val done = compose.onNodeWithTag("detail-total-done").getBoundsInRoot()
        val total = compose.onNodeWithTag("detail-total-value").getBoundsInRoot()
        assertEquals("两张小卡片不一样高: $done / $total", (done.bottom - done.top).value, (total.bottom - total.top).value, 0.5f)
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

    private val actionButtons = listOf("detail-edit" to "编辑", "detail-pause" to "暂停", "detail-end" to "结束", "detail-delete" to "删除")

    /** 四个操作按钮排成 rows 行；每个不窄于 68dp、字不被截断；同一行里不重叠 */
    private fun assertActionsInRows(rows: Int) {
        actionButtons.forEach { (tag, _) -> compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed() }
        val bounds = actionButtons.map { (tag, _) -> compose.onNodeWithTag(tag).getBoundsInRoot() }
        assertEquals("按钮排成的行数不对", rows, bounds.map { it.top }.toSet().size)
        actionButtons.zip(bounds).forEach { (pair, b) ->
            val (tag, label) = pair
            assertTrue("$tag 太窄: $b", (b.right - b.left) >= 68.dp)
            assertEquals("$tag 的字折行了", 1, textLayoutOf(compose.onNodeWithText(label, useUnmergedTree = true)).lineCount)
            assertTextWhole(compose.onNodeWithText(label, useUnmergedTree = true))
        }
        bounds.zipWithNext().forEach { (a, b) -> if (a.top == b.top) assertTrue("按钮叠在一起: $a / $b", a.right + 8.dp <= b.left) }
    }

    @Test fun `the info card labels the schedule and how the plan is recorded, with this week on its own line`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        val card = compose.onNodeWithTag("detail-info")
        val c = card.getBoundsInRoot()
        assertFalse("信息卡片左上角还是方的", Px.same(LightAppColors.card, compose.px(card, dx = -((c.right - c.left) / 2 - 0.5.dp), dy = -((c.bottom - c.top) / 2 - 0.5.dp))))
        for ((label, value) in listOf("排期" to "每天 · 50 个", "记录方式" to "数量 · 每次 50 个")) {
            val l = compose.onNodeWithText(label).getBoundsInRoot()
            val v = compose.onNodeWithText(value).getBoundsInRoot()
            assertEquals(12.sp, textLayoutOf(compose.onNodeWithText(label)).layoutInput.style.fontSize)
            assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText(label)), label)
            assertTrue("“$value”不在“$label”右边: $l / $v", v.left >= l.right && abs((v.midY - l.midY).value) < 3f)
        }
        val week = compose.onNodeWithText("本周 已记 1/6")
        assertEquals(FontWeight.W700, textLayoutOf(week).layoutInput.style.fontWeight)
        val w = week.getBoundsInRoot()
        assertTrue("“本周 已记 1/6”没有靠右: $w / $c", abs((c.right - w.right).value - Dimens.cardPadding.value) < 0.5f)
    }

    @Test fun `the totals are two small tiles side by side`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        val done = compose.onNodeWithTag("detail-total-done").getBoundsInRoot()
        val value = compose.onNodeWithTag("detail-total-value").getBoundsInRoot()
        assertTrue("两个小卡片没有并排: $done / $value", abs((done.top - value.top).value) < 0.01f && done.right < value.left)
        assertEquals(28.sp, textLayoutOf(compose.onNodeWithText("1 次")).layoutInput.style.fontSize)
    }

    @Test fun `without a total value there is one tile as wide as the page`() {
        val s = state().copy(data = data(PlanStatus.ACTIVE).copy(totalValue = null))
        compose.setContent { DailyProgressTheme { PlanDetailContent(s, PlanDetailActions()) } }
        compose.onNodeWithTag("detail-total-value").assertDoesNotExist()
        compose.onNodeWithText("累计 50 个").assertDoesNotExist()
        assertEquals(379f, compose.onNodeWithTag("detail-total-done").getBoundsInRoot().let { (it.right - it.left).value }, 0.01f)
    }

    @Test fun `the history and the trend each sit in a card with their title inside`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        for ((tag, title) in listOf("detail-history" to "最近三个月的记录", "detail-trend" to "最近 12 周")) {
            val card = compose.onNodeWithTag(tag)
            val c = card.getBoundsInRoot()
            assertFalse("$tag 左上角还是方的", Px.same(LightAppColors.card, compose.px(card, dx = -((c.right - c.left) / 2 - 0.5.dp), dy = -((c.bottom - c.top) / 2 - 0.5.dp))))
            // 离左边 4dp、离上边 14dp：在 22dp 的圆角里面，又在左边的留白里
            assertColour(LightAppColors.card, compose.px(card, dx = 4.dp, dy = -((c.bottom - c.top) / 2 - 14.dp)), tag)
            val t = compose.onNodeWithText(title).getBoundsInRoot()
            assertTrue("标题不在卡片里靠上的位置: $t / $c", t.left >= c.left && t.right <= c.right && t.top >= c.top && (t.top - c.top).value <= Dimens.cardPadding.value + 0.5f)
            assertEquals(15.sp, textLayoutOf(compose.onNodeWithText(title)).layoutInput.style.fontSize)
        }
        assertTrue("热力图不在标题下面", compose.onNodeWithTag("history-heatmap").getBoundsInRoot().top >= compose.onNodeWithText("最近三个月的记录").getBoundsInRoot().bottom)
    }

    @Test
    @Config(qualifiers = "w320dp-h891dp-xxhdpi")
    fun `on a 320dp screen the four actions fall back to two rows`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        assertActionsInRows(2)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text the four actions fall back to two rows`() {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) }
            }
        }
        assertActionsInRows(2)
    }

    @Test fun `a failure shows in a red strip with a button to dismiss it`() {
        var dismissed = 0
        val s = state().copy(message = "保存失败，请重试")
        compose.setContent { DailyProgressTheme { PlanDetailContent(s, PlanDetailActions(onMessageShown = { dismissed++ })) } }
        val strip = compose.onNodeWithTag("detail-notice")
        val b = strip.getBoundsInRoot()
        assertFalse("提示条左上角还是方的", Px.same(LightAppColors.notice, compose.px(strip, dx = -((b.right - b.left) / 2 - 0.5.dp), dy = -((b.bottom - b.top) / 2 - 0.5.dp))))
        assertColour(LightAppColors.notice, compose.px(strip, dy = 12.dp), "提示条")
        assertColour(LightColors.error, textColorOf(compose.onNodeWithText("保存失败，请重试")), "提示条的字")
        compose.onNodeWithText("知道了").performClick()
        assertEquals(1, dismissed)
    }

    @Test fun `a missing plan says so in the middle of the page`() {
        val s = PlanDetailUiState(data = null, loaded = true, confirm = null, sheet = null, message = null, deleted = false, today = d("2026-12-19"))
        compose.setContent { DailyProgressTheme { PlanDetailContent(s, PlanDetailActions()) } }
        val page = compose.onNodeWithTag("page-plan-detail").getBoundsInRoot()
        assertTrue("“计划不存在”没有居中", abs((compose.onNodeWithText("计划不存在").getBoundsInRoot().midX - page.midX).value) < 1f)
    }

    @Test fun `today on the heatmap comes from the page, so the ring lands on the right day`() {
        val s = state().copy(today = d("2026-12-15"))
        compose.setContent { DailyProgressTheme { PlanDetailContent(s, PlanDetailActions()) } }
        val ring = compose.onNodeWithTag("history-today").getUnclippedBoundsInRoot()
        val cell = compose.onNodeWithTag("history-cell-2026-12-15").getUnclippedBoundsInRoot()
        assertTrue("圈没有落在今天那一格上: $ring / $cell", ring.left <= cell.left && ring.right >= cell.right)
        assertEquals(1, compose.onAllNodesWithTag("history-today").fetchSemanticsNodes().size)
        compose.onNodeWithText("最近三个月的记录").assertIsDisplayed()
    }
}
