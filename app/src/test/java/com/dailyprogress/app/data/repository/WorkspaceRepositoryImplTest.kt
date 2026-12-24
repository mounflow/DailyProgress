package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.testutil.MutableClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class WorkspaceRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: WorkspaceRepository
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = WorkspaceRepositoryImpl(db.workspaceDao(), db.syncDao(), clock)
    }
    @After fun tearDown() { db.close() }

    /** 存一条，时钟往前走一分钟（创建时间才不会和上一条相同）。返回 id */
    private fun add(title: String?, content: String = "正文", category: String? = null, tags: List<String> = emptyList(), advance: Duration = Duration.ofMinutes(1)): Long {
        clock.advance(advance)
        val now = clock.instant()
        return runBlocking { repo.save(WorkspaceEntry(title = title, content = content, category = category, tags = tags, createdAt = now, updatedAt = now)) }
    }
    private fun entries() = runBlocking { repo.observeEntries().first() }
    private fun trash() = runBlocking { repo.observeTrash().first() }
    private fun get(id: Long) = runBlocking { repo.get(id) }

    @Test fun `a new entry is stored with its tags and listed newest first`() {
        val first = add("第一条", content = "第一条的正文", category = "技术", tags = listOf("C语言", "Linux"))
        add("第二条")
        assertEquals(listOf("第二条", "第一条"), entries().map { it.title })
        val stored = get(first)!!
        assertEquals(listOf("C语言", "Linux"), stored.tags)
        assertEquals("技术", stored.category)
        assertEquals("第一条的正文", stored.content)
        assertNull(stored.deletedAt)
        assertTrue(stored.createdAt < get(entries().first().id)!!.createdAt)
    }

    @Test fun `editing keeps the created time and moves the updated time`() {
        val created = clock.instant()
        val id = add("旧标题", content = "旧正文", category = "旧分类", tags = listOf("旧标签"), advance = Duration.ZERO)
        clock.advance(Duration.ofHours(1))
        runBlocking {
            repo.save(get(id)!!.copy(title = "  新标题 ", content = "新正文", category = "  ", tags = listOf(" x ", "x"), updatedAt = clock.instant()))
        }
        assertEquals(1, entries().size)
        val after = get(id)!!
        assertEquals("新标题", after.title)
        assertEquals("新正文", after.content)
        assertNull(after.category)
        assertEquals(listOf("x"), after.tags)
        assertEquals(created, after.createdAt)
        assertEquals(clock.instant(), after.updatedAt)
    }

    @Test fun `a deleted entry leaves the lists, waits in the trash, and comes back when restored`() {
        val id = add("要删的")
        runBlocking { repo.moveToTrash(id) }
        assertTrue(entries().isEmpty())
        assertEquals("要删的", trash().single().title)
        assertEquals(clock.instant(), trash().single().deletedAt)
        assertNull(runBlocking { repo.observeEntry(id).first() })
        runBlocking { repo.restore(id) }
        assertTrue(trash().isEmpty())
        assertEquals("要删的", entries().single().title)
        assertNull(entries().single().deletedAt)
    }

    @Test fun `blank content is rejected and nothing is written`() {
        val error = assertFailsWith<IllegalArgumentException> {
            runBlocking { repo.save(WorkspaceEntry(title = "有标题", content = " \n ", createdAt = clock.instant(), updatedAt = clock.instant())) }
        }
        assertEquals("写点内容再保存", error.message)
        assertTrue(entries().isEmpty())
    }

    @Test fun `purging removes only what was deleted before the cutoff`() {
        val old = add("旧的")
        val fresh = add("刚删的")
        val alive = add("没删的")
        runBlocking { repo.moveToTrash(old) }
        clock.advance(Duration.ofDays(1))
        runBlocking { repo.moveToTrash(fresh) }
        assertEquals(1, runBlocking { repo.destroyOlderThan(clock.instant()) })
        assertNull(get(old))
        assertNotNull(get(fresh))
        assertNotNull(get(alive))
        assertEquals(1, trash().size)
        assertEquals(1, runBlocking { repo.destroyAllTrash() })
        assertNull(get(fresh))
        assertNotNull(get(alive))
    }

    @Test fun `destroying removes an entry for good`() {
        val id = add("要清掉的")
        runBlocking { repo.destroy(id) }
        assertNull(get(id))
    }

    @Test fun `categories and tags come from entries that are not in the trash`() {
        add("一", category = "技术", tags = listOf("Linux", "C语言"))
        val gone = add("二", category = "生活", tags = listOf("做饭"))
        add("三", category = "技术", tags = listOf("C语言"))
        runBlocking { repo.moveToTrash(gone) }
        assertEquals(listOf("技术"), runBlocking { repo.observeCategories().first() })
        assertEquals(listOf("C语言", "Linux"), runBlocking { repo.observeTags().first() })
        assertEquals(20000, EntryRules.MAX_CONTENT)
    }
}
