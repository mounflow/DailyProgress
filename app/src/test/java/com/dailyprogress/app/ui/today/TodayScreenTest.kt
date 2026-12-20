package com.dailyprogress.app.ui.today

import androidx.compose.ui.test.performScrollToNode
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.model.PlanStatus
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import com.dailyprogress.app.ui.theme.DailyProgressTheme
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
            listOf(WeeklyItem(3, "健身", "本周 2/3", "今天已记", ItemState.DONE)))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        compose.onNodeWithText("今天 · 12月19日 周六").assertIsDisplayed()
        compose.onNodeWithText("1/2 已完成").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("30/50 个").assertIsDisplayed()
        compose.onNodeWithText("本周目标").assertIsDisplayed()
        compose.onNodeWithText("本周 2/3").assertIsDisplayed()
        compose.onNodeWithText("今天已记").assertIsDisplayed()
    }

    @Test fun `clicking an item and a weekly goal calls back`() {
        var clicked: TodayItem? = null
        var weekly: WeeklyItem? = null
        val s = state(listOf(item("早起", ItemState.MISSED)), listOf(WeeklyItem(3, "健身", "本周 0/3", null, null)))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions(onItemClick = { clicked = it }, onWeeklyClick = { weekly = it })) } }
        compose.onNodeWithTag("check-plan-1").performClick()
        assertEquals("早起", clicked?.title)
        compose.onNodeWithTag("check-weekly-3").performClick()
        assertEquals("健身", weekly?.title)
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

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `the date title fits between the arrows on a narrow screen`() {
        val title = "今天 · 12月20日 周日"
        val s = state(emptyList()).copy(dayTitle = title)
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        val text = compose.onNodeWithText(title)
        val t = text.getBoundsInRoot()
        val back = compose.onNodeWithContentDescription("前一天").getBoundsInRoot()
        val next = compose.onNodeWithContentDescription("后一天").getBoundsInRoot()
        val button = 40.dp                                   // IconButton 的布局尺寸是 40dp（触摸区 48dp）
        assertTrue("上一个箭头被挤小了: ${back.right - back.left}", back.right - back.left >= button - 0.5.dp)
        assertTrue("下一个箭头被挤小了: ${next.right - next.left}", next.right - next.left >= button - 0.5.dp)
        assertTrue("标题压到了上一个箭头", t.left >= back.right)
        assertTrue("标题压到了下一个箭头", t.right <= next.left)
        assertTrue("标题被截断", fitsOnOneLine(compose.onNode(hasText(title), useUnmergedTree = true)))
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

    /** 文字有没有被截断或折行 */
    private fun fitsOnOneLine(node: SemanticsNodeInteraction): Boolean {
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        return layout.lineCount == 1 && !layout.isLineEllipsized(0) && layout.getLineRight(0) <= layout.size.width + 1f
    }

    @Test fun `the date title and its arrows sit together in the middle of the top bar`() {
        compose.setContent { DailyProgressTheme { TodayContent(state(emptyList()), TodayActions()) } }
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("今天 · 12月19日 周六").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val node = compose.onNodeWithText("今天 · 12月19日 周六").getBoundsInRoot()
        val density = compose.density
        val textLeft = node.left + with(density) { results.single().getLineLeft(0).toDp() }
        val textRight = node.left + with(density) { results.single().getLineRight(0).toDp() }
        val prev = compose.onNodeWithContentDescription("前一天").getBoundsInRoot()
        val next = compose.onNodeWithContentDescription("后一天").getBoundsInRoot()
        // 箭头紧挨着日期，读成一组“‹ 日期 ›”，而不是左边一个孤零零的返回键
        assertTrue("前一天的箭头离日期太远: $textLeft - $prev", textLeft - prev.right <= 4.dp)
        assertTrue("后一天的箭头离日期太远: $next - $textRight", next.left - textRight <= 4.5.dp)      // 字体换粗以后这个缝量出来是 4.000004dp，留一点给像素取整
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

    @Test fun `stage goals sit above the list, and only when looking at today`() {
        compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal)), TodayActions()) } }
        // 阶段目标卡片里也写着“阶段目标”：这里找的是清单上面那个标题，取第一个
        compose.onAllNodesWithText("阶段目标").onFirst().assertIsDisplayed()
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
        compose.onNodeWithTag("today-list").performScrollToNode(hasText("事项 30"))
        compose.onNodeWithText("事项 30").assertIsDisplayed()
        compose.onNodeWithTag("stage-goal-row").assertIsDisplayed()
        val after = compose.onNodeWithTag("stage-goal-row").getBoundsInRoot()
        assertTrue("目标行跟着清单滚动了", Math.abs((before.top - after.top).value) < 0.5f)
        compose.onNodeWithText("2350 / 10000 个").assertIsDisplayed()
    }
}
