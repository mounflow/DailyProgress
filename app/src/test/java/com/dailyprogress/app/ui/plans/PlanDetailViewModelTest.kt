package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.Fixtures.d
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PlanDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private fun state(vm: PlanDetailViewModel) = vm.uiState.value
    private val count50 = PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)

    private suspend fun countPlanWithLogs(): Long {
        val id = container.planRepository.create(count50, d("2026-12-01"))
        container.progressRepository.save(id, d("2026-12-10"), 50.0)
        container.progressRepository.save(id, d("2026-12-11"), 30.0)
        return id
    }

    @Test fun `the detail shows the overview, totals, history cells, and trend`() = runTest(main.dispatcher) {
        val id = countPlanWithLogs()
        val vm = container.planDetailViewModel(id); advanceUntilIdle()
        val data = state(vm).data!!
        assertEquals(PlanStatus.ACTIVE, data.status)
        assertEquals("每天 · 50 个", data.scheduleSummary)
        assertEquals("数量 · 每次 50 个", data.targetSummary)
        assertEquals("本周 已记 0/6", data.weekProgress)
        assertNull(data.stage)
        assertEquals(80, data.cells.size)                                  // 10-01 到 12-19
        assertEquals(HistoryCellState.DONE, data.cells.first { it.date == d("2026-12-10") }.state)
        assertEquals(HistoryCellState.PARTIAL, data.cells.first { it.date == d("2026-12-11") }.state)
        assertEquals(HistoryCellState.MISSED, data.cells.first { it.date == d("2026-12-12") }.state)
        assertEquals(HistoryCellState.EXCLUDED, data.cells.first { it.date == d("2026-11-30") }.state)
        assertEquals(12, data.trend.size)
        assertEquals(1, data.totalDone)
        assertEquals(80.0, data.totalValue!!, 0.0)
        assertTrue(state(vm).loaded)
    }

    @Test fun `pause, end, and delete ask for confirmation first`() = runTest(main.dispatcher) {
        val id = countPlanWithLogs()
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.requestPause(); advanceUntilIdle()
        assertEquals(ConfirmKind.PAUSE, state(vm).confirm?.kind)
        assertEquals("暂停计划？", state(vm).confirm?.title)
        vm.dismissConfirm()
        assertNull(state(vm).confirm)
        assertEquals(PlanStatus.ACTIVE, state(vm).data!!.status)

        vm.requestPause(); vm.confirm(); advanceUntilIdle()
        assertNull(state(vm).confirm)
        assertEquals(PlanStatus.PAUSED, state(vm).data!!.status)

        vm.requestEnd(); vm.confirm(); advanceUntilIdle()
        assertEquals(PlanStatus.ENDED, state(vm).data!!.status)

        vm.requestDelete(); advanceUntilIdle()
        assertEquals("会同时删除 2 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。", state(vm).confirm?.text)
        vm.confirm(); advanceUntilIdle()
        assertTrue(state(vm).deleted)
        assertNull(container.planRepository.get(id))
    }

    @Test fun `resume takes effect immediately without a confirmation`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50, d("2026-12-01"))
        container.planRepository.setStatus(id, PlanStatus.PAUSED, d("2026-12-10"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()
        assertEquals(PlanStatus.PAUSED, state(vm).data!!.status)

        vm.resume(); advanceUntilIdle()
        assertNull(state(vm).confirm)
        assertEquals(PlanStatus.ACTIVE, state(vm).data!!.status)
    }

    @Test fun `a paused plan whose end date has passed says why it cannot resume`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50.copy(endDate = d("2026-12-18")), d("2026-12-01"))
        container.planRepository.setStatus(id, PlanStatus.PAUSED, d("2026-12-10"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.resume(); advanceUntilIdle()
        assertEquals("截止日期已过，请先修改截止日期或去掉截止日期", state(vm).message)
        assertEquals(PlanStatus.PAUSED, state(vm).data!!.status)
        vm.messageShown()
        assertNull(state(vm).message)
    }

    @Test fun `tapping a past day of a count plan edits that day's record`() = runTest(main.dispatcher) {
        val id = countPlanWithLogs()
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.openDay(d("2026-12-11")); advanceUntilIdle()
        assertEquals("背单词 · 12月11日 周五", state(vm).sheet!!.title)       // 要看得出在改哪一天
        assertEquals("30", state(vm).sheet!!.input)
        assertTrue(state(vm).sheet!!.hasRecord)
        vm.onSheetInput("abc"); vm.onSheetSave(); advanceUntilIdle()
        assertEquals("请输入数字", state(vm).sheet?.error)
        vm.onSheetInput("50"); vm.onSheetSave(); advanceUntilIdle()
        assertNull(state(vm).sheet)
        val data = state(vm).data!!
        assertEquals(HistoryCellState.DONE, data.cells.first { it.date == d("2026-12-11") }.state)
        assertEquals(2, data.totalDone)
        assertEquals(100.0, data.totalValue!!, 0.0)
    }

    @Test fun `tapping a day of a check-in plan toggles that day`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-01"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.openDay(d("2026-12-18")); advanceUntilIdle()
        assertNull(state(vm).sheet)
        assertEquals(HistoryCellState.DONE, state(vm).data!!.cells.first { it.date == d("2026-12-18") }.state)
        vm.openDay(d("2026-12-18")); advanceUntilIdle()
        assertEquals(HistoryCellState.MISSED, state(vm).data!!.cells.first { it.date == d("2026-12-18") }.state)
    }

    @Test fun `midnight rollover moves an expired stage plan to ended after refresh`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50.copy(endDate = d("2026-12-19")), d("2026-12-01"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()
        assertEquals(PlanStatus.ACTIVE, state(vm).data!!.status)
        assertEquals(d("2026-12-19"), state(vm).today)

        clock.advance(Duration.ofHours(14))
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(PlanStatus.ENDED, state(vm).data!!.status)
        assertEquals(d("2026-12-20"), state(vm).today)
    }

    @Test fun `the detail page carries the stage goal`() = runTest(main.dispatcher) {
        val today = d("2026-12-19")
        val id = container.planRepository.create(PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0), today)
        container.progressRepository.save(id, today, 47.0)
        val vm = container.planDetailViewModel(id); advanceUntilIdle()
        val goal = vm.uiState.value.data!!.stage!!
        assertEquals(id, goal.planId); assertEquals("Pushup", goal.title)
        assertEquals(47.0, goal.done, 1e-9); assertEquals(1, goal.elapsedDays); assertEquals(366, goal.totalDays)
    }
}
