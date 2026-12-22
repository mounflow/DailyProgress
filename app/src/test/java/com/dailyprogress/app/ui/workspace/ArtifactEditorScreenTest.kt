package com.dailyprogress.app.ui.workspace

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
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
class ArtifactEditorScreenTest {
    @get:Rule val compose = createComposeRule()

    /** 页面：状态可以改，界面要做的事按顺序记在 [got] 里。输入的字、问话和确认跟真的视图模型一样改回去 */
    private inner class Page(first: ArtifactEditorUiState) {
        var state by mutableStateOf(first)
            private set
        val got = ArrayList<String>()

        fun set(change: (ArtifactEditorUiState) -> ArtifactEditorUiState) {
            state = change(state)
        }

        fun show() = compose.setContent {
            DailyProgressTheme {
                ArtifactEditorContent(
                    state,
                    ArtifactEditorActions(
                        onBack = { got += "back" },
                        onTitleChange = { text -> got += "title $text"; set { it.copy(title = text) } },
                        onContentChange = { text -> got += "content $text"; set { it.copy(content = text) } },
                        onSave = { got += "save" },
                        onCancelLeave = { got += "cancelLeave"; set { it.copy(confirmLeave = false) } },
                        onConfirmLeave = { got += "confirmLeave"; set { it.copy(confirmLeave = false, done = true) } },
                    ),
                )
            }
        }
    }

    @Test fun `the fields are shown`() {
        val page = Page(ArtifactEditorUiState(loading = false, title = "输入框的取舍", content = "# 正文\n\n第二段"))
        page.show()
        compose.onNodeWithTag("page-artifact-editor").assertIsDisplayed()
        compose.onNodeWithText("编辑成果").assertIsDisplayed()
        compose.onNodeWithTag("artifact-editor-title").assertTextEquals("输入框的取舍")
        compose.onNodeWithTag("artifact-editor-content").assertTextEquals("# 正文\n\n第二段")
        // 改标题、改正文
        compose.onNodeWithTag("artifact-editor-title").performTextReplacement("新标题")
        compose.onNodeWithTag("artifact-editor-content").performTextReplacement("新的正文")
        compose.runOnIdle { assertEquals(listOf("title 新标题", "content 新的正文"), page.got) }
        // 保存：绿色的胶囊，在最下面
        val save = compose.onNodeWithTag("artifact-editor-save")
        save.assertIsDisplayed().assertIsEnabled().assertTextEquals("保存")
        // 实心绿
        assertColour(LightColors.primary, compose.px(save, dx = (-24).dp, dy = (-8).dp), "保存的底")
        assertTrue("保存比正文低", save.getBoundsInRoot().top >= compose.onNodeWithTag("artifact-editor-content").getBoundsInRoot().bottom - 0.5f.dp)
        save.performClick()
        compose.runOnIdle { assertEquals("save", page.got.last()) }
        // 顶栏返回
        compose.onNodeWithContentDescription("返回").performClick()
        compose.runOnIdle { assertEquals("back", page.got.last()) }
    }

    @Test fun `save is off while the title is blank`() {
        val page = Page(ArtifactEditorUiState(loading = false, title = "   ", content = "正文"))
        page.show()
        compose.onNodeWithTag("artifact-editor-save").assertIsNotEnabled()
        compose.onNodeWithTag("artifact-editor-title").performTextReplacement("有标题了")
        compose.onNodeWithTag("artifact-editor-save").assertIsEnabled()
        compose.onNodeWithTag("artifact-editor-title").performTextReplacement(" ")
        compose.onNodeWithTag("artifact-editor-save").assertIsNotEnabled()
    }

    @Test fun `leaving with changes asks first`() {
        val page = Page(ArtifactEditorUiState(loading = false, title = "旧标题", content = "正文", changed = true))
        page.show()
        compose.onNodeWithText("放弃这次修改？").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.runOnIdle { assertEquals(listOf("back"), page.got) }
        // 视图模型问了：弹出来
        page.set { it.copy(confirmLeave = true) }
        compose.onNodeWithText("放弃这次修改？").assertIsDisplayed()
        compose.onNodeWithText("继续编辑").performClick()
        compose.runOnIdle { assertEquals("cancelLeave", page.got.last()) }
        compose.onNodeWithText("放弃这次修改？").assertDoesNotExist()
        assertEquals("字还在", "正文", page.state.content)
        // 再来一次，这回“放弃”
        compose.onNodeWithContentDescription("返回").performClick()
        page.set { it.copy(confirmLeave = true) }
        compose.onNodeWithText("放弃").performClick()
        compose.runOnIdle { assertEquals("confirmLeave", page.got.last()) }
        assertTrue(page.state.done)
    }

    @Test fun `nothing is shown while loading`() {
        Page(ArtifactEditorUiState(loading = true)).show()
        compose.onNodeWithTag("page-artifact-editor").assertIsDisplayed()
        compose.onNodeWithTag("artifact-editor-title").assertDoesNotExist()
        compose.onNodeWithTag("artifact-editor-save").assertDoesNotExist()
    }
}
