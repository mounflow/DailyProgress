package com.dailyprogress.app.ui.today

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class TodayViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))   // 上海 12-19 10:00，周六
    private lateinit var container: AppContainer
    private lateinit var vm: TodayViewModel

    @Before fun setUp() {
        container = createTestContainer(clock)
        vm = container.todayViewModel()
    }
    @After fun tearDown() { container.database.close() }

    private val today = d("2026-12-19")
    private fun state() = vm.uiState.value
    private fun count50(title: String = "背单词") = PlanInput(title, ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)

    @Test fun `the list shows due plans then tasks with states`() = runTest(main.dispatcher) {
        container.planRepository.create(count50(), today)
        container.planRepository.create(PlanInput("跑步", ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.TUESDAY), valueType = ValueType.NONE), today)
        container.planRepository.create(PlanInput("健身", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.NONE), today)
        container.taskRepository.add("取快递", today)
        advanceUntilIdle()

        val s = state()
        assertEquals(today, s.today)
        assertEquals("今天 · 12月19日 周六", s.dayTitle)
        assertEquals(listOf("背单词", "取快递"), s.items.map { it.title })
        assertEquals(listOf("50 个", ""), s.items.map { it.subtitle })
        assertEquals(listOf(ItemState.MISSED, ItemState.MISSED), s.items.map { it.state })
        assertEquals("0/2 已完成", s.summary)
        assertEquals(0, s.done)
        assertEquals(2, s.due)
        assertEquals(0, s.weeklyGoals.single().doneThisWeek)
        assertEquals(3, s.weeklyGoals.single().quota)
        assertEquals(listOf("健身"), s.weeklyGoals.map { it.title })
        assertEquals("本周 0/3", s.weeklyGoals.single().progressText)
        assertNull(s.weeklyGoals.single().todayText)
    }

    @Test fun `checking in a check-in plan toggles the record`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), today)
        advanceUntilIdle()
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.DONE, state().items.single().state)
        assertTrue(state().items.single().recorded)
        assertEquals("1/1 已完成", state().summary)
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.MISSED, state().items.single().state)
        assertNull(container.progressRepository.get(id, today))
    }

    @Test fun `a count plan is recorded through the value sheet`() = runTest(main.dispatcher) {
        container.planRepository.create(count50(), today)
        advanceUntilIdle()

        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals("", state().sheet!!.input)
        assertEquals(ValueType.COUNT, state().sheet!!.valueType)
        vm.onSheetInput("30"); vm.onSheetSave(); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals(ItemState.PARTIAL, state().items.single().state)
        assertEquals("30/50 个", state().items.single().subtitle)

        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals("30", state().sheet!!.input)
        assertTrue(state().sheet!!.hasRecord)
        vm.onSheetFillTarget(); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals(ItemState.DONE, state().items.single().state)
        assertEquals("50/50 个", state().items.single().subtitle)

        vm.onItemClick(state().items.single()); advanceUntilIdle()
        vm.onSheetClear(); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals(ItemState.MISSED, state().items.single().state)
    }

    @Test fun `an invalid value shows the message under the field and saves nothing`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50(), today)
        advanceUntilIdle()
        vm.openSheet(id); advanceUntilIdle()
        val cases = listOf("abc" to "请输入数字", "0" to "数值要大于 0", "-5" to "数值要大于 0", "100000.5" to "数值不能超过 100000", "1.234" to "最多两位小数")
        for ((text, message) in cases) {
            vm.onSheetInput(text); vm.onSheetSave(); advanceUntilIdle()
            assertEquals(text, message, state().sheet?.error)
        }
        assertNull(container.progressRepository.get(id, today))
    }

    @Test fun `a duration plan can use quick buttons and go past the target`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("阅读", ScheduleType.DAILY, valueType = ValueType.DURATION, targetValue = 30.0), today)
        advanceUntilIdle()
        vm.openSheet(id); advanceUntilIdle()
        vm.onSheetQuick(15.0); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals("15/30 分钟", state().items.single().subtitle)
        assertEquals(ItemState.PARTIAL, state().items.single().state)
        vm.openSheet(id); advanceUntilIdle()
        vm.onSheetInput("45"); vm.onSheetSave(); advanceUntilIdle()
        assertEquals("45/30 分钟", state().items.single().subtitle)
        assertEquals(ItemState.DONE, state().items.single().state)
    }

    @Test fun `a weekly goal is recorded on the selected day and keeps counting past the quota`() = runTest(main.dispatcher) {
        container.planRepository.create(PlanInput("健身", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.NONE), d("2026-12-14"))
        advanceUntilIdle()
        vm.onWeeklyClick(state().weeklyGoals.single()); advanceUntilIdle()
        assertEquals("本周 1/3", state().weeklyGoals.single().progressText)
        assertEquals("今天已记", state().weeklyGoals.single().todayText)
        assertEquals(ItemState.DONE, state().weeklyGoals.single().state)
        for (expected in listOf("本周 2/3", "本周 3/3 · 已达成", "本周 4/3 · 已达成")) {
            vm.previousDay(); advanceUntilIdle()
            vm.onWeeklyClick(state().weeklyGoals.single()); advanceUntilIdle()
            assertEquals(expected, state().weeklyGoals.single().progressText)
        }
    }

    @Test fun `the day arrows switch dates and future days are read-only`() = runTest(main.dispatcher) {
        container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), today.minusDays(2))
        advanceUntilIdle()
        vm.previousDay(); advanceUntilIdle()
        assertEquals("12月18日 周五", state().dayTitle)
        assertFalse(state().isToday)
        vm.onItemClick(state().items.single()); advanceUntilIdle()      // 补记
        assertEquals(ItemState.DONE, state().items.single().state)
        vm.goToToday(); advanceUntilIdle()
        assertEquals("今天 · 12月19日 周六", state().dayTitle)
        vm.nextDay(); advanceUntilIdle()
        assertTrue(state().isFuture)
        assertNull(state().items.single().state)
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertNull(state().items.single().state)
    }

    @Test fun `midnight rollover moves today and the selected date forward when viewing today`() = runTest(main.dispatcher) {
        advanceUntilIdle()
        clock.advance(Duration.ofHours(14))                              // 上海 12-20 00:00
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), state().today)
        assertEquals(d("2026-12-20"), state().date)
        assertEquals("今天 · 12月20日 周日", state().dayTitle)
        assertTrue(state().isToday)
    }

    @Test fun `midnight rollover keeps a past date the user was viewing`() = runTest(main.dispatcher) {
        vm.previousDay(); advanceUntilIdle()
        clock.advance(Duration.ofHours(14))
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), state().today)
        assertEquals(d("2026-12-18"), state().date)
        assertEquals("12月18日 周五", state().dayTitle)
    }

    @Test fun `tasks can be added, completed, edited, and deleted with undo`() = runTest(main.dispatcher) {
        container.taskRepository.add("取快递", today)
        advanceUntilIdle()
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.DONE, state().items.single().state)
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.MISSED, state().items.single().state)

        vm.openAddTask(); advanceUntilIdle()
        assertEquals(today, state().taskForm!!.date)
        vm.onTaskTitleChange("   "); vm.onTaskSave(); advanceUntilIdle()
        assertEquals("任务标题不能为空", state().taskForm!!.error)
        vm.onTaskTitleChange("买牛奶"); vm.onTaskDateChange(d("2026-12-21")); vm.onTaskSave(); advanceUntilIdle()
        assertNull(state().taskForm)

        vm.nextDay(); vm.nextDay(); advanceUntilIdle()
        assertEquals("买牛奶", state().items.last().title)
        assertNull(state().items.last().state)
        vm.onItemClick(state().items.last()); advanceUntilIdle()
        assertNull(state().items.last().state)                            // 未来日期不能勾选
        vm.goToToday(); advanceUntilIdle()

        vm.deleteTask(state().items.single()); advanceUntilIdle()
        assertEquals("取快递", state().undoTask!!.title)
        assertTrue(state().items.isEmpty())
        vm.undoDelete(); advanceUntilIdle()
        assertNull(state().undoTask)
        assertEquals("取快递", state().items.single().title)

        vm.openEditTask(state().items.single()); advanceUntilIdle()
        assertEquals("取快递", state().taskForm!!.title)
        vm.onTaskTitleChange("取快递（改）"); vm.onTaskSave(); advanceUntilIdle()
        assertEquals("取快递（改）", state().items.single().title)
    }

    @Test fun `a day with nothing to do has an empty list`() = runTest(main.dispatcher) {
        advanceUntilIdle()
        assertTrue(state().items.isEmpty())
        assertTrue(state().weeklyGoals.isEmpty())
        assertEquals("", state().summary)
    }

    @Test fun `a duration plan with an hour-long target keeps plain minutes in the fraction`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("阅读", ScheduleType.DAILY, valueType = ValueType.DURATION, targetValue = 90.0), today)
        advanceUntilIdle()
        assertEquals("1 小时 30 分钟", state().items.single().subtitle)          // 没有记录时照常写成几小时几分钟
        vm.openSheet(id); advanceUntilIdle()
        vm.onSheetQuick(45.0); advanceUntilIdle()
        assertEquals("45/90 分钟", state().items.single().subtitle)             // 不是“45/1 小时 30 分钟”
    }

    @Test fun `the today page carries the stage goals of active plans`() = runTest(main.dispatcher) {
        val pushup = PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0)
        val id = container.planRepository.create(pushup, today.minusDays(2))
        container.planRepository.create(count50(), today)                              // 没有阶段总量
        container.progressRepository.save(id, today.minusDays(2), 40.0)
        container.progressRepository.save(id, today.minusDays(1), 47.0)
        advanceUntilIdle()
        val goal = state().stageGoals.single()
        assertEquals(id, goal.planId); assertEquals("Pushup", goal.title)
        assertEquals(87.0, goal.done, 1e-9); assertEquals(3, goal.elapsedDays); assertEquals(2, goal.recordedDays)
        assertEquals(PlanStatus.ACTIVE, goal.status)
        // 翻到别的日期就不带目标卡片
        vm.previousDay(); advanceUntilIdle()
        assertTrue(state().stageGoals.isEmpty())
    }

    @Test fun `a paused plan has no goal card on the today page`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0), today)
        container.planRepository.setStatus(id, PlanStatus.PAUSED, today)
        advanceUntilIdle()
        assertTrue(state().stageGoals.isEmpty())
    }

    @Test fun `ai configured is part of today`() = runTest(main.dispatcher) {
        advanceUntilIdle()
        assertFalse(state().aiConfigured)
        assertNull(state().aiNotice)
        container.close()
        container = createAiContainer(clock)
        vm = container.todayViewModel()
        advanceUntilIdle()
        assertTrue(state().aiConfigured)
        assertNull(state().aiNotice)
    }

    @Test fun `review without due items explains why and clears itself`() = runTest(main.dispatcher) {
        advanceUntilIdle()
        assertNull("没有应做项，不去复盘", vm.reviewToday())
        runCurrent()
        assertEquals("还没有应做项", state().aiNotice)
        advanceTimeBy(2_999)
        runCurrent()
        assertEquals("还没到三秒", "还没有应做项", state().aiNotice)
        advanceTimeBy(1)
        advanceUntilIdle()
        assertNull("三秒后收起", state().aiNotice)
        // 有应做项：去复盘，返回今天，不写提示
        container.planRepository.create(count50(), today)
        advanceUntilIdle()
        assertEquals(1, state().due)
        assertEquals(today, vm.reviewToday())
        advanceUntilIdle()
        assertNull(state().aiNotice)
    }
}
