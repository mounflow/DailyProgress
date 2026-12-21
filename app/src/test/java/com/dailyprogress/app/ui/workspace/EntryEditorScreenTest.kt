package com.dailyprogress.app.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class EntryEditorScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun state(
        entryId: Long? = null, title: String = "", content: String = "", category: String? = null, tags: List<String> = emptyList(),
        categories: List<String> = emptyList(), allTags: List<String> = emptyList(), draftRestored: Boolean = false, problem: String? = null,
        picker: EntryPicker? = null, confirm: EntryEditorConfirm? = null,
    ) = EntryEditorUiState(
        entryId = entryId, title = title, content = content, category = category, tags = tags, categories = categories, allTags = allTags,
        draftRestored = draftRestored, problem = problem, picker = picker, confirm = confirm,
    )

    private class Recorder {
        /** 页面现在显示的状态。输入框里打进去的字和真的页面一样填回去，不然 String 传值的输入框会把内容同步回空 */
        var current by mutableStateOf(EntryEditorUiState())
        var back = 0
        var closePicker = 0
        var save = 0
        var discard = 0
        var confirm = 0
        var cancel = 0
        var clearCategory = 0
        var content: String? = null
        var title: String? = null
        var category: String? = null
        var addCategory: String? = null
        var toggleTag: String? = null
        var addTag: String? = null
        var pickers = mutableListOf<EntryPicker>()
        fun actions() = EntryEditorActions(
            onBack = { back++ },
            onTitleChange = { title = it; current = current.copy(title = it) },
            onContentChange = { content = it; current = current.copy(content = it) },
            onOpenPicker = { pickers += it }, onClosePicker = { closePicker++ }, onSetCategory = { category = it }, onClearCategory = { clearCategory++ },
            onAddCategory = { addCategory = it }, onToggleTag = { toggleTag = it }, onAddTag = { addTag = it },
            onSave = { save++ }, onDiscardDraft = { discard++ }, onConfirm = { confirm++ }, onCancelConfirm = { cancel++ },
        )
    }

    private fun show(s: EntryEditorUiState, r: Recorder = Recorder(), fontScale: Float = 1f) {
        r.current = s
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                DailyProgressTheme {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { EntryEditorContent(r.current, r.actions()) }
                }
            }
        }
    }

    private fun bottom(n: SemanticsNodeInteraction) = n.getBoundsInRoot().bottom
    private fun top(n: SemanticsNodeInteraction) = n.getBoundsInRoot().top

    @Test fun `a new entry shows the optional title, the body and the three bottom buttons`() {
        show(state())
        compose.onNodeWithTag("page-entry-editor").assertExists()
        compose.onNodeWithText("记录").assertIsDisplayed()
        compose.onNodeWithContentDescription("丢弃草稿").assertDoesNotExist()
        compose.onNodeWithText("标题（可选）").assertIsDisplayed()
        compose.onNodeWithText("写点什么……").assertIsDisplayed()
        compose.onNodeWithText("分类").assertIsDisplayed()
        compose.onNodeWithText("标签").assertIsDisplayed()
        compose.onNodeWithText("保存").assertIsDisplayed()
        compose.onNodeWithTag("entry-discard").assertDoesNotExist()
        // 标题在最上面，正文占中间，三个按钮在正文下面
        assertTrue(bottom(compose.onNodeWithTag("entry-title")) <= top(compose.onNodeWithTag("entry-content")) + 1.dp)
        assertTrue(bottom(compose.onNodeWithTag("entry-content")) <= top(compose.onNodeWithTag("entry-save")) + 1.dp)
    }

    @Test fun `the system back key goes through the same door as the back button`() {
        val r = Recorder()
        show(state(entryId = 5, content = "x"), r)
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
        assertEquals(1, r.back)
    }

    @Test fun `the category and tags buttons open their pickers`() {
        val r = Recorder()
        show(state(content = "x"), r)
        compose.onNodeWithTag("entry-category").performClick()
        compose.onNodeWithTag("entry-tags").performClick()
        assertEquals(listOf(EntryPicker.CATEGORY, EntryPicker.TAGS), r.pickers)
    }

    @Test fun `typing in the title and the body calls back`() {
        val r = Recorder()
        show(state(), r)
        compose.onNodeWithTag("entry-title").performTextInput("标题")
        compose.onNodeWithTag("entry-content").performTextInput("你好")
        assertEquals("标题", r.title)
        assertEquals("你好", r.content)
        // 打进去的字留在输入框里
        compose.onNodeWithTag("entry-title").assertTextEquals("标题")
        compose.onNodeWithTag("entry-content").assertTextEquals("你好")
    }

    @Test fun `the save button calls back`() {
        val r = Recorder()
        show(state(content = "正文"), r)
        compose.onNodeWithTag("entry-save").performClick()
        assertEquals(1, r.save)
    }

    @Test fun `the body lines up with the title text`() {
        show(state())
        // 标题的字在输入框里缩进了 12dp；正文没有框，自己缩进同样的量，两列字才对得齐
        val titleLeft = compose.onNodeWithText("标题（可选）", useUnmergedTree = true).getBoundsInRoot().left
        assertEquals(titleLeft, compose.onNodeWithText("写点什么……", useUnmergedTree = true).getBoundsInRoot().left)
    }

    @Test fun `the count and the reason line up with the title text`() {
        show(state(content = "字".repeat(18000), problem = "写点内容再保存"))
        val titleLeft = compose.onNodeWithText("标题（可选）", useUnmergedTree = true).getBoundsInRoot().left
        assertEquals(titleLeft, compose.onNodeWithText("18000 / 20000").getBoundsInRoot().left)
        assertEquals(titleLeft, compose.onNodeWithText("写点内容再保存").getBoundsInRoot().left)
    }

    @Test fun `no character count is shown far from the limit`() {
        show(state(content = "字".repeat(17999)))
        compose.onNodeWithTag("entry-count").assertDoesNotExist()
    }

    @Test fun `the character count appears near the limit`() {
        show(state(content = "字".repeat(18000)))
        compose.onNodeWithText("18000 / 20000").assertIsDisplayed()
        assertTrue(bottom(compose.onNodeWithTag("entry-content")) <= top(compose.onNodeWithTag("entry-count")) + 1.dp)
    }

    @Test fun `at the limit the count is there and the body still shows everything`() {
        show(state(content = "字".repeat(20000)))
        compose.onNodeWithText("20000 / 20000").assertIsDisplayed()
    }

    @Test fun `a blank entry cannot be saved and shows the reason under the body`() {
        show(state(problem = "写点内容再保存", content = "  "))
        val reason = compose.onNodeWithText("写点内容再保存")
        reason.assertIsDisplayed()
        assertColour(LightColors.error, textColorOf(reason), "原因的字")
        assertTrue(bottom(compose.onNodeWithTag("entry-content")) <= top(reason) && bottom(reason) <= top(compose.onNodeWithTag("entry-save")) + 1.dp)
    }

    @Test fun `a restored draft shows a notice under the title bar`() {
        show(state(title = "草稿", content = "没写完", draftRestored = true))
        val notice = compose.onNodeWithTag("entry-draft-notice")
        compose.onNodeWithText("已恢复上次没写完的记录").assertIsDisplayed()
        assertTrue(top(notice) <= top(compose.onNodeWithTag("entry-title")) + 1.dp)
        assertColour(LightAppColors.notice, compose.px(notice, dx = 10.dp), "恢复提示的底色")
    }

    @Test fun `without a restored draft there is no notice`() {
        show(state(content = "正文"))
        compose.onNodeWithTag("entry-draft-notice").assertDoesNotExist()
    }

    @Test fun `the discard button only appears once there is something to discard`() {
        val r = Recorder()
        show(state(title = "有内容"), r)
        compose.onNodeWithTag("entry-discard").assertIsDisplayed().performClick()
        assertEquals(1, r.discard)
    }

    @Test fun `the category picker lists existing categories and adds a new one`() {
        val r = Recorder()
        show(state(content = "x", picker = EntryPicker.CATEGORY, categories = listOf("技术", "生活"), category = "技术"), r)
        compose.onNodeWithTag("category-技术").assertIsDisplayed()
        compose.onNodeWithTag("category-生活").assertIsDisplayed().performClick()
        assertEquals("生活", r.category)
        assertEquals(1, r.closePicker)
        compose.onNodeWithTag("category-clear").assertIsDisplayed().performClick()
        assertEquals(1, r.clearCategory)
        compose.onNodeWithTag("category-input").performTextInput("读书")
        compose.onNodeWithTag("category-add").performClick()
        assertEquals("读书", r.addCategory)
    }

    @Test fun `adding a new category closes the picker`() {
        val r = Recorder()
        show(state(content = "x", picker = EntryPicker.CATEGORY, categories = listOf("技术")), r)
        compose.onNodeWithTag("category-input").performTextInput("读书")
        compose.onNodeWithTag("category-add").performClick()
        assertEquals("读书", r.addCategory)
        assertEquals(1, r.closePicker)
    }

    @Test fun `a tag that is not on any entry yet still has a chosen chip and can be unticked`() {
        val r = Recorder()
        show(state(content = "x", picker = EntryPicker.TAGS, allTags = listOf("a", "b"), tags = listOf("a", "c")), r)
        compose.onNodeWithTag("chip-c").assertIsSelected().performClick()
        assertEquals("c", r.toggleTag)
        compose.onNodeWithTag("chip-a").assertIsSelected()
    }

    @Test fun `only the chosen category is marked as chosen, and clearing is offered only when one is chosen`() {
        show(state(content = "x", picker = EntryPicker.CATEGORY, categories = listOf("技术", "生活"), category = "技术"))
        compose.onNodeWithTag("category-技术").assertIsSelected()
        compose.onNodeWithTag("category-生活").assertIsNotSelected()
        compose.onNodeWithTag("category-clear").assertIsDisplayed()
    }

    @Test fun `with no category chosen there is no tick and nothing to clear`() {
        show(state(content = "x", picker = EntryPicker.CATEGORY, categories = listOf("技术", "生活")))
        compose.onNodeWithTag("category-技术").assertIsNotSelected()
        compose.onNodeWithTag("category-生活").assertIsNotSelected()
        compose.onNodeWithTag("category-clear").assertDoesNotExist()
    }

    @Test fun `the tag picker toggles existing tags and adds a new one`() {
        val r = Recorder()
        show(state(content = "x", picker = EntryPicker.TAGS, allTags = listOf("a", "b"), tags = listOf("a")), r)
        compose.onNodeWithTag("chip-b").performClick()
        assertEquals("b", r.toggleTag)
        compose.onNodeWithTag("tag-input").performTextInput("c")
        compose.onNodeWithTag("tag-add").performClick()
        assertEquals("c", r.addTag)
        compose.onNodeWithText("最多 10 个标签").assertDoesNotExist()
    }

    @Test fun `the tag picker caps at ten`() {
        val r = Recorder()
        show(state(content = "x", picker = EntryPicker.TAGS, allTags = listOf("a", "b"), tags = (1..10).map { "标签$it" }), r)
        compose.onNodeWithText("最多 10 个标签").assertIsDisplayed()
        compose.onNodeWithTag("tag-add").performClick()
        assertNull(r.addTag)
        compose.onNodeWithTag("tag-input").performTextInput("新的")
        compose.onNodeWithTag("tag-add").performClick()
        assertNull(r.addTag)
    }

    @Test fun `an existing entry is titled 编辑记录 and has no discard button`() {
        show(state(entryId = 5, title = "已有", content = "正文", category = "技术"))
        compose.onNodeWithText("编辑记录").assertIsDisplayed()
        compose.onNodeWithTag("entry-discard").assertDoesNotExist()
        compose.onNodeWithContentDescription("丢弃草稿").assertDoesNotExist()
        compose.onNodeWithText("技术").assertIsDisplayed()      // 分类按钮上写着现在的分类
    }

    @Test fun `the tags button shows how many tags are picked`() {
        show(state(content = "x", tags = listOf("a", "b", "c")))
        compose.onNodeWithText("标签 · 3").assertIsDisplayed()
    }

    @Test fun `leaving an edited entry asks first and cancel keeps the page`() {
        val r = Recorder()
        show(state(entryId = 5, content = "x", confirm = EntryEditorConfirm.LEAVE_EDITED), r)
        compose.onNodeWithText("放弃这次修改？").assertIsDisplayed()
        compose.onNodeWithText("这次改的内容不会保留。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-cancel").assertIsDisplayed()
        compose.onNodeWithTag("confirm-cancel").performClick()
        assertEquals(1, r.cancel)
    }

    @Test fun `confirming a leave calls back once`() {
        val r = Recorder()
        show(state(entryId = 5, content = "x", confirm = EntryEditorConfirm.LEAVE_EDITED), r)
        compose.onNodeWithTag("confirm-ok").assertIsDisplayed()
        compose.onNodeWithTag("confirm-ok").performClick()
        assertEquals(1, r.confirm)
    }

    @Test fun `discarding the draft asks first`() {
        val r = Recorder()
        show(state(content = "x", confirm = EntryEditorConfirm.DISCARD_DRAFT), r)
        compose.onNodeWithText("丢弃草稿？").assertIsDisplayed()
        compose.onNodeWithText("这次写的内容不会保留。").assertIsDisplayed()
        compose.onNodeWithText("取消").assertIsDisplayed()
        compose.onNodeWithTag("confirm-ok").assertIsDisplayed().performClick()
        assertEquals(1, r.confirm)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text the three bottom buttons stay on one row and stay whole`() {
        show(state(category = "问题分析", tags = (1..10).map { "t" }), fontScale = 1.3f)
        val centres = listOf("entry-category", "entry-tags", "entry-save").map { compose.onNodeWithTag(it).getBoundsInRoot().midY }
        assertTrue("三个按钮要在同一行: $centres", centres.max() - centres.min() < 1.dp)
        assertTrue(fitsOnOneLine(compose.onNodeWithText("问题分析", useUnmergedTree = true)))
        assertTrue(fitsOnOneLine(compose.onNodeWithText("标签 · 10", useUnmergedTree = true)))
        assertTrue(fitsOnOneLine(compose.onNodeWithText("保存", useUnmergedTree = true)))
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `a category name that does not fit ends with an ellipsis and the other two buttons stay whole`() {
        show(state(category = "问题分析与解决方案", tags = (1..10).map { "t" }), fontScale = 1.3f)
        val name = textLayoutOf(compose.onNodeWithText("问题分析与解决方案", useUnmergedTree = true))
        assertEquals("分类名只占一行", 1, name.lineCount)
        assertTrue("放不下的分类名要用省略号收尾，而不是被切掉一半", name.isLineEllipsized(0))
        assertTrue(fitsOnOneLine(compose.onNodeWithText("标签 · 10", useUnmergedTree = true)))
        assertTrue(fitsOnOneLine(compose.onNodeWithText("保存", useUnmergedTree = true)))
        compose.onNodeWithTag("entry-save").assertIsDisplayed()
    }
}
