package com.dailyprogress.app.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.pxAt
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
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
class DataScreenTest {
    @get:Rule val compose = createComposeRule()

    private class Recorder {
        var back = 0
        var exportJson = 0
        var exportMarkdown = 0
        var import = 0
        var trash = 0
        var cancelImport = 0
        var confirmImport = 0
        var messageShown = 0
        fun actions() = DataActions(
            onBack = { back++ }, onExportJson = { exportJson++ }, onExportMarkdown = { exportMarkdown++ }, onImport = { import++ }, onOpenTrash = { trash++ },
            onCancelImport = { cancelImport++ }, onConfirmImport = { confirmImport++ }, onMessageShown = { messageShown++ },
        )
    }

    private fun show(s: DataUiState = DataUiState(), r: Recorder = Recorder(), fontScale: Float = 1f) {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                DailyProgressTheme { DataContent(s, r.actions()) }
            }
        }
    }

    /** 行里的字在能点的行里，要用未合并的树找 */
    private fun ut(text: String) = compose.onNodeWithText(text, useUnmergedTree = true)

    @Test fun `four rows and what they do`() {
        val r = Recorder()
        show(DataUiState(), r)
        compose.onNodeWithTag("page-data").assertExists()
        compose.onNodeWithText("数据").assertIsDisplayed()
        compose.onNodeWithTag("data-export-json").assertIsDisplayed()
        ut("导出全部数据").assertIsDisplayed()
        ut("计划、进度、记录、成果和对话").assertIsDisplayed()
        compose.onNodeWithTag("data-export-json").performClick()
        compose.onNodeWithTag("data-import").assertIsDisplayed()
        ut("导入数据").assertIsDisplayed()
        ut("用备份文件换掉现在的全部数据").assertIsDisplayed()
        compose.onNodeWithTag("data-import").performClick()
        compose.onNodeWithTag("data-trash").assertIsDisplayed()
        ut("回收站").assertIsDisplayed()
        compose.onNodeWithTag("data-trash").performClick()
        assertEquals(1, r.exportJson)
        assertEquals(1, r.import)
        assertEquals(1, r.trash)
        compose.onNodeWithTag("data-export-markdown").assertIsDisplayed().assertIsNotEnabled()       // 任务 11 才接上
        assertEquals(0, r.exportMarkdown)
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.back)
        compose.onNodeWithTag("data-message").assertDoesNotExist()
    }

    @Test fun `exported says so in green`() {
        val r = Recorder()
        show(DataUiState(message = DataMessage.EXPORTED), r)
        compose.onNodeWithTag("data-message").assertIsDisplayed()
        ut("已导出").assertIsDisplayed()
        assertColour(LightAppColors.onTint, textColorOf(ut("已导出")), "“已导出”的字")
        val notice = compose.onNodeWithTag("data-message").getBoundsInRoot()
        assertColour(LightAppColors.tint, compose.pxAt(notice.left + 3.5.dp, notice.midY), "办成了的提示的底")
    }

    @Test fun `an unrecognised file says so in red`() {
        show(DataUiState(message = DataMessage.UNRECOGNISED))
        ut("文件无法识别").assertIsDisplayed()
        assertColour(LightColors.error, textColorOf(ut("文件无法识别")), "“文件无法识别”的字")
        val notice = compose.onNodeWithTag("data-message").getBoundsInRoot()
        assertColour(LightAppColors.notice, compose.pxAt(notice.left + 3.5.dp, notice.midY), "出了错的提示的底")
    }

    @Test fun `a finished import says so`() {
        show(DataUiState(message = DataMessage.IMPORTED))
        ut("导入完成").assertIsDisplayed()
    }

    @Test fun `a failed import asks for a retry in red`() {
        show(DataUiState(message = DataMessage.IMPORT_FAILED))
        ut("导入没有完成，原来的数据没有变，请重试").assertIsDisplayed()
        assertColour(LightColors.error, textColorOf(ut("导入没有完成，原来的数据没有变，请重试")), "“请重试”的字")
    }

    @Test fun `tapping the message makes it go away`() {
        val r = Recorder()
        show(DataUiState(message = DataMessage.IMPORTED), r)
        compose.onNodeWithTag("data-message").performClick()
        assertEquals(1, r.messageShown)
    }

    @Test fun `import asks first and cancelling does nothing`() {
        val r = Recorder()
        show(DataUiState(confirmImport = true), r)
        compose.onNodeWithText("导入数据？").assertIsDisplayed()
        compose.onNodeWithText("将覆盖当前数据，建议先导出备份").assertIsDisplayed()
        compose.onNodeWithTag("confirm-cancel").performClick()
        assertEquals(1, r.cancelImport)
        assertEquals(0, r.confirmImport)
        assertEquals(0, r.import)
    }

    @Test fun `confirming an import calls back once`() {
        val r = Recorder()
        show(DataUiState(confirmImport = true), r)
        compose.onNodeWithTag("confirm-ok").assertTextEquals("导入").performClick()
        assertEquals(1, r.confirmImport)
    }

    @Test fun `nothing can be started while an import is running`() {
        val r = Recorder()
        show(DataUiState(busy = true), r)
        compose.onNodeWithTag("data-message").assertDoesNotExist()
        for (tag in listOf("data-export-json", "data-import")) compose.onNodeWithTag(tag).assertIsNotEnabled()
        compose.onNodeWithContentDescription("返回").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text the rows and the retry message stay whole`() {
        show(DataUiState(message = DataMessage.IMPORT_FAILED), fontScale = 1.3f)
        for (text in listOf("导出全部数据", "导出工作区 Markdown", "导入数据", "回收站")) assertTrue(text, fitsOnOneLine(ut(text)))
        ut("导入没有完成，原来的数据没有变，请重试").assertIsDisplayed()               // 一整句话，放得下就折行
    }
}
