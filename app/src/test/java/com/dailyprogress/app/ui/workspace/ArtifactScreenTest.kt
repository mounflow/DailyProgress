package com.dailyprogress.app.ui.workspace

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.usecase.workspace.ArtifactDetail
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.textColorOf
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class ArtifactScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 21)
    private val saved = LocalDate.of(2026, 12, 20).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant()
    private fun artifact(title: String = "输入框的取舍", content: String = "# 井号也是正文\n\n**粗体** 原样", type: ArtifactType = ArtifactType.PROBLEM_ANALYSIS, savedAt: Instant = saved) =
        Artifact(id = 7, title = title, content = content, type = type, sourceEntryIds = listOf(5L, 3L), createdAt = savedAt.minusSeconds(600), updatedAt = savedAt)

    private fun state(a: Artifact = artifact(), sources: List<Pair<Long, String?>> = listOf(5L to "换回 String 版的输入框", 3L to "另一条"), confirmDelete: Boolean = false, detail: ArtifactDetail? = ArtifactDetail(a, sources)) =
        ArtifactDetailUiState(detail = detail, loading = false, confirmDelete = confirmDelete, today = today)

    private class Recorder {
        var back = 0
        var edit = 0
        var export = 0
        var delete = 0
        var cancelDelete = 0
        val opened = mutableListOf<Long>()
        fun actions() = ArtifactActions(
            onBack = { back++ }, onExport = { export++ }, onDelete = { delete++ }, onConfirmDelete = { delete++ }, onCancelDelete = { cancelDelete++ }, onOpenEntry = { opened += it },
            onEdit = { edit++ },
        )
    }

    private fun show(s: ArtifactDetailUiState, r: Recorder = Recorder(), fontScale: Float = 1f) {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                DailyProgressTheme { ArtifactContent(s, r.actions()) }
            }
        }
    }

    /** 来源的行在能点的卡片里，要用未合并的树找 */
    private fun u(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun ut(text: String) = compose.onNodeWithText(text, useUnmergedTree = true)

    @Test fun `the card shows the title, type, date and body`() {
        show(state())
        compose.onNodeWithTag("page-artifact").assertExists()
        compose.onNodeWithText("成果").assertIsDisplayed()
        u("artifact-name").assertTextEquals("输入框的取舍")
        u("artifact-meta").assertTextEquals("问题分析与解决方案 · 12月20日")
        u("artifact-sources-title").assertTextEquals("来源：2 条记录")
        // 正文按 Markdown 排版：井号、星号不显示成字
        u("artifact-body").assertExists()
        compose.onNodeWithTag("markdown-0").assertTextEquals("井号也是正文")
        compose.onNodeWithTag("markdown-1").assertTextEquals("粗体 原样")
        compose.onNodeWithTag("artifact-edit").assertIsDisplayed()
        compose.onNodeWithTag("artifact-export").assertIsDisplayed()
        compose.onNodeWithTag("artifact-delete").assertIsDisplayed()
    }

    @Test fun `the body is rendered as markdown`() {
        show(state(artifact(content = "## 小标题\n\n- 第一项\n\n```\nval x = 1\n```\n\n**结论**：先做 `x`。")))
        compose.onNodeWithTag("markdown-0").assertTextEquals("小标题")
        compose.onNodeWithTag("markdown-1").assertTextEquals("• 第一项")
        compose.onNodeWithTag("markdown-2").assertTextEquals("val x = 1")
        compose.onNodeWithTag("markdown-3").assertTextEquals("结论：先做 x。")
        // 没有把标记原样显示出来
        compose.onNodeWithText("## 小标题", useUnmergedTree = true).assertDoesNotExist()
        // 行内的粗体还是粗的
        val spans = textLayoutOf(compose.onNodeWithTag("markdown-3")).layoutInput.text.spanStyles
        assertEquals(listOf(0 until 2, 6 until 7), spans.map { it.start until it.end })
        assertEquals(FontWeight.W700, spans[0].item.fontWeight)
        assertEquals(FontFamily.Monospace, spans[1].item.fontFamily)
    }

    @Test fun `edit leads to the editor`() {
        val r = Recorder()
        show(state(), r)
        compose.onNodeWithTag("artifact-edit").assertIsDisplayed().performClick()
        assertEquals(1, r.edit)
        // 三个胶囊一样宽，排在一行
        val edit = compose.onNodeWithTag("artifact-edit").getBoundsInRoot()
        val export = compose.onNodeWithTag("artifact-export").getBoundsInRoot()
        val delete = compose.onNodeWithTag("artifact-delete").getBoundsInRoot()
        assertEquals(edit.top.value, export.top.value, 0.5f)
        assertEquals(edit.top.value, delete.top.value, 0.5f)
        assertEquals(edit.right.value, export.left.value - 8f, 0.5f)
        assertEquals(export.right.value, delete.left.value - 8f, 0.5f)
        assertEquals(edit.right.value - edit.left.value, delete.right.value - delete.left.value, 0.5f)
    }

    @Test fun `the save date carries the year when it is not this year`() {
        show(state(artifact(savedAt = LocalDate.of(2025, 12, 20).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant())))
        u("artifact-meta").assertTextEquals("问题分析与解决方案 · 2025年12月20日")
    }

    @Test fun `the date is when it was last saved, not when it was created`() {
        val created = LocalDate.of(2025, 12, 31).atTime(23, 30).atZone(ZoneId.systemDefault()).toInstant()
        show(state(artifact(savedAt = saved).copy(createdAt = created)))
        u("artifact-meta").assertTextEquals("问题分析与解决方案 · 12月20日")
    }

    @Test fun `sources open their entries and a deleted source says so`() {
        val r = Recorder()
        show(state(sources = listOf(5L to "换回 String 版的输入框", 3L to null)), r)
        compose.onNodeWithTag("artifact-source-5").assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(listOf(5L), r.opened)
        compose.onNodeWithTag("artifact-source-3").assertIsDisplayed().assertIsNotEnabled()
        ut("来源记录已删除").assertIsDisplayed()
        compose.onNodeWithTag("artifact-source-3").performClick()
        assertEquals(listOf(5L), r.opened)
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `no sources means no source line`() {
        show(state(sources = emptyList()))
        compose.onNodeWithTag("artifact-sources-title").assertDoesNotExist()
        compose.onNodeWithText("来源记录已删除").assertDoesNotExist()
    }

    @Test fun `one source is one record`() {
        show(state(sources = listOf(5L to "换回 String 版的输入框")))
        u("artifact-sources-title").assertTextEquals("来源：1 条记录")
    }

    @Test fun `export and delete call back and delete is red`() {
        val r = Recorder()
        show(state(), r)
        compose.onNodeWithTag("artifact-export").assertIsDisplayed().performClick()
        compose.onNodeWithTag("artifact-delete").assertIsDisplayed().performClick()
        assertEquals(1, r.export)
        assertEquals(1, r.delete)
        assertColour(LightColors.error, textColorOf(ut("删除")), "删除的字")
    }

    @Test fun `delete asks first and confirming calls back once`() {
        val r = Recorder()
        show(state(confirmDelete = true), r)
        compose.onNodeWithText("删除这个成果？").assertIsDisplayed()
        compose.onNodeWithText("30 天内可以在回收站恢复。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-cancel").performClick()
        assertEquals(1, r.cancelDelete)
        assertEquals(0, r.delete)
        compose.onNodeWithTag("confirm-ok").assertTextEquals("删除").performClick()
        assertEquals(1, r.delete)
    }

    @Test fun `a missing artifact says so and offers nothing but back`() {
        val r = Recorder()
        show(ArtifactDetailUiState(loading = false, today = today), r)
        compose.onNodeWithText("这个成果不在了").assertIsDisplayed()
        compose.onNodeWithTag("artifact-edit").assertDoesNotExist()
        compose.onNodeWithTag("artifact-export").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `nothing is said while the artifact is still loading`() {
        show(ArtifactDetailUiState(today = today))
        compose.onNodeWithText("这个成果不在了").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text the buttons stay whole`() {
        show(state(), fontScale = 1.3f)
        for (label in listOf("编辑", "导出", "删除")) assertTrue(label, fitsOnOneLine(ut(label)))
    }
}
