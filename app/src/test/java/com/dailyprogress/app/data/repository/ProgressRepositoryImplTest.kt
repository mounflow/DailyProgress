package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.domain.repository.ProgressRepository
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.seedPlan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class ProgressRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ProgressRepository
    private val clock = MutableClock(Instant.parse("2026-12-19T08:00:00Z"))
    private val day = LocalDate.of(2026, 12, 19)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        runBlocking { db.seedPlan() }
        repo = ProgressRepositoryImpl(db.progressDao(), db.planDao(), db.syncDao(), clock)
    }
    @After fun tearDown() { db.close() }

    private suspend fun logs() = repo.observeLogs().first()

    @Test fun `saving twice on one day replaces the value`() = runTest {
        repo.save(1, day, 30.0)
        clock.advance(Duration.ofMinutes(1))
        repo.save(1, day, 45.0)
        val log = logs().single()
        assertEquals(45.0, log.value!!, 0.0)
        assertEquals(clock.millis(), log.updatedAt.toEpochMilli())
    }

    @Test fun `a check-in record has no value`() = runTest {
        repo.save(1, day, null)
        assertNull(logs().single().value)
    }

    @Test fun `deleting removes only that day`() = runTest {
        repo.save(1, day, 10.0)
        repo.save(1, day.plusDays(1), 10.0)
        repo.delete(1, day)
        assertEquals(listOf(day.plusDays(1)), logs().map { it.date })
    }

    @Test fun `a value must be greater than zero and at most 100000`() = runTest {
        for ((bad, message) in listOf(0.0 to "数值要大于 0", -1.0 to "数值要大于 0", 100000.01 to "数值不能超过 100000")) {
            assertEquals(message, assertFailsWith<IllegalArgumentException> { repo.save(1, day, bad) }.message)
        }
        assertTrue(logs().isEmpty())
    }

    @Test fun `get returns the record of that day or null`() = runTest {
        repo.save(1, day, 10.0)
        assertEquals(10.0, repo.get(1, day)!!.value!!, 0.0)
        assertNull(repo.get(1, day.plusDays(1)))
    }
}
