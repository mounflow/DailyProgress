package com.dailyprogress.app.ui.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.AiAvailability
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.usecase.workspace.ObserveEntryDetail
import com.dailyprogress.app.domain.workspace.EntryMarkdown
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class EntryDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun seed(): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(
            WorkspaceEntry(title = "原标题", content = "原正文\n第二行", category = "技术", tags = listOf("a"), createdAt = now, updatedAt = now),
        )
    }

    private suspend fun artifact(title: String, sources: List<Long>): Long {
        val now = clock.instant()
        return container.artifactRepository.save(Artifact(title = title, content = "成果正文", type = ArtifactType.TECH_NOTE, sourceEntryIds = sources, createdAt = now, updatedAt = now))
    }

    private fun vm(id: Long, availability: AiAvailability = AiAvailability { flowOf(false) }) = EntryDetailViewModel(
        id, ObserveEntryDetail(container.workspaceRepository, container.artifactRepository, container.conversationRepository, main.dispatcher),
        container.workspaceRepository, clock, availability,
    )

    /** 和 seed 那条有同一个标签、同一个分类：算一条“可能相关” */
    private suspend fun relatedToSeed(): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(
            WorkspaceEntry(title = "free 和 malloc", content = "正文", category = "技术", tags = listOf("a"), createdAt = now, updatedAt = now),
        )
    }

    @Test fun `the entry is loaded with its artifacts`() = runTest(main.dispatcher) {
        val id = seed()
        artifact("成果", listOf(id))
        val vm = vm(id)
        assertTrue(vm.uiState.value.loading)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.loading)
        assertEquals("原标题", vm.uiState.value.data!!.entry.title)
        assertEquals(listOf("成果"), vm.uiState.value.data!!.artifacts.map { it.title })
    }

    @Test fun `an entry that is not there says so`() = runTest(main.dispatcher) {
        val vm = vm(99)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.loading)
        assertNull(vm.uiState.value.data)
        assertFalse(vm.uiState.value.done)
    }

    @Test fun `deleting moves the entry to the trash and closes the page`() = runTest(main.dispatcher) {
        val id = seed()
        val vm = vm(id)
        advanceUntilIdle()
        vm.delete()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.done)
        assertEquals(listOf("原标题"), container.workspaceRepository.observeTrash().first().map { it.title })
        assertTrue(container.workspaceRepository.observeEntries().first().isEmpty())
    }

    @Test fun `tapping delete twice moves the entry once and the question goes at once`() = runTest(main.dispatcher) {
        val id = seed()
        val real = container.workspaceRepository
        var trashed = 0
        val counting = object : WorkspaceRepository by real {
            override suspend fun moveToTrash(entryId: Long) { trashed++; real.moveToTrash(entryId) }
        }
        val vm = EntryDetailViewModel(
            id, ObserveEntryDetail(container.workspaceRepository, container.artifactRepository, container.conversationRepository, main.dispatcher), counting, clock,
        )
        advanceUntilIdle()
        vm.requestDelete()
        vm.delete()
        assertFalse("一按就把问话收起来", vm.uiState.value.confirmDelete)
        vm.delete()
        advanceUntilIdle()
        assertEquals(1, trashed)
        assertTrue(vm.uiState.value.done)
    }

    @Test fun `a change that keeps the entry does not pull the question away`() = runTest(main.dispatcher) {
        val id = seed()
        val vm = vm(id)
        advanceUntilIdle()
        vm.requestDelete()
        artifact("新成果", listOf(id))          // 别处（比如 AI 那边）给这条记录存了一条成果
        advanceUntilIdle()
        assertEquals("新成果", vm.uiState.value.data!!.artifacts.single().title)
        assertTrue(vm.uiState.value.confirmDelete)
    }

    @Test fun `asking and cancelling leaves the question only`() = runTest(main.dispatcher) {
        val id = seed()
        val vm = vm(id)
        advanceUntilIdle()
        vm.requestDelete()
        assertTrue(vm.uiState.value.confirmDelete)
        vm.cancelDelete()
        assertFalse(vm.uiState.value.confirmDelete)
        assertFalse(vm.uiState.value.done)
        assertEquals(1, container.workspaceRepository.observeEntries().first().size)
    }

    @Test fun `deleting an entry that is already gone just closes the page`() = runTest(main.dispatcher) {
        val id = seed()
        val vm = vm(id)
        advanceUntilIdle()
        container.workspaceRepository.destroy(id)
        vm.delete()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.done)
    }

    @Test fun `export writes the markdown to the stream`() = runTest(main.dispatcher) {
        val id = seed()
        artifact("成果", listOf(id))
        val vm = vm(id)
        advanceUntilIdle()
        val out = ByteArrayOutputStream()
        assertTrue(vm.exportTo(out))
        val data = vm.uiState.value.data!!
        assertEquals(EntryMarkdown.render(data.entry, data.artifacts), out.toString("UTF-8"))
    }

    @Test fun `there is nothing to export when the entry is gone`() = runTest(main.dispatcher) {
        val vm = vm(99)
        advanceUntilIdle()
        val out = ByteArrayOutputStream()
        assertFalse(vm.exportTo(out))
        assertEquals(0, out.size())
    }

    @Test fun `ai configured is part of the state`() = runTest(main.dispatcher) {
        val id = seed()
        // 不传 availability 的时候默认是“没配置”
        val plain = EntryDetailViewModel(
            id, ObserveEntryDetail(container.workspaceRepository, container.artifactRepository, container.conversationRepository, main.dispatcher),
            container.workspaceRepository, clock,
        )
        val ready = vm(id, AiAvailability { flowOf(true) })
        advanceUntilIdle()
        assertFalse(plain.uiState.value.aiConfigured)
        assertTrue(ready.uiState.value.aiConfigured)
        assertNull(ready.uiState.value.organize)
    }

    @Test fun `the organize sheet starts with the first type and any of the related entries`() = runTest(main.dispatcher) {
        val id = seed()
        val other = relatedToSeed()
        val vm = vm(id, AiAvailability { flowOf(true) })
        advanceUntilIdle()
        assertEquals(listOf(other), vm.uiState.value.data!!.related.map { it.entry.id })
        vm.openOrganize()
        val opened = vm.uiState.value.organize!!
        assertEquals(ArtifactType.TECH_NOTE, opened.type)
        assertTrue("一条都没先勾上", opened.picked.isEmpty())
        assertEquals(listOf(other), opened.related.map { it.entry.id })
        vm.pickType(ArtifactType.LEARNING_SUMMARY)
        vm.togglePick(other)
        vm.togglePick(999L)                                 // 不在可能相关里的勾不上
        assertFalse(999L in vm.uiState.value.organize!!.picked)
        assertEquals(ArtifactType.LEARNING_SUMMARY to listOf(other), vm.organizeRequest())
        vm.togglePick(other)                                // 再点一次取消
        assertEquals(ArtifactType.LEARNING_SUMMARY to emptyList<Long>(), vm.organizeRequest())
        vm.closeOrganize()
        assertNull(vm.uiState.value.organize)
        assertNull(vm.organizeRequest())
    }

    @Test fun `organizing without related entries is allowed`() = runTest(main.dispatcher) {
        val id = seed()
        val vm = vm(id, AiAvailability { flowOf(true) })
        advanceUntilIdle()
        assertTrue(vm.uiState.value.data!!.related.isEmpty())
        vm.openOrganize()
        assertEquals(emptyList<Long>(), vm.uiState.value.organize!!.related)
        assertEquals(ArtifactType.TECH_NOTE to emptyList<Long>(), vm.organizeRequest())
    }

    @Test fun `an entry that is gone has nothing to organize`() = runTest(main.dispatcher) {
        val vm = vm(99, AiAvailability { flowOf(true) })
        advanceUntilIdle()
        vm.openOrganize()
        assertNull(vm.uiState.value.organize)
        assertNull(vm.organizeRequest())
    }

    @Test fun `the organize sheet follows related entries that go away`() = runTest(main.dispatcher) {
        val id = seed()
        val other = relatedToSeed()
        val vm = vm(id, AiAvailability { flowOf(true) })
        advanceUntilIdle()
        vm.openOrganize()
        vm.togglePick(other)
        vm.openOrganize()                                   // 已经开着：重开不把勾的丢掉
        assertEquals(ArtifactType.TECH_NOTE to listOf(other), vm.organizeRequest())
        container.workspaceRepository.moveToTrash(other)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.organize!!.related.isEmpty())
        assertTrue("走了的不再勾着", vm.uiState.value.organize!!.picked.isEmpty())
        assertEquals(ArtifactType.TECH_NOTE to emptyList<Long>(), vm.organizeRequest())
    }
}
