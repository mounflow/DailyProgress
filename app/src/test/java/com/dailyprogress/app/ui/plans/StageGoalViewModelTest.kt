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
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class StageGoalViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    // 本地时间 2026-12-20 10:00，周日
    private val clock = MutableClock(Instant.parse("2026-12-20T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private val pushup = PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "pcs", targetValue = 30.0, endDate = d("2027-12-19"), totalTarget = 10000.0)

    /** 2026-12-10（周四）开始。12-10 记 47（完成），12-11 没记（未完成），12-12 记 10（部分完成） */
    private suspend fun pushupPlan(): Long {
        val id = container.planRepository.create(pushup, d("2026-12-10"))
        container.progressRepository.save(id, d("2026-12-10"), 47.0)
        container.progressRepository.save(id, d("2026-12-12"), 10.0)
        return id
    }

    @Test fun `the page carries the plan name, today, the goal, and a calendar for every month of the goal period`() = runTest(main.dispatcher) {
        val id = pushupPlan()
        val vm = container.stageGoalViewModel(id); advanceUntilIdle()
        val data = vm.uiState.value.data!!
        assertTrue(vm.uiState.value.loaded)
        assertEquals("Pushup", data.title); assertEquals(d("2026-12-20"), data.today)
        assertEquals(id, data.goal!!.planId); assertEquals(57.0, data.goal!!.done, 1e-9); assertEquals(375, data.goal!!.totalDays)
        assertEquals(13, data.months.size)
        assertEquals(YearMonth.of(2026, 12), data.months.first().month); assertEquals(YearMonth.of(2027, 12), data.months.last().month)
        assertEquals(375, data.months.sumOf { it.days.size })
    }

    @Test fun `days up to today show done, partial, or missed, and the rest are not yet`() = runTest(main.dispatcher) {
        val id = pushupPlan()
        val vm = container.stageGoalViewModel(id); advanceUntilIdle()
        val days = vm.uiState.value.data!!.months.first().days
        assertEquals(HistoryCellState.DONE, days.first { it.date == d("2026-12-10") }.state)
        assertEquals(HistoryCellState.MISSED, days.first { it.date == d("2026-12-11") }.state)
        assertEquals(HistoryCellState.PARTIAL, days.first { it.date == d("2026-12-12") }.state)
        assertEquals(HistoryCellState.MISSED, days.first { it.date == d("2026-12-20") }.state)      // 今天还没记
        assertNull(days.first { it.date == d("2026-12-21") }.state)
        assertTrue(vm.uiState.value.data!!.months.drop(1).all { m -> m.days.all { it.state == null } })
    }

    @Test fun `after the deadline every day has a state and the calendars end at the deadline`() = runTest(main.dispatcher) {
        val id = pushupPlan()
        clock.advance(Duration.ofDays(400))                                                  // 2028-01-24，过了截止日期
        val vm = container.stageGoalViewModel(id); advanceUntilIdle()
        val data = vm.uiState.value.data!!
        assertTrue(data.goal!!.deadlinePassed)
        assertEquals(13, data.months.size)
        assertEquals(d("2027-12-19"), data.months.last().days.last().date)
        assertTrue(data.months.all { m -> m.days.none { it.state == null } })
    }

    @Test fun `a plan without a stage goal gives data with no goal and no calendars`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-10"))
        val vm = container.stageGoalViewModel(id); advanceUntilIdle()
        assertTrue(vm.uiState.value.loaded)
        assertEquals("背单词", vm.uiState.value.data!!.title)
        assertNull(vm.uiState.value.data!!.goal); assertTrue(vm.uiState.value.data!!.months.isEmpty())
    }

    @Test fun `a paused plan still has its page, and the paused days do not count`() = runTest(main.dispatcher) {
        val id = pushupPlan()
        container.planRepository.setStatus(id, PlanStatus.PAUSED, d("2026-12-15"))
        val vm = container.stageGoalViewModel(id); advanceUntilIdle()
        val days = vm.uiState.value.data!!.months.first().days
        assertEquals(PlanStatus.PAUSED, vm.uiState.value.data!!.goal!!.status)
        assertEquals(HistoryCellState.DONE, days.first { it.date == d("2026-12-10") }.state)
        assertEquals(HistoryCellState.EXCLUDED, days.first { it.date == d("2026-12-15") }.state)
        assertNull(days.first { it.date == d("2026-12-21") }.state)
    }

    @Test fun `a missing plan gives loaded with no data`() = runTest(main.dispatcher) {
        val vm = container.stageGoalViewModel(99); advanceUntilIdle()
        assertTrue(vm.uiState.value.loaded); assertNull(vm.uiState.value.data)
    }

    @Test fun `midnight rollover moves today forward after refresh`() = runTest(main.dispatcher) {
        val id = pushupPlan()
        val vm = container.stageGoalViewModel(id); advanceUntilIdle()
        assertEquals(d("2026-12-20"), vm.uiState.value.data!!.today)
        clock.advance(Duration.ofHours(24)); vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-21"), vm.uiState.value.data!!.today)
        assertEquals(HistoryCellState.MISSED, vm.uiState.value.data!!.months.first().days.first { it.date == d("2026-12-21") }.state)
    }

    @Test fun `taking the stage total away while the page is open empties the page`() = runTest(main.dispatcher) {
        val id = pushupPlan()
        val vm = container.stageGoalViewModel(id); advanceUntilIdle()
        assertNotNull(vm.uiState.value.data!!.goal)
        container.planRepository.update(id, pushup.copy(totalTarget = null), d("2026-12-20"), reactivate = false); advanceUntilIdle()
        assertEquals("Pushup", vm.uiState.value.data!!.title)
        assertNull(vm.uiState.value.data!!.goal); assertTrue(vm.uiState.value.data!!.months.isEmpty())
    }
}
