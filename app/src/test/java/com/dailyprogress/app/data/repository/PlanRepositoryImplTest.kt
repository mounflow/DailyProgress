package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.stats.ScheduleRules
import com.dailyprogress.app.testutil.MutableClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class PlanRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: PlanRepository
    private val clock = MutableClock(Instant.parse("2026-12-19T08:00:00Z"))
    private val today = LocalDate.of(2026, 12, 19)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = PlanRepositoryImpl(db, clock)
    }
    @After fun tearDown() { db.close() }

    private fun input(title: String = "背单词", targetValue: Double? = 50.0, endDate: LocalDate? = null) =
        PlanInput(title, ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = targetValue, endDate = endDate)

    private suspend fun plans() = repo.observePlans().first()
    private suspend fun history(id: Long) = repo.getHistory(id)!!

    @Test fun `create writes the plan and its first revision`() = runTest {
        val id = repo.create(input(), today)
        val plan = plans().single()
        assertEquals(id, plan.id)
        assertEquals(PlanStatus.ACTIVE, plan.config.status)
        assertEquals(today, plan.startDate)
        assertEquals(listOf(today), history(id).revisions.map { it.effectiveFrom })
        assertEquals(id, repo.get(id)?.id)
    }

    @Test fun `update appends a revision and keeps the earlier one`() = runTest {
        val id = repo.create(input(), today)
        clock.advance(Duration.ofDays(2))
        repo.update(id, input(title = "新名称", targetValue = 60.0), today.plusDays(2), reactivate = false)
        val h = history(id)
        assertEquals("新名称", h.plan.title)
        assertEquals(60.0, h.plan.config.targetValue!!, 0.0)
        assertEquals(listOf(today, today.plusDays(2)), h.revisions.map { it.effectiveFrom })
        assertEquals(50.0, h.revisions[0].config.targetValue!!, 0.0)
        assertTrue(h.plan.updatedAt.isAfter(h.plan.createdAt))
    }

    @Test fun `update of an ended plan reactivates it`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.ENDED, today)
        repo.update(id, input(), today.plusDays(1), reactivate = true)
        assertEquals(PlanStatus.ACTIVE, plans().single().config.status)
    }

    @Test fun `update without reactivation keeps the status`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        repo.update(id, input(title = "新名称"), today, reactivate = false)
        assertEquals(PlanStatus.PAUSED, plans().single().config.status)
    }

    @Test fun `pause and resume change only the status`() = runTest {
        val id = repo.create(input(), today)
        val before = history(id).plan.config
        repo.setStatus(id, PlanStatus.PAUSED, today)
        assertEquals(before.copy(status = PlanStatus.PAUSED), history(id).plan.config)
        repo.setStatus(id, PlanStatus.ACTIVE, today.plusDays(1))
        assertEquals(PlanStatus.ACTIVE, plans().single().config.status)
        assertEquals(3, history(id).revisions.size)
    }

    @Test fun `two changes on one day keep both revisions in order`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        repo.setStatus(id, PlanStatus.ACTIVE, today)
        val revisions = history(id).revisions
        assertEquals(listOf(PlanStatus.ACTIVE, PlanStatus.PAUSED, PlanStatus.ACTIVE), revisions.map { it.config.status })
        assertEquals(PlanStatus.ACTIVE, ScheduleRules.effective(history(id), today)?.config?.status)
    }

    @Test fun `delete removes the plan with its revisions and records`() = runTest {
        val id = repo.create(input(), today)
        db.progressDao().upsert(ProgressLogEntity(id, today.toEpochDay(), 50.0, clock.millis()))
        repo.delete(id)
        assertTrue(plans().isEmpty())
        assertTrue(repo.observeHistories().first().isEmpty())
        assertEquals(0, db.progressDao().count(id))
    }

    @Test fun `the current config always equals the latest revision`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        repo.update(id, input(title = "新名称", targetValue = 70.0), today, reactivate = true)
        repo.setStatus(id, PlanStatus.ENDED, today.plusDays(1))
        val h = history(id)
        assertEquals(h.revisions.last().config, h.plan.config)
        assertEquals(4, h.revisions.size)
    }

    @Test fun `invalid input is refused`() = runTest {
        val error = assertFailsWith<IllegalArgumentException> { repo.create(input(title = " "), today) }
        assertEquals("名称不能为空", error.message)
        assertTrue(plans().isEmpty())
    }

    @Test fun `an expired stage plan cannot be resumed`() = runTest {
        val id = repo.create(input(endDate = today), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        val error = assertFailsWith<IllegalArgumentException> { repo.setStatus(id, PlanStatus.ACTIVE, today.plusDays(1)) }
        assertEquals("截止日期已过，请先修改截止日期或去掉截止日期", error.message)
        assertEquals(PlanStatus.PAUSED, plans().single().config.status)
    }

    @Test fun `setting the same status writes nothing`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.ACTIVE, today)
        assertEquals(1, history(id).revisions.size)
    }
}
