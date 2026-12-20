package com.dailyprogress.app.ui.today

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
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
class TaskDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `the labels sit above the title and the date`() {
        compose.setContent { DailyProgressTheme { TaskDialog(TaskFormState(null, "", d("2026-12-19"), null), onTitleChange = {}, onDateChange = {}, onSave = {}, onDismiss = {}) } }
        assertEquals(17.sp, textLayoutOf(compose.onNodeWithText("添加临时任务")).layoutInput.style.fontSize)
        assertTrue("“任务标题”不在输入框上面", compose.onNodeWithText("任务标题").getBoundsInRoot().bottom <= compose.onNodeWithTag("task-title").getBoundsInRoot().top)
        assertTrue("“日期”不在日期上面", compose.onNodeWithText("日期").getBoundsInRoot().bottom <= compose.onNodeWithTag("date-field").getBoundsInRoot().top)
        compose.onNodeWithText("12月19日").assertIsDisplayed()                                // 标签和日期是两个节点
        compose.onAllNodesWithText("日期：", substring = true).assertCountEquals(0)
        compose.onNodeWithTag("date-clear").assertDoesNotExist()
    }
}
