package com.dailyprogress.app.ui.workspace

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.model.EntryDraft
import com.dailyprogress.app.testutil.FakeSettingsRepository
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
class EntryEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
    private lateinit var container: AppContainer
    private val settings = FakeSettingsRepository()

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private val repo get() = container.workspaceRepository
    private fun vm(entryId: Long? = null) = EntryEditorViewModel(entryId, repo, settings, clock)
    private fun state(vm: EntryEditorViewModel) = vm.uiState.value
    private suspend fun entries() = repo.observeEntries().first()
    private suspend fun seed(): Long {
        val now = clock.instant()
        return repo.save(WorkspaceEntry(title = "原标题", content = "原正文", category = "技术", tags = listOf("旧标签"), createdAt = now, updatedAt = now))
    }

    @Test fun `a new entry restores the draft and says so`() = runTest(main.dispatcher) {
        settings.draft.value = EntryDraft(title = "草稿标题", content = "没写完的话", category = "技术", tags = listOf("a"))
        val vm = vm()
        advanceUntilIdle()
        assertEquals("草稿标题", state(vm).title)
        assertEquals("没写完的话", state(vm).content)
        assertEquals("技术", state(vm).category)
        assertEquals(listOf("a"), state(vm).tags)
        assertTrue(state(vm).draftRestored)
        assertTrue(state(vm).hasContent)
    }

    @Test fun `a new entry with no draft starts empty`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        assertEquals("", state(vm).content)
        assertFalse(state(vm).draftRestored)
        assertFalse(state(vm).hasContent)
    }

    @Test fun `typing stores the draft half a second later, and saving clears it`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("写了一半")
        advanceTimeBy(499)
        assertTrue(settings.writes.isEmpty())
        advanceTimeBy(1)
        runCurrent()               // advanceTimeBy 不跑正好落在新时刻上的任务
        assertEquals(listOf(EntryDraft(content = "写了一半")), settings.writes)

        vm.onTitleChange("标题")
        vm.save()
        advanceUntilIdle()
        assertTrue(state(vm).done)
        val stored = entries().single()
        assertEquals("标题", stored.title)
        assertEquals("写了一半", stored.content)
        assertEquals(clock.instant(), stored.createdAt)
        assertEquals(EntryDraft(), settings.draft.value)
    }

    @Test fun `nothing is stored while the user keeps typing`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("a")
        advanceTimeBy(400)
        vm.onContentChange("ab")
        advanceTimeBy(400)
        vm.onContentChange("abc")
        advanceTimeBy(400)          // 离最后一次输入才过了 400 毫秒
        assertTrue(settings.writes.isEmpty())
        advanceTimeBy(200)
        assertEquals(listOf(EntryDraft(content = "abc")), settings.writes)
    }

    @Test fun `clearing everything clears the stored draft`() = runTest(main.dispatcher) {
        settings.draft.value = EntryDraft(content = "旧的")
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("")
        advanceTimeBy(600)
        assertEquals(EntryDraft(), settings.draft.value)
    }

    @Test fun `blank content cannot be saved and says why`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onTitleChange("只有标题")
        vm.save()
        advanceUntilIdle()
        assertEquals("写点内容再保存", state(vm).problem)
        assertFalse(state(vm).done)
        assertTrue(entries().isEmpty())
        vm.onContentChange("  ")
        assertEquals("写点内容再保存", state(vm).problem)
        vm.onContentChange("现在有了")
        assertNull(state(vm).problem)
    }

    @Test fun `a valid new entry is saved with cleaned fields`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onTitleChange("  标题 ")
        vm.onContentChange(" 正文 ")
        vm.addCategory(" 分类 ")
        vm.addTag(" a "); vm.addTag(" a "); vm.toggleTag("b")
        vm.save()
        advanceUntilIdle()
        val stored = entries().single()
        assertEquals("标题", stored.title)
        assertEquals(" 正文 ", stored.content)
        assertEquals("分类", stored.category)
        assertEquals(listOf("a", "b"), stored.tags)
        assertEquals(clock.instant(), stored.createdAt)
        assertEquals(clock.instant(), stored.updatedAt)
    }

    @Test fun `discarding the draft empties the form and the draft`() = runTest(main.dispatcher) {
        settings.draft.value = EntryDraft(title = "草稿", content = "没写完")
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("又写了一点")
        vm.discardDraft()
        advanceUntilIdle()
        assertEquals("", state(vm).title)
        assertEquals("", state(vm).content)
        assertFalse(state(vm).draftRestored)
        assertFalse(state(vm).hasContent)
        assertEquals(EntryDraft(), settings.draft.value)
        advanceTimeBy(1000)
        assertEquals(EntryDraft(), settings.draft.value)      // 丢弃以后不会再把清空前的内容存回去
        // 丢弃之前还挂着一个“500 毫秒后存草稿”的定时：它不能再到点写一次
        assertEquals(listOf(EntryDraft()), settings.writes.filter { it.isEmpty })
    }

    @Test fun `editing loads the entry and never touches the draft`() = runTest(main.dispatcher) {
        val id = seed()
        settings.draft.value = EntryDraft(content = "别人的草稿")
        val vm = vm(id)
        advanceUntilIdle()
        assertFalse(state(vm).loading)
        assertEquals("原标题", state(vm).title)
        assertEquals("原正文", state(vm).content)
        assertEquals("技术", state(vm).category)
        assertEquals(listOf("旧标签"), state(vm).tags)
        assertFalse(state(vm).draftRestored)
        vm.onContentChange("改过的正文")
        advanceTimeBy(5000)
        assertTrue(settings.writes.isEmpty())
        assertEquals(EntryDraft(content = "别人的草稿"), settings.draft.value)
    }

    @Test fun `saving an edit keeps the entry and its created time`() = runTest(main.dispatcher) {
        val id = seed()
        val created = repo.get(id)!!.createdAt
        clock.advance(java.time.Duration.ofHours(1))
        val vm = vm(id)
        advanceUntilIdle()
        vm.onTitleChange("新标题")
        vm.save()
        advanceUntilIdle()
        assertTrue(state(vm).done)
        assertEquals(1, entries().size)
        assertEquals("新标题", repo.get(id)!!.title)
        assertEquals(created, repo.get(id)!!.createdAt)
    }

    @Test fun `an entry that is not there any more says so`() = runTest(main.dispatcher) {
        val vm = vm(99)
        advanceUntilIdle()
        assertTrue(state(vm).notFound)
    }

    @Test fun `leaving an edited entry asks first only when something changed`() = runTest(main.dispatcher) {
        val id = seed()
        val vm = vm(id)
        advanceUntilIdle()
        vm.requestLeave()
        assertNull(state(vm).confirm)
        assertTrue(state(vm).done)                 // 没改过：直接走

        val edited = vm(id)
        advanceUntilIdle()
        edited.onTitleChange("改了")
        edited.requestLeave()
        assertEquals(EntryEditorConfirm.LEAVE_EDITED, state(edited).confirm)
        edited.cancelConfirm()
        assertNull(state(edited).confirm)
        assertFalse(state(edited).done)
        edited.requestLeave()
        edited.confirm()
        assertTrue(state(edited).done)
        assertEquals("原标题", repo.get(id)!!.title)     // 放弃了，没有存
    }

    @Test fun `leaving a new entry never asks`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("随手记的")
        vm.requestLeave()
        assertNull(state(vm).confirm)
        advanceUntilIdle()
        assertTrue(state(vm).done)
        // 最后打的字离上一次输入还不到 500 毫秒：走之前现在就存下来，不等定时
        assertEquals(EntryDraft(content = "随手记的"), settings.draft.value)
    }

    @Test fun `leaving an unchanged new entry leaves no draft behind`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.requestLeave()
        advanceUntilIdle()
        assertTrue(state(vm).done)
        assertEquals(listOf(EntryDraft()), settings.writes)
    }

    @Test fun `tapping save twice in a row only saves one entry`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("正文")
        vm.save()
        vm.save()
        advanceUntilIdle()
        assertEquals(1, entries().size)
    }

    @Test fun `saving an entry that is gone closes the page instead of crashing`() = runTest(main.dispatcher) {
        val id = seed()
        val vm = vm(id)
        advanceUntilIdle()
        repo.destroy(id)
        vm.onTitleChange("改了")
        vm.save()
        advanceUntilIdle()
        assertTrue(state(vm).notFound)
        assertFalse(state(vm).done)
    }

    @Test fun `confirming a discard closes the question and empties the form`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("不要了")
        vm.requestDiscard()
        assertEquals(EntryEditorConfirm.DISCARD_DRAFT, state(vm).confirm)
        vm.cancelConfirm()
        assertEquals("不要了", state(vm).content)
        vm.requestDiscard()
        vm.confirm()
        assertEquals("", state(vm).content)
        assertNull(state(vm).confirm)
    }

    @Test fun `input is capped at the limits`() = runTest(main.dispatcher) {
        val vm = vm()
        advanceUntilIdle()
        vm.onContentChange("字".repeat(EntryRules.MAX_CONTENT + 1))
        assertEquals(EntryRules.MAX_CONTENT, state(vm).content.length)
        vm.onTitleChange("题".repeat(EntryRules.MAX_TITLE + 5))
        assertEquals(EntryRules.MAX_TITLE, state(vm).title.length)
        repeat(12) { vm.addTag("标签$it") }
        assertEquals(EntryRules.MAX_TAGS, state(vm).tags.size)
        assertEquals(listOf("标签0", "标签1", "标签2", "标签3", "标签4", "标签5", "标签6", "标签7", "标签8", "标签9"), state(vm).tags)
        vm.toggleTag("x".repeat(EntryRules.MAX_TAG_LENGTH + 3))
        assertEquals(EntryRules.MAX_TAGS, state(vm).tags.size)
        vm.toggleTag("标签0")
        assertEquals(9, state(vm).tags.size)
        vm.toggleTag("y".repeat(EntryRules.MAX_TAG_LENGTH + 3))
        assertEquals(EntryRules.MAX_TAG_LENGTH, state(vm).tags.last().length)
        vm.addCategory("类".repeat(EntryRules.MAX_CATEGORY + 3))
        assertEquals(EntryRules.MAX_CATEGORY, state(vm).category!!.length)
        vm.addTag("  ")
        assertEquals(10, state(vm).tags.size)
    }

    @Test fun `toggles, picks and limits call back into the state`() = runTest(main.dispatcher) {
        seed()
        val vm = vm()
        advanceUntilIdle()
        assertEquals(listOf("技术"), state(vm).categories)
        assertEquals(listOf("旧标签"), state(vm).allTags)
        vm.addCategory("读书")
        assertEquals("读书", state(vm).category)
        vm.clearCategory()
        assertNull(state(vm).category)
        vm.toggleTag("旧标签")
        assertEquals(listOf("旧标签"), state(vm).tags)
        vm.toggleTag("旧标签")
        assertTrue(state(vm).tags.isEmpty())
    }
}
