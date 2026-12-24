package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.domain.repository.TaskRepository
import com.dailyprogress.app.testutil.MutableClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class TaskRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TaskRepository
    private val clock = MutableClock(Instant.parse("2026-12-19T08:00:00Z"))
    private val day = LocalDate.of(2026, 12, 19)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TaskRepositoryImpl(db.taskDao(), db.syncDao(), clock)
    }
    @After fun tearDown() { db.close() }

    @Test fun `tasks are ordered by date then position`() = runTest {
        repo.add("A", day)
        repo.add("B", day)
        repo.add("C", day.plusDays(1))
        val tasks = repo.observeTasks().first()
        assertEquals(listOf("A", "B", "C"), tasks.map { it.title })
        assertEquals(listOf(0, 1, 0), tasks.map { it.position })
    }

    @Test fun `a new task continues the positions of its day`() = runTest {
        val first = repo.add("A", day)
        repo.add("B", day)
        repo.delete(first)
        assertEquals(2, repo.get(repo.add("C", day))!!.position)
    }

    @Test fun `setDone sets and clears the time`() = runTest {
        val id = repo.add("A", day, done = true)
        assertEquals(clock.millis(), repo.get(id)!!.doneAt!!.toEpochMilli())
        repo.setDone(id, false)
        assertNull(repo.get(id)!!.doneAt)
    }

    @Test fun `update changes the title and the date`() = runTest {
        val id = repo.add("A", day)
        repo.update(id, "改过的", day.plusDays(2))
        assertEquals("改过的", repo.get(id)!!.title)
        assertEquals(day.plusDays(2), repo.get(id)!!.date)
    }

    @Test fun `the title is 1 to 100 characters`() = runTest {
        assertEquals("任务标题不能为空", assertFailsWith<IllegalArgumentException> { repo.add("  ", day) }.message)
        assertEquals("任务标题最多 100 字", assertFailsWith<IllegalArgumentException> { repo.add("字".repeat(101), day) }.message)
        assertEquals(100, repo.get(repo.add("字".repeat(100), day))!!.title.length)
    }

    @Test fun `restore puts a deleted task back in its place`() = runTest {
        val id = repo.add("A", day)
        repo.add("B", day)
        val task = repo.get(id)!!
        repo.delete(id)
        assertNull(repo.get(id))
        repo.restore(task)
        assertEquals(task, repo.get(id))
        assertEquals(listOf("A", "B"), repo.observeTasks().first().map { it.title })
    }
}
