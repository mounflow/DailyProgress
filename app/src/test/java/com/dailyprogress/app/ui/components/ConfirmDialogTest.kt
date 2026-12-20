package com.dailyprogress.app.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class ConfirmDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `a destructive confirm shows its button in red and calls back`() {
        var confirmed = 0
        compose.setContent { DailyProgressTheme { ConfirmDialog("删除计划？", "会同时删除 2 条执行记录。", "删除", { confirmed++ }, {}, destructive = true) } }
        compose.onNodeWithTag("confirm-ok").performClick()
        assertEquals(1, confirmed)
        assertColour(LightColors.error, textColorOf(compose.onNodeWithText("删除", useUnmergedTree = true)), "删除按钮的字")
    }

    @Test fun `an ordinary confirm shows its button in green`() {
        compose.setContent { DailyProgressTheme { ConfirmDialog("暂停计划？", "从今天起不再出现在今日页。", "暂停", {}, {}) } }
        assertColour(LightColors.primary, textColorOf(compose.onNodeWithText("暂停", useUnmergedTree = true)), "暂停按钮的字")
    }
}
