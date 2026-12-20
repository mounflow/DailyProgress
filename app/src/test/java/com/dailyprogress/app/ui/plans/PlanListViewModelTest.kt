package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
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
class PlanListViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    @Test fun `the list is loaded and the ended section toggles`() = runTest(main.dispatcher) {
        val repo = container.planRepository
        repo.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-19"))
        val ended = repo.create(PlanInput("阅读", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-19"))
        repo.setStatus(ended, com.dailyprogress.app.domain.model.PlanStatus.ENDED, d("2026-12-19"))
        val vm = container.planListViewModel()
        advanceUntilIdle()
        assertEquals(listOf("背单词"), vm.uiState.value.data!!.active.map { it.title })
        assertEquals(listOf("阅读"), vm.uiState.value.data!!.ended.map { it.title })
        assertFalse(vm.uiState.value.endedExpanded)
        vm.toggleEnded()
        assertTrue(vm.uiState.value.endedExpanded)
    }

    @Test fun `midnight rollover moves an expired stage plan to ended after refresh`() = runTest(main.dispatcher) {
        container.planRepository.create(
            PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.NONE, endDate = d("2026-12-19")),
            d("2026-12-19"),
        )
        val vm = container.planListViewModel()
        advanceUntilIdle()
        assertEquals(listOf("背单词"), vm.uiState.value.data!!.active.map { it.title })

        clock.advance(Duration.ofHours(14))                                   // 上海 12-20 00:00
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), vm.uiState.value.today)
        assertTrue(vm.uiState.value.data!!.active.isEmpty())
        assertEquals(listOf("背单词"), vm.uiState.value.data!!.ended.map { it.title })
    }
}
