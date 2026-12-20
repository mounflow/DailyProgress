package com.dailyprogress.app.domain.usecase.plan

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.Fixtures.d
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ObservePlanListTest {
    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private fun daily(title: String) = PlanInput(title, ScheduleType.DAILY, valueType = ValueType.NONE)

    @Test fun `plans are grouped by their status on today`() = runTest {
        val repo = container.planRepository
        repo.create(daily("每天"), d("2026-12-01"))
        val paused = repo.create(daily("暂停"), d("2026-12-01"))
        repo.setStatus(paused, PlanStatus.PAUSED, d("2026-12-10"))
        val ended = repo.create(daily("结束"), d("2026-12-01"))
        repo.setStatus(ended, PlanStatus.ENDED, d("2026-12-10"))

        val data = container.observePlanList.observe(flowOf(d("2026-12-19"))).first()
        assertEquals(listOf("每天"), data.active.map { it.title })
        assertEquals(listOf("暂停"), data.paused.map { it.title })
        assertEquals(listOf("结束"), data.ended.map { it.title })
        assertEquals(Formatting.WEEK_PROGRESS_INACTIVE, data.paused.single().weekProgress)
        assertEquals(Formatting.WEEK_PROGRESS_INACTIVE, data.ended.single().weekProgress)
    }

    @Test fun `a stage plan past its end date moves to ended when the day changes`() = runTest {
        container.planRepository.create(
            PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0, endDate = d("2026-12-19")),
            d("2026-12-01"),
        )
        val today = MutableStateFlow(d("2026-12-19"))
        val first = container.observePlanList.observe(today).first()
        assertEquals(listOf("背单词"), first.active.map { it.title })
        assertTrue(first.ended.isEmpty())

        today.value = d("2026-12-20")
        val second = container.observePlanList.observe(today).first()
        assertTrue(second.active.isEmpty())
        assertEquals(listOf("背单词"), second.ended.map { it.title })
        assertEquals(Formatting.WEEK_PROGRESS_INACTIVE, second.ended.single().weekProgress)
    }

    @Test fun `rows show the schedule summary and this week's progress`() = runTest {
        val repo = container.planRepository
        repo.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-15"))
        val weekly = repo.create(PlanInput("健身", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.NONE), d("2026-12-14"))
        container.progressRepository.save(weekly, d("2026-12-14"), null)
        container.progressRepository.save(weekly, d("2026-12-15"), null)

        val data = container.observePlanList.observe(flowOf(d("2026-12-17"))).first()      // 周四
        assertEquals("每天 · 50 个", data.active[0].scheduleSummary)
        assertEquals("本周 已记 0/3", data.active[0].weekProgress)                         // 15、16、17 应做
        assertEquals("每周 3 次", data.active[1].scheduleSummary)
        assertEquals("本周 已记 2/3", data.active[1].weekProgress)
    }

    @Test fun `a stage plan shows its progress and others have none`() = runTest {
        val id = container.planRepository.create(
            PlanInput("读书", ScheduleType.DAILY, valueType = ValueType.DURATION, endDate = d("2027-01-31"), totalTarget = 100.0),
            d("2026-12-01"),
        )
        container.progressRepository.save(id, d("2026-12-18"), 25.0)
        container.progressRepository.save(id, d("2026-12-19"), 20.0)
        container.planRepository.create(daily("早起"), d("2026-12-01"))

        val data = container.observePlanList.observe(flowOf(d("2026-12-19"))).first()
        assertEquals("阶段 45%", data.active[0].stage)
        assertEquals("每天", data.active[0].scheduleSummary)
        assertNull(data.active[1].stage)
    }
}
