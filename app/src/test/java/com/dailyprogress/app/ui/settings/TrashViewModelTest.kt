package com.dailyprogress.app.ui.settings

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.TrashUseCases
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class TrashViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private suspend fun deleteEntry(title: String): Long {
        val now = clock.instant()
        val id = container.workspaceRepository.save(WorkspaceEntry(title = title, content = "正文", createdAt = now, updatedAt = now))
        container.workspaceRepository.moveToTrash(id)
        return id
    }

    private suspend fun deleteArtifact(title: String): Long {
        val now = clock.instant()
        val id = container.artifactRepository.save(Artifact(title = title, content = "正文", type = ArtifactType.TECH_NOTE, createdAt = now, updatedAt = now))
        container.artifactRepository.moveToTrash(id)
        return id
    }

    private fun vm(): TrashViewModel {
        val trash = TrashUseCases(container.workspaceRepository, container.artifactRepository, clock)
        return TrashViewModel(trash).also { clock.advance(java.time.Duration.ofDays(3)) }     // 列表里的“还有几天”按现在的时钟算
    }

    @Test fun `the trash is loaded with the day it is seen`() = runTest(main.dispatcher) {
        val id = deleteEntry("删掉的记录")
        val vm = vm()
        assertFalse(vm.uiState.value.loaded)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.loaded)
        assertEquals(listOf(id), vm.uiState.value.state!!.entries.map { it.id })
        assertEquals(clock.instant(), vm.uiState.value.state!!.now)
        assertEquals(27, TrashUseCases.daysLeft(vm.uiState.value.state!!.entries.single().deletedAt!!, vm.uiState.value.state!!.now))
        assertNull(vm.uiState.value.confirm)
    }

    @Test fun `restore and destroy update the list`() = runTest(main.dispatcher) {
        val first = deleteEntry("删掉的记录一")
        val second = deleteEntry("删掉的记录二")
        val artifact = deleteArtifact("删掉的成果")
        val vm = vm()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.state!!.entries.size)

        vm.restoreEntry(first)
        advanceUntilIdle()
        assertEquals(listOf(second), vm.uiState.value.state!!.entries.map { it.id })
        assertEquals("删掉的记录一", container.workspaceRepository.observeEntries().first().single().title)

        vm.requestDestroy(TrashTarget.Entry(second))
        assertEquals(TrashTarget.Entry(second), vm.uiState.value.confirm)
        vm.confirm()
        advanceUntilIdle()
        assertNull(vm.uiState.value.confirm)
        assertTrue(vm.uiState.value.state!!.entries.isEmpty())
        assertEquals(listOf("删掉的记录一"), container.workspaceRepository.observeEntries().first().map { it.title })   // 彻底删除的没有回到列表里，恢复过的还在
        assertEquals(listOf(artifact), vm.uiState.value.state!!.artifacts.map { it.id })

        vm.requestDestroy(TrashTarget.Artifact(artifact))
        vm.confirm()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.state!!.artifacts.isEmpty())
    }

    @Test fun `clear empties both lists`() = runTest(main.dispatcher) {
        deleteEntry("删掉的记录")
        deleteArtifact("删掉的成果")
        val vm = vm()
        advanceUntilIdle()
        vm.requestClear()
        assertEquals(TrashTarget.Clear, vm.uiState.value.confirm)
        vm.cancel()
        assertNull(vm.uiState.value.confirm)
        assertEquals(1, vm.uiState.value.state!!.entries.size)

        vm.requestClear()
        vm.confirm()
        advanceUntilIdle()
        assertNull(vm.uiState.value.confirm)
        assertTrue(vm.uiState.value.state!!.entries.isEmpty())
        assertTrue(vm.uiState.value.state!!.artifacts.isEmpty())
        assertTrue(container.artifactRepository.observeTrash().first().isEmpty())
    }
}
