package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.workspace.RelatedEntry
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class FindRelatedTest {
    @get:Rule val main = MainDispatcherRule()
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun save(title: String, content: String, tags: List<String> = emptyList()): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, tags = tags, createdAt = now, updatedAt = now))
    }

    private val find get() = FindRelated(container.workspaceRepository, main.dispatcher)

    @Test fun `candidates follow the entries`() = runTest(main.dispatcher) {
        val current = save("C语言笔记", "malloc free", tags = listOf("C语言"))
        save("周末爬山", "天气很好")
        assertEquals(emptyList<RelatedEntry>(), find.observe(current).first()!!.candidates)
        val friend = save("内存泄漏", "malloc free", tags = listOf("C语言"))
        assertEquals(listOf(friend), find.observe(current).first()!!.candidates.map { it.entry.id })
        assertEquals(current, find.observe(current).first()!!.current.id)
        // 当前这条进了回收站：结果没有了
        container.workspaceRepository.moveToTrash(current)
        assertNull(find.observe(current).first())
        assertNull(find.observe(99).first())
        // 一次性的 find() 也一样：进了回收站、不存在都是 null
        assertNull(find.find(current))
        assertNull(find.find(99))
    }

    @Test fun `ai keywords raise entries that mention them`() = runTest(main.dispatcher) {
        val current = save("杂记", "今天聊到页表的东西，没记清楚")
        val friend = save("x86 笔记", "页表的四级结构")      // 没有共同的标签和技术词：本机匹配不到
        assertEquals(emptyList<RelatedEntry>(), find.find(current)!!.candidates)
        val found = find.find(current, aiKeywords = listOf(" 页表 ", "Malloc"))!!.candidates.single()
        assertEquals(friend, found.entry.id)
        assertEquals(listOf("页表"), found.hits.keywords)
    }
}
