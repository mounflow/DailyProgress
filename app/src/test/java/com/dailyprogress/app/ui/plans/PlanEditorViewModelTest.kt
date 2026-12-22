package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.Fixtures.d
import kotlinx.coroutines.flow.first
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
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PlanEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private fun state(vm: PlanEditorViewModel) = vm.uiState.value
    private fun fillValidCount(vm: PlanEditorViewModel) {
        vm.onTitleChange("背单词"); vm.onValueTypeChange(ValueType.COUNT); vm.onUnitChange("个"); vm.onTargetChange("50")
    }
    private fun errors(vm: PlanEditorViewModel) = state(vm).errors.map { it.field to it.message }

    @Test fun `a new plan is created from the form and saved`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        assertTrue(state(vm).isNew)
        assertEquals("", state(vm).title)
        assertFalse(state(vm).saved)

        fillValidCount(vm)
        vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val h = container.planRepository.observeHistories().first().single()
        assertEquals("背单词", h.plan.title)
        assertEquals(PlanStatus.ACTIVE, h.plan.config.status)
        assertEquals(PlanConfig.of(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), PlanStatus.ACTIVE), h.plan.config)
        assertEquals(d("2026-12-19"), h.plan.startDate)
    }

    @Test fun `an invalid form shows per-field errors and saves nothing`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        vm.save(); advanceUntilIdle()
        assertEquals(listOf(PlanField.TITLE to "名称不能为空"), errors(vm))
        assertFalse(state(vm).saved)
        assertTrue(container.planRepository.observePlans().first().isEmpty())
    }

    @Test fun `non-numeric numbers are rejected with a message`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        fillValidCount(vm); vm.onTargetChange("abc"); vm.save(); advanceUntilIdle()
        assertEquals(listOf(PlanField.TARGET to "请输入数字"), errors(vm))

        vm.onTargetChange("50"); vm.onScheduleTypeChange(ScheduleType.WEEKLY_TIMES); vm.onTimesChange("abc"); vm.save(); advanceUntilIdle()
        assertEquals(listOf(PlanField.SCHEDULE to "请输入数字"), errors(vm))
    }

    @Test fun `weekly times of 7 is refused with the advice to use daily`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        fillValidCount(vm); vm.onScheduleTypeChange(ScheduleType.WEEKLY_TIMES); vm.onTimesChange("7"); vm.save(); advanceUntilIdle()
        assertEquals("每周次数在 1 到 6 之间，想填 7 请改用“每日”", state(vm).errorFor(PlanField.SCHEDULE))
        assertFalse(state(vm).saved)
    }

    @Test fun `editing loads the plan and saving appends a revision from today`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-01"))
        val vm = container.planEditorViewModel(id); advanceUntilIdle()
        assertFalse(state(vm).isNew)
        assertEquals("背单词", state(vm).title)
        assertEquals("50", state(vm).target)
        assertEquals("个", state(vm).unit)
        assertEquals(ValueType.COUNT, state(vm).valueType)
        assertFalse(state(vm).reactivate)

        vm.onTitleChange("新名称"); vm.onTargetChange("60"); vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val h = container.planRepository.getHistory(id)!!
        assertEquals("新名称", h.plan.title)
        assertEquals(60.0, h.plan.config.targetValue!!, 0.0)
        assertEquals(listOf(d("2026-12-01"), d("2026-12-19")), h.revisions.map { it.effectiveFrom })
    }

    @Test fun `an expired stage plan can be resumed only after its end date is fixed`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("读书", ScheduleType.DAILY, valueType = ValueType.DURATION, endDate = d("2026-12-05"), totalTarget = 100.0), d("2026-12-01"))
        val vm = container.planEditorViewModel(id); advanceUntilIdle()
        assertTrue(state(vm).reactivate)

        vm.save(); advanceUntilIdle()
        assertEquals("截止日期不能早于今天", state(vm).errorFor(PlanField.END_DATE))
        assertFalse(state(vm).saved)
        assertEquals(1, container.planRepository.getHistory(id)!!.revisions.size)

        vm.onEndDateChange(null); advanceUntilIdle()
        assertEquals("", state(vm).totalTarget)
        assertEquals("已去掉截止日期，阶段总量随之清空", state(vm).notice)
        vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val h = container.planRepository.getHistory(id)!!
        assertEquals(PlanStatus.ACTIVE, h.plan.statusOn(d("2026-12-19")))
        assertNull(h.plan.config.endDate)
        assertNull(h.plan.config.totalTarget)
        assertEquals(2, h.revisions.size)
    }

    @Test fun `editing an ended plan makes it active again, editing a paused plan keeps it paused`() = runTest(main.dispatcher) {
        val ended = container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-01"))
        container.planRepository.setStatus(ended, PlanStatus.ENDED, d("2026-12-10"))
        val endedVm = container.planEditorViewModel(ended); advanceUntilIdle()
        assertTrue(state(endedVm).reactivate)
        endedVm.onTitleChange("早起（改）"); endedVm.save(); advanceUntilIdle()
        assertTrue(state(endedVm).saved)
        assertEquals(PlanStatus.ACTIVE, container.planRepository.get(ended)!!.config.status)

        val paused = container.planRepository.create(PlanInput("跑步", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-01"))
        container.planRepository.setStatus(paused, PlanStatus.PAUSED, d("2026-12-10"))
        val pausedVm = container.planEditorViewModel(paused); advanceUntilIdle()
        assertFalse(state(pausedVm).reactivate)
        pausedVm.onTitleChange("跑步（改）"); pausedVm.save(); advanceUntilIdle()
        assertTrue(state(pausedVm).saved)
        assertEquals(PlanStatus.PAUSED, container.planRepository.get(paused)!!.config.status)
    }

    @Test fun `switching the schedule to weekly days requires at least one day`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        fillValidCount(vm); vm.onScheduleTypeChange(ScheduleType.WEEKLY_DAYS); vm.save(); advanceUntilIdle()
        assertEquals("至少选择一天", state(vm).errorFor(PlanField.SCHEDULE))

        vm.onToggleDay(DayOfWeek.MONDAY); vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val plan = container.planRepository.observePlans().first().single()
        assertEquals(setOf(DayOfWeek.MONDAY), plan.config.weekDays)
    }

    @Test fun `a missing plan is reported as not found`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(999L); advanceUntilIdle()
        assertTrue(state(vm).notFound)
    }

    @Test fun `the form says how much the stage total is per day`() = runTest(main.dispatcher) {
        val today = d("2026-12-19")
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        vm.onValueTypeChange(ValueType.COUNT); vm.onUnitChange("个")
        assertNull(state(vm).totalHint)                                   // 还没填截止日期
        vm.onEndDateChange(today.plusDays(364))
        assertNull(state(vm).totalHint)                                   // 还没填总量
        vm.onTotalTargetChange("10000")
        val end = today.plusDays(364)
        assertEquals("到 ${end.year}年${end.monthValue}月${end.dayOfMonth}日 共 365 天，平均每天约 28 个", state(vm).totalHint)
        vm.onTotalTargetChange("abc")
        assertNull(state(vm).totalHint)
        vm.onTotalTargetChange("-5")
        assertNull(state(vm).totalHint)                                   // 总量要是正数
        vm.onTotalTargetChange("10000")
        vm.onValueTypeChange(ValueType.NONE); assertNull(state(vm).totalHint)      // 仅打卡没有阶段总量
        vm.onValueTypeChange(ValueType.COUNT); vm.onUnitChange("个")
        vm.onTotalTargetChange("10000"); vm.onEndDateChange(null)
        assertNull(state(vm).totalHint)
    }

    @Test fun `editing a plan works the hint out from the plan's own start date`() = runTest(main.dispatcher) {
        val today = d("2026-12-19")
        val input = PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0)
        val id = container.planRepository.create(input, d("2026-12-01"))
        val vm = container.planEditorViewModel(id); advanceUntilIdle()
        assertEquals("到 2027年12月19日 共 384 天，平均每天约 27 个", state(vm).totalHint)   // 10000/384=26.04
        vm.onValueTypeChange(ValueType.DURATION)
        assertEquals("到 2027年12月19日 共 384 天，平均每天约 27 分钟", state(vm).totalHint)
    }

    @Test fun `a suggestion from the assistant fills the form once`() = runTest(main.dispatcher) {
        val input = PlanInput(
            "游泳", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.DURATION,
            targetValue = 30.0, endDate = d("2027-06-30"), totalTarget = 600.0,
        )
        container.planSuggestionSlot.put(input)
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        assertEquals("还没回到页面：不取", "", state(vm).title)
        vm.takeSuggestion()
        val s = state(vm)
        assertEquals("游泳", s.title)
        assertEquals(ScheduleType.WEEKLY_TIMES, s.scheduleType)
        assertEquals("3", s.timesPerWeek)
        assertEquals(ValueType.DURATION, s.valueType)
        assertEquals("", s.unit)
        assertEquals("30", s.target)
        assertEquals(d("2027-06-30"), s.endDate)
        assertEquals("600", s.totalTarget)
        assertEquals(emptyList<PlanField>(), s.errors.map { it.field })
        assertNotNull("阶段总量的提示跟着出来", s.totalHint)
        // 取一次就没了：改过的字不会被冲掉
        vm.onTitleChange("改成这个")
        vm.takeSuggestion()
        assertEquals("改成这个", state(vm).title)
        assertNull(container.planSuggestionSlot.take())
        // 编辑已有计划不取建议，建议留给新建计划
        val planId = container.planRepository.create(PlanInput("早睡", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-19"))
        container.planSuggestionSlot.put(input)
        val editing = container.planEditorViewModel(planId); advanceUntilIdle()
        editing.takeSuggestion()
        assertEquals("早睡", state(editing).title)
        assertEquals(input, container.planSuggestionSlot.take())
    }
}
