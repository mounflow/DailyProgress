package com.dailyprogress.app.ui.stats

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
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
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class StatsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer
    private val today = d("2026-12-19")      // 周六

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private suspend fun countPlanDoneToday(): Long {
        val id = container.planRepository.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-01"))
        container.progressRepository.save(id, today, 50.0)
        return id
    }

    @Test fun `the day tab shows the month heatmap and the selected day with its items`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        val s = vm.uiState.value
        assertEquals(StatsTab.DAY, s.tab)
        val data = s.data!!
        assertEquals(YearMonth.of(2026, 12), data.day.month)
        assertEquals(31, data.day.heatmap.size)
        assertEquals(today, data.day.selected.date)
        assertEquals(1, data.day.selected.done)
        assertEquals("背单词", data.day.selected.items.single().title)
    }

    @Test fun `selecting a calendar day shows that day`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.selectDate(d("2026-12-17")); advanceUntilIdle()
        assertEquals(d("2026-12-17"), vm.uiState.value.anchor)
        assertEquals(d("2026-12-17"), vm.uiState.value.data!!.day.selected.date)
        assertEquals(0, vm.uiState.value.data!!.day.selected.done)
        assertEquals(1, vm.uiState.value.data!!.day.selected.due)
    }

    @Test fun `the week and month tabs show the period stats and the trend`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.selectTab(StatsTab.WEEK); advanceUntilIdle()
        val week = vm.uiState.value.data!!.week
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), week.range)
        assertEquals(6, week.stats.due)                                   // 14 到 19
        assertEquals(8, week.trend.size)
        vm.selectTab(StatsTab.MONTH); advanceUntilIdle()
        val month = vm.uiState.value.data!!.month
        assertEquals(DateRange(d("2026-12-01"), d("2026-12-31")), month.range)
        assertEquals(19, month.stats.due)
        assertEquals(6, month.trend.size)
    }

    @Test fun `previous and next move by month in every tab, and back to today returns`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.previous(); advanceUntilIdle()                                      // 日视图：上一本月的同一天
        assertEquals(d("2026-11-19"), vm.uiState.value.anchor)
        assertEquals(YearMonth.of(2026, 11), vm.uiState.value.data!!.day.month)
        vm.next(); vm.next(); advanceUntilIdle()
        assertEquals(d("2027-01-19"), vm.uiState.value.anchor)
        assertEquals(YearMonth.of(2027, 1), vm.uiState.value.data!!.day.month)
        vm.backToToday(); advanceUntilIdle()
        assertEquals(today, vm.uiState.value.anchor)

        vm.selectTab(StatsTab.WEEK); vm.previous(); advanceUntilIdle()
        assertEquals(d("2026-12-12"), vm.uiState.value.anchor)
        assertEquals(DateRange(d("2026-12-07"), d("2026-12-13")), vm.uiState.value.data!!.week.range)

        vm.selectTab(StatsTab.MONTH); vm.selectDate(today); vm.previous(); vm.next(); vm.next(); advanceUntilIdle()
        assertEquals(YearMonth.of(2027, 1), YearMonth.from(vm.uiState.value.anchor))
        assertEquals(DateRange(d("2027-01-01"), d("2027-01-31")), vm.uiState.value.data!!.month.range)
    }

    @Test fun `stepping back from a month end lands on the last day of the previous month`() = runTest(main.dispatcher) {
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.selectDate(d("2027-01-31")); vm.previous(); advanceUntilIdle()
        assertEquals(d("2026-12-31"), vm.uiState.value.anchor)
        vm.previous(); advanceUntilIdle()
        assertEquals(d("2026-11-30"), vm.uiState.value.anchor)
    }

    @Test fun `midnight rollover moves the anchor forward when it was on today`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        clock.advance(Duration.ofHours(14))                               // 上海 12-20 00:00
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), vm.uiState.value.today)
        assertEquals(d("2026-12-20"), vm.uiState.value.anchor)
    }

    @Test fun `with no plans or tasks the state says there is nothing to show`() = runTest(main.dispatcher) {
        val vm = container.statsViewModel(); advanceUntilIdle()
        assertTrue(vm.uiState.value.data!!.isEmpty)
    }

    @Test fun `ai configured is part of stats`() = runTest(main.dispatcher) {
        val plain = container.statsViewModel(); advanceUntilIdle()
        assertFalse(plain.uiState.value.aiConfigured)
        assertNull(plain.uiState.value.aiNotice)
        container.close()
        container = createAiContainer(clock)
        val vm = container.statsViewModel(); advanceUntilIdle()
        assertTrue(vm.uiState.value.aiConfigured)
        assertNull(vm.uiState.value.aiNotice)
    }

    @Test fun `a week without due items explains why and clears itself`() = runTest(main.dispatcher) {
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.selectTab(StatsTab.WEEK); advanceUntilIdle()
        // 没有计划：这一周应做是 0
        assertNull(vm.weeklyReview())
        runCurrent()
        assertEquals("还没有应做项", vm.uiState.value.aiNotice)
        advanceTimeBy(2_999)
        runCurrent()
        assertEquals("还没到三秒", "还没有应做项", vm.uiState.value.aiNotice)
        advanceTimeBy(1)
        advanceUntilIdle()
        assertNull("三秒后收起", vm.uiState.value.aiNotice)
        // 有计划了：去复盘，返回这一周的周一
        countPlanDoneToday()
        advanceUntilIdle()
        assertEquals(d("2026-12-14"), vm.weeklyReview())
        advanceUntilIdle()
        assertNull(vm.uiState.value.aiNotice)
    }
}
