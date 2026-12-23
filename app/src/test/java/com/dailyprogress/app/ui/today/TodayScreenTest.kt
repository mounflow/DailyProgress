package com.dailyprogress.app.ui.today

import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.model.PlanStatus
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import com.dailyprogress.app.domain.stats.ItemKind
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.components.ValueSheetContent
import com.dailyprogress.app.ui.components.ValueSheetState
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayScreenTest {
    @get:Rule val compose = createComposeRule()

    private val day = d("2026-12-19")
    private fun item(title: String, state: ItemState?, subtitle: String = "", refId: Long = 1) =
        TodayItem(ItemKind.PLAN, refId, title, subtitle, state, state == ItemState.DONE || state == ItemState.PARTIAL, null)
    private fun state(items: List<TodayItem>, weekly: List<WeeklyItem> = emptyList(), isFuture: Boolean = false) =
        TodayUiState(date = day, today = day, dayTitle = "今天 · 12月19日 周六", isToday = true, isFuture = isFuture,
            summary = if (items.isEmpty() && weekly.isEmpty()) "" else "1/2 已完成", items = items, weeklyGoals = weekly,
            sheet = null, taskForm = null, undoTask = null)

    @Test fun `items and weekly goals are shown with their states`() {
        val s = state(listOf(item("背单词", ItemState.PARTIAL, "30/50 个"), item("早起", ItemState.DONE, refId = 2)),
            listOf(WeeklyItem(3, "健身", "本周 2/3", "今天已记", ItemState.DONE, doneThisWeek = 2, quota = 3)))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        compose.onNodeWithText("今天").assertIsDisplayed()
        compose.onNodeWithText("12月19日 周六").assertIsDisplayed()
        compose.onNodeWithText("1/2 已完成").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("30/50 个").assertIsDisplayed()
        compose.onNodeWithText("本周目标").assertIsDisplayed()
        compose.onNodeWithText("本周").assertIsDisplayed()
        compose.onNodeWithText("2/3").assertIsDisplayed()
        compose.onNodeWithText("今天已记").assertIsDisplayed()
    }

    @Test fun `clicking an item and a weekly goal calls back`() {
        var clicked: TodayItem? = null
        var weekly: WeeklyItem? = null
        var weeklyClicks = 0
        val s = state(listOf(item("早起", ItemState.MISSED)), listOf(WeeklyItem(3, "健身", "本周 0/3", null, null)))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions(onItemClick = { clicked = it }, onWeeklyClick = { weekly = it; weeklyClicks++ })) } }
        compose.onNodeWithTag("check-plan-1").performClick()
        assertEquals("早起", clicked?.title)
        compose.onNodeWithTag("check-weekly-3").performClick()
        assertEquals("健身", weekly?.title)
        // 和当日清单的行一样：点这一行的名字也算记，能点什么不因为改版而变
        compose.onNodeWithText("健身").performClick()
        assertEquals("点圆圈、点名字各算一次", 2, weeklyClicks)
        compose.onNodeWithTag("undo-bar").assertDoesNotExist()
    }

    @Test fun `an empty day shows the empty state and the new plan button`() {
        var newPlan = 0
        compose.setContent { DailyProgressTheme { TodayContent(state(emptyList()), TodayActions(onNewPlan = { newPlan++ })) } }
        compose.onNodeWithText("这一天没有要做的事。").assertIsDisplayed()
        compose.onNodeWithText("新建计划").performClick()
        assertEquals(1, newPlan)
    }

    @Test fun `a future day disables the check circles`() {
        compose.setContent { DailyProgressTheme { TodayContent(state(listOf(item("背单词", null)), isFuture = true), TodayActions()) } }
        compose.onNodeWithTag("check-plan-1").assertIsNotEnabled()
    }

    @Test fun `the undo bar shows the deleted task and calls back`() {
        var undone = 0
        val s = state(emptyList()).copy(undoTask = com.dailyprogress.app.domain.model.Task(5, "取快递", day, null, day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), 0))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions(onUndoDelete = { undone++ })) } }
        compose.onNodeWithText("已删除“取快递”").assertIsDisplayed()
        compose.onNodeWithTag("undo-button").performClick()
        assertEquals(1, undone)
    }

    @Test fun `the value sheet shows the input, the error, and the buttons`() {
        var saved = 0; var filled = 0; var cleared = 0
        val sheet = ValueSheetState(1, day, "背单词", ValueType.COUNT, "个", 50.0, hasRecord = true, input = "0", error = "数值要大于 0")
        compose.setContent { DailyProgressTheme { ValueSheetContent(sheet, onInput = {}, onSave = { saved++ }, onQuick = {}, onFillTarget = { filled++ }, onClear = { cleared++ }) } }
        compose.onNodeWithTag("value-input").assertIsDisplayed()
        compose.onNodeWithText("数值要大于 0").assertIsDisplayed()
        compose.onNodeWithTag("value-fill").performClick()
        compose.onNodeWithTag("value-clear").performClick()
        compose.onNodeWithTag("value-save").performClick()
        assertEquals(1, filled); assertEquals(1, cleared); assertEquals(1, saved)
    }

    @Test fun `a duration sheet has the four quick buttons and no fill button without a target`() {
        val quick = mutableListOf<Double>()
        val sheet = ValueSheetState(2, day, "阅读", ValueType.DURATION, "分钟", target = null, hasRecord = false, input = "", error = null)
        compose.setContent { DailyProgressTheme { ValueSheetContent(sheet, onInput = {}, onSave = {}, onQuick = { quick += it }, onFillTarget = {}, onClear = {}) } }
        for (m in listOf(15, 30, 45, 60)) compose.onNodeWithTag("value-quick-$m").performClick()
        assertEquals(listOf(15.0, 30.0, 45.0, 60.0), quick)
        compose.onNodeWithTag("value-fill").assertDoesNotExist()
        compose.onNodeWithTag("value-clear").assertDoesNotExist()
    }

    @Test fun `another day shows the date and the weekday`() {
        val s = state(emptyList()).copy(date = day.minusDays(1), dayTitle = "12月18日 周五", isToday = false)
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        compose.onNodeWithText("12月18日").assertIsDisplayed()
        compose.onNodeWithText("周五").assertIsDisplayed()
        compose.onNodeWithTag("back-to-today").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `on a narrow screen the date line stays whole and clear of the buttons`() {
        val s = state(emptyList()).copy(dayTitle = "今天 · 12月20日 周日")
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        val date = compose.onNodeWithText("12月20日 周日")
        assertTrue("日期被截断", fitsOnOneLine(compose.onNode(hasText("12月20日 周日"), useUnmergedTree = true)))
        assertTrue("日期压到了右边的按钮", date.getBoundsInRoot().right <= compose.onNodeWithContentDescription("设置").getBoundsInRoot().left)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `the four quick buttons stay readable on a narrow screen`() {
        val sheet = ValueSheetState(2, day, "Read", ValueType.DURATION, "分钟", target = null, hasRecord = false, input = "", error = null)
        compose.setContent { DailyProgressTheme { ValueSheetContent(sheet, onInput = {}, onSave = {}, onQuick = {}, onFillTarget = {}, onClear = {}) } }
        val minWidth = 64.dp
        val tops = mutableSetOf<Dp>()
        for (m in listOf(15, 30, 45, 60)) {
            val b = compose.onNodeWithTag("value-quick-$m").getBoundsInRoot()
            assertTrue("$m 分钟按钮太窄: ${b.right - b.left}", b.right - b.left >= minWidth - 0.5.dp)
            assertTrue("$m 分钟按钮的文字被截断", fitsOnOneLine(compose.onNode(hasText("$m 分钟"), useUnmergedTree = true)))
            tops += b.top
        }
        assertEquals("四个快捷按钮应当在同一行", 1, tops.size)
    }

    @Test fun `the arrows sit beside the date and each has a 48dp touch area`() {
        compose.setContent { DailyProgressTheme { TodayContent(state(emptyList()), TodayActions()) } }
        val date = compose.onNodeWithText("12月19日 周六").getBoundsInRoot()
        val prev = compose.onNodeWithContentDescription("前一天").getBoundsInRoot()
        val next = compose.onNodeWithContentDescription("后一天").getBoundsInRoot()
        // 图标 16dp、离日期 4dp；触摸区 48dp 居中在图标上，所以两边各伸进日期 12dp
        assertEquals(12f, (prev.right - date.left).value, 0.5f)
        assertEquals(12f, (date.right - next.left).value, 0.5f)
        for (arrow in listOf(prev, next)) assertTrue("触摸区不到 48dp: $arrow", arrow.right - arrow.left >= 48.dp - 0.5.dp && arrow.bottom - arrow.top >= 48.dp - 0.5.dp)
    }

    @Test fun `long pressing a task offers edit and delete without toggling it`() {
        val task = TodayItem(ItemKind.TASK, 7, "取快递", "", ItemState.MISSED, false, null)
        var clicked = 0
        var deleted: TodayItem? = null
        var edited: TodayItem? = null
        compose.setContent {
            DailyProgressTheme {
                TodayContent(state(listOf(task)), TodayActions(onItemClick = { clicked++ }, onDeleteTask = { deleted = it }, onEditTask = { edited = it }))
            }
        }
        compose.onNodeWithText("取快递").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("task-menu-edit").assertIsDisplayed()
        compose.onNodeWithTag("task-menu-delete").performClick()
        assertEquals("取快递", deleted?.title)
        compose.onNodeWithText("取快递").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("task-menu-edit").performClick()
        assertEquals("取快递", edited?.title)
        assertEquals("长按不能当成点击", 0, clicked)
    }

    @Test fun `the task dialog shows the title, the error, and passes input and save back`() {
        var saved = 0
        var typed = ""
        compose.setContent { DailyProgressTheme { TaskDialog(TaskFormState(null, "", day, "任务标题不能为空"), onTitleChange = { typed = it }, onDateChange = {}, onSave = { saved++ }, onDismiss = {}) } }
        compose.onNodeWithText("添加临时任务").assertIsDisplayed()
        compose.onNodeWithText("任务标题不能为空").assertIsDisplayed()
        compose.onNodeWithTag("task-title").performTextInput("买牛奶")
        assertEquals("买牛奶", typed)
        compose.onNodeWithTag("task-save").performClick()
        assertEquals(1, saved)
    }

    private val goal = StageGoal(1, "俯卧撑", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
    private fun goalState(goals: List<StageGoal>, date: java.time.LocalDate = day) = TodayUiState(
        date = date, today = day, dayTitle = "今天 · 12月19日 周六", isToday = date == day, isFuture = false,
        summary = "", items = emptyList(), weeklyGoals = emptyList(), sheet = null, taskForm = null, undoTask = null, stageGoals = goals,
    )
    private fun width(node: SemanticsNodeInteraction) = node.getBoundsInRoot().let { it.right - it.left }.value

    private fun halfWidth(n: SemanticsNodeInteraction) = n.getBoundsInRoot().let { (it.right - it.left) / 2 }

    @Test fun `the arrows can be tapped well outside their little icons`() {
        var prev = 0
        var next = 0
        compose.setContent { DailyProgressTheme { TodayContent(state(emptyList()), TodayActions(onPreviousDay = { prev++ }, onNextDay = { next++ })) } }
        // 图标只占中间 16dp；点在触摸区靠外的位置
        compose.onNodeWithContentDescription("前一天").performTouchInput { click(Offset(6.dp.toPx(), centerY)) }
        compose.onNodeWithContentDescription("后一天").performTouchInput { click(Offset(width - 6.dp.toPx(), centerY)) }
        compose.waitForIdle()
        assertEquals(1, prev)
        assertEquals(1, next)
    }

    @Test fun `a finished item fades, and what is still open today is picked out in warm colour`() {
        val s = state(listOf(item("背单词", ItemState.DONE, "50/50 个"), item("跑步", ItemState.MISSED, refId = 2), item("阅读", ItemState.PARTIAL, "20/50 个", refId = 3)))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        val done = compose.onNodeWithTag("item-plan-1")
        val missed = compose.onNodeWithTag("item-plan-2")
        val partial = compose.onNodeWithTag("item-plan-3")
        val edge = 6.dp                                       // 行的左边缘往里一点：圆圈和字都在它右边
        assertColour(LightAppColors.rowDone, compose.px(done, dx = -(halfWidth(done) - edge)), "做完的行")
        assertColour(LightAppColors.attention, compose.px(missed, dx = -(halfWidth(missed) - edge)), "今天没做的行")
        assertColour(LightAppColors.attention, compose.px(partial, dx = -(halfWidth(partial) - edge)), "今天没做完的行")
        val faded = compose.onNodeWithText("背单词", useUnmergedTree = true)
        assertColour(LightColors.onSurfaceVariant, textColorOf(faded), "做完的名字")
        assertEquals(FontWeight.W500, textLayoutOf(faded).layoutInput.style.fontWeight)
        assertColour(LightColors.onSurface, textColorOf(compose.onNodeWithText("跑步", useUnmergedTree = true)), "没做完的名字")
        assertColour(LightAppColors.onAttention, textColorOf(compose.onNodeWithText("20/50 个", useUnmergedTree = true)), "没做完的数值")
    }

    @Test fun `on other days nothing is picked out in warm colour`() {
        val s = state(listOf(item("跑步", ItemState.MISSED))).copy(date = day.minusDays(1), dayTitle = "12月18日 周五", isToday = false)
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        val row = compose.onNodeWithTag("item-plan-1")
        assertColour(LightAppColors.card, compose.px(row, dx = -(halfWidth(row) - 6.dp)), "过去那天的行")
    }

    @Test fun `a very long name is cut short while its value stays whole`() {
        val long = "每天坚持背单词积累词汇量争取通过考试的一个很长很长的计划名称"
        compose.setContent { DailyProgressTheme { TodayContent(state(listOf(item(long, ItemState.PARTIAL, "30/50 个"))), TodayActions()) } }
        val name = textLayoutOf(compose.onNodeWithText(long, useUnmergedTree = true))
        assertEquals(1, name.lineCount)
        assertTrue(name.isLineEllipsized(0))
        assertTrue(fitsOnOneLine(compose.onNode(hasText("30/50 个"), useUnmergedTree = true)))
    }

    @Test fun `the list header carries a ring with the share of items done`() {
        val s = state(listOf(item("背单词", ItemState.DONE), item("跑步", ItemState.MISSED, refId = 2))).copy(done = 1, due = 2)
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        compose.onNodeWithText("1/2 已完成").assertIsDisplayed()
        compose.onNodeWithText("50%").assertIsDisplayed()
        compose.onNodeWithTag("today-ring").assertContentDescriptionEquals("完成 50%")
    }

    @Test fun `there is no ring or header when nothing is due`() {
        compose.setContent { DailyProgressTheme { TodayContent(state(emptyList()), TodayActions()) } }
        compose.onNodeWithTag("today-ring").assertDoesNotExist()
        compose.onNodeWithText("1/2 已完成").assertDoesNotExist()
    }

    @Test fun `weekly goals show this week's count on the right and today's record under the name`() {
        val weekly = listOf(
            WeeklyItem(3, "健身", "本周 1/3", "今天 20 分钟", ItemState.PARTIAL, doneThisWeek = 1, quota = 3),
            WeeklyItem(4, "写作", "本周 2/2 · 已达成", "今天已记", ItemState.DONE, doneThisWeek = 2, quota = 2),
        )
        compose.setContent { DailyProgressTheme { TodayContent(state(emptyList(), weekly), TodayActions()) } }
        compose.onNodeWithText("本周目标").assertIsDisplayed()
        compose.onNodeWithText("本周").assertIsDisplayed()
        compose.onNodeWithText("1/3").assertIsDisplayed()
        compose.onNodeWithText("今天 20 分钟").assertIsDisplayed()
        compose.onNodeWithText("本周 · 已达成").assertIsDisplayed()
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("2/2", useUnmergedTree = true)), "已达成的数")
        assertColour(LightColors.primary, textColorOf(compose.onNodeWithText("今天 20 分钟", useUnmergedTree = true)), "今天的小字")
        val title = compose.onNodeWithText("本周目标").getBoundsInRoot()
        assertTrue("小标题要在那一组行的上面", title.bottom <= compose.onNodeWithTag("item-weekly-3").getBoundsInRoot().top)
    }

    @Test fun `the undo bar takes its own row under the list and covers nothing`() {
        // 清单长到要滚动：滚到最后一行，它必须完整地停在撤销条上面（撤销条要是叠在清单上的浮层，这里就会红）
        val items = (1..30).map { item("事项 $it", ItemState.MISSED, refId = it.toLong()) }
        val s = state(items).copy(undoTask = com.dailyprogress.app.domain.model.Task(5, "取快递", day, null, day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), 0))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        compose.onNodeWithText("事项 30").performScrollTo().assertIsDisplayed()
        val last = compose.onNodeWithText("事项 30").getBoundsInRoot()
        val bar = compose.onNodeWithTag("undo-bar").getBoundsInRoot()
        assertTrue("撤销条盖住了最后一行: $bar / $last", bar.top >= last.bottom)
        assertColour(LightColors.inverseSurface, compose.px(compose.onNodeWithTag("undo-bar"), dx = 8.dp), "撤销条")
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-xxhdpi")
    fun `on a short screen the goal cards scroll away with the list and nothing is hidden`() {
        val items = (1..30).map { item("事项 $it", ItemState.MISSED, refId = it.toLong()) }
        val s = goalState(listOf(goal)).copy(items = items, summary = "0/30 已完成")
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        val before = compose.onNodeWithTag("stage-goal-row").getBoundsInRoot()
        compose.onNodeWithText("事项 30").performScrollTo().assertIsDisplayed()
        val after = compose.onNodeWithTag("stage-goal-row").getBoundsInRoot()
        assertTrue("目标卡片没有跟着清单滚动: $before -> $after", after.bottom <= before.bottom - 100.dp)
        assertTrue("最后一行被页面底边挡住了", compose.onNodeWithText("事项 30").getBoundsInRoot().bottom <= compose.onNodeWithTag("today-body").getBoundsInRoot().bottom)
    }

    @Test fun `stage goals sit above the list, and only when looking at today`() {
        compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal)), TodayActions()) } }
        compose.onNodeWithText("阶段目标").assertIsDisplayed()             // 卡片里的那一个（外面那行标题去掉了）
        compose.onNodeWithText("2350 / 10000 个").assertIsDisplayed()
        compose.onNodeWithTag("stage-goal-row").assertIsDisplayed()
        // 清单为空：空状态在目标行下面
        val empty = compose.onNodeWithText("这一天没有要做的事。").getBoundsInRoot()
        assertTrue(compose.onNodeWithTag("stage-goal-row").getBoundsInRoot().bottom <= empty.top)
        // 只有一张卡片时占满宽度，左右各留 16dp
        assertEquals(379f, width(compose.onNodeWithTag("stage-card")), 1f)      // 411 − 16×2
    }

    @Test fun `other days have no goal row`() {
        compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal), date = day.minusDays(1)), TodayActions()) } }
        compose.onNodeWithTag("stage-goal-row").assertDoesNotExist()
        compose.onNodeWithText("2350 / 10000 个").assertDoesNotExist()
    }

    @Test fun `with no stage goals the page looks as before`() {
        compose.setContent { DailyProgressTheme { TodayContent(goalState(emptyList()), TodayActions()) } }
        compose.onNodeWithText("阶段目标").assertDoesNotExist()
    }

    @Test fun `several cards each leave the next one peeking`() {
        val second = goal.copy(planId = 2, title = "背单词", done = 5000.0)
        compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal, second)), TodayActions()) } }
        val cards = compose.onAllNodesWithTag("stage-card")
        assertEquals(2, cards.fetchSemanticsNodes().size)
        assertEquals(323f, width(cards[0]), 1f)                                // 411 − 16×2 − 56
        // 第二张在屏幕外，getBoundsInRoot 只量到露出来的 60dp（411 − 16 − 323 − 12）
        assertEquals(60f, width(cards[1]), 1f)
        compose.onNodeWithText("5000 / 10000 个").assertIsDisplayed()
        cards[1].performScrollTo()                                            // 整排能横向滑动
        assertEquals(323f, width(cards[1]), 1f)
        compose.onNodeWithText("背单词").assertIsDisplayed()
    }

    @Test fun `tapping a goal card opens that goal`() {
        val opened = mutableListOf<Long>()
        val second = goal.copy(planId = 2, title = "背单词")
        compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal, second)), TodayActions(onOpenGoal = { opened += it })) } }
        // 两张卡片各有一个箭头；第二张在屏幕外，只露出左边一角
        val chevrons = compose.onAllNodesWithContentDescription("查看整个目标期的记录")
        assertEquals(2, chevrons.fetchSemanticsNodes().size)
        chevrons[0].assertIsDisplayed()
        compose.onAllNodesWithTag("stage-card")[0].performClick()
        assertEquals(listOf(1L), opened)
        compose.onAllNodesWithTag("stage-card")[1].performClick()
        assertEquals(listOf(1L, 2L), opened)
    }

    @Test fun `the goal row stays put while the list scrolls`() {
        val items = (1..30).map { item("事项 $it", ItemState.MISSED, refId = it.toLong()) }
        val s = goalState(listOf(goal)).copy(items = items, summary = "0/30 已完成")
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        val before = compose.onNodeWithTag("stage-goal-row").getBoundsInRoot()
        compose.onNodeWithText("事项 30").performScrollTo()
        compose.onNodeWithText("事项 30").assertIsDisplayed()
        compose.onNodeWithTag("stage-goal-row").assertIsDisplayed()
        val after = compose.onNodeWithTag("stage-goal-row").getBoundsInRoot()
        assertTrue("目标行跟着清单滚动了", Math.abs((before.top - after.top).value) < 0.5f)
        compose.onNodeWithText("2350 / 10000 个").assertIsDisplayed()
    }

    @Test fun `today shows review and coach under the list`() {
        var review = 0
        var coach = 0
        val s = state(listOf(item("背单词", ItemState.MISSED))).copy(due = 1, aiConfigured = true)
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions(onDailyReview = { review++ }, onAskCoach = { coach++ })) } }
        val list = compose.onNodeWithTag("item-plan-1").getBoundsInRoot()
        val r = compose.onNodeWithTag("today-review").assertIsDisplayed()
        val c = compose.onNodeWithTag("today-coach").assertIsDisplayed()
        val rb = r.getBoundsInRoot()
        val cb = c.getBoundsInRoot()
        assertTrue("在清单下面", rb.top >= list.bottom && cb.top >= list.bottom)
        assertEquals(rb.top.value, cb.top.value, 0.5f)
        assertTrue("两张并排，中间留空", cb.left > rb.right)
        assertEquals("两张卡片一样宽", (rb.right - rb.left).value, (cb.right - cb.left).value, 0.5f)
        assertEquals("两张卡片一样高", (rb.bottom - rb.top).value, (cb.bottom - cb.top).value, 0.5f)
        compose.onNodeWithText("今日复盘").assertIsDisplayed()
        compose.onNodeWithText("基于今天的完成情况").assertIsDisplayed()
        compose.onNodeWithText("问教练").assertIsDisplayed()
        compose.onNodeWithText("能查数据，随时提问").assertIsDisplayed()
        r.performClick()
        c.performClick()
        assertEquals(1, review)
        assertEquals(1, coach)
        compose.onNodeWithTag("today-configure-ai").assertDoesNotExist()
        compose.onNodeWithTag("today-ai-notice").assertDoesNotExist()
    }

    @Test fun `an empty day still shows the ai cards without scrolling`() {
        val s = state(emptyList()).copy(aiConfigured = true)
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        compose.onNodeWithText("这一天没有要做的事。").assertIsDisplayed()
        compose.onNodeWithTag("today-review").assertIsDisplayed()
        compose.onNodeWithTag("today-coach").assertIsDisplayed()
    }

    @Test fun `other days do not show the ai cards`() {
        val other = state(listOf(item("背单词", ItemState.MISSED)))
            .copy(isToday = false, dayTitle = "12月18日 周五", aiConfigured = true, aiNotice = "还没有应做项")
        compose.setContent { DailyProgressTheme { TodayContent(other, TodayActions()) } }
        compose.onNodeWithTag("today-review").assertDoesNotExist()
        compose.onNodeWithTag("today-coach").assertDoesNotExist()
        compose.onNodeWithTag("today-ai-notice").assertDoesNotExist()
    }

    @Test fun `without ai one card configures`() {
        var configure = 0
        compose.setContent { DailyProgressTheme { TodayContent(state(listOf(item("背单词", ItemState.MISSED))), TodayActions(onConfigureAi = { configure++ })) } }
        compose.onNodeWithTag("today-review").assertDoesNotExist()
        compose.onNodeWithTag("today-coach").assertDoesNotExist()
        compose.onNodeWithTag("today-configure-ai").assertIsDisplayed().performClick()
        assertEquals(1, configure)
        compose.onNodeWithText("配置 AI").assertIsDisplayed()
    }

    @Test fun `review without due items explains why`() {
        var review = 0
        val s = state(listOf(item("背单词", ItemState.MISSED))).copy(due = 0, aiConfigured = true, aiNotice = "还没有应做项")
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions(onDailyReview = { review++ })) } }
        val r = compose.onNodeWithTag("today-review")
        val c = compose.onNodeWithTag("today-coach")
        // 复盘那张淡到四成（整张 40% 不透明：卡片底往页面底色上靠），问教练那张原样
        assertColour(lerp(LightColors.background, LightAppColors.card, 0.4f), compose.px(r, dx = 0.dp, dy = (-24).dp), "淡下去的复盘卡片")
        assertColour(LightAppColors.card, compose.px(c, dx = 0.dp, dy = (-24).dp), "问教练卡片")
        // 淡了也照样能点：点了由视图模型决定写提示
        r.performClick()
        assertEquals(1, review)
        compose.onNodeWithTag("today-ai-notice").assertIsDisplayed().assertTextEquals("还没有应做项")
    }
}
