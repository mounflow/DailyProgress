package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class ObserveWorkspaceTest {
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun entry(title: String?, content: String, category: String? = null, tags: List<String> = emptyList()): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, category = category, tags = tags, createdAt = now, updatedAt = now))
    }

    private suspend fun artifact(title: String, sources: List<Long>, type: ArtifactType = ArtifactType.TECH_NOTE): Long {
        val now = clock.instant()
        return container.artifactRepository.save(Artifact(title = title, content = "正文", type = type, sourceEntryIds = sources, createdAt = now, updatedAt = now))
    }

    private fun observe() = ObserveWorkspace(container.workspaceRepository, container.artifactRepository)

    @Test fun `each entry carries the number of its artifacts`() = runTest {
        val a = entry("a", "一")
        val b = entry("b", "二")
        val c = entry("c", "三")
        artifact("总结", listOf(a))
        artifact("同时讲 a 和 b", listOf(a, b))
        artifact("回顾", listOf(c))
        val gone = artifact("进回收站的不算", listOf(a))
        container.artifactRepository.moveToTrash(gone)
        val rows = observe().entries().first()
        assertEquals(mapOf("c" to 1, "b" to 1, "a" to 2), rows.associate { it.name to it.artifactCount })
    }

    @Test fun `trashed entries are not rows`() = runTest {
        val a = entry("a", "一")
        entry("b", "二")
        container.workspaceRepository.moveToTrash(a)
        assertEquals(listOf("b"), observe().entries().first().map { it.name })
    }

    @Test fun `a row is named after the title, or the first line of the body when there is no title`() = runTest {
        entry(null, "\n  第一行  \n\n第二行\n第三行")
        entry("  ", "只有正文\n\n还有")
        entry("有标题", "正文")
        val rows = observe().entries().first().map { it.name to it.excerpt }
        assertEquals(listOf("有标题" to "正文", "只有正文" to "只有正文\n还有", "第一行" to "第一行\n第二行"), rows)
    }

    @Test fun `artifact rows count their sources, and trashed artifacts are not rows`() = runTest {
        val a = entry("a", "一")
        artifact("甲", listOf(a, 99L))
        val gone = artifact("进回收站的", listOf(a))
        artifact("乙", emptyList(), ArtifactType.DAILY_REVIEW)
        container.artifactRepository.moveToTrash(gone)
        val rows = observe().artifacts().first()
        assertEquals(listOf("乙" to 0, "甲" to 2), rows.map { it.artifact.title to it.sourceCount })
        assertEquals(listOf(ArtifactType.DAILY_REVIEW, ArtifactType.TECH_NOTE), rows.map { it.artifact.type })
    }

    @Test fun `pickers hold the categories and tags of entries that are not in the trash`() = runTest {
        entry("a", "一", category = "技术", tags = listOf("y", "x"))
        val b = entry("b", "二", category = "生活", tags = listOf("y", "z"))
        entry("c", "三")
        val pickers = observe().pickers().first()
        assertEquals(listOf("技术", "生活"), pickers.categories)
        assertEquals(listOf("x", "y", "z"), pickers.tags)
        container.workspaceRepository.moveToTrash(b)
        assertEquals(listOf("技术"), observe().pickers().first().categories)
        assertEquals(listOf("x", "y"), observe().pickers().first().tags)
    }
}
