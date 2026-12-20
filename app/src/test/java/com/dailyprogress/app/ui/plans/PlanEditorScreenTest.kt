package com.dailyprogress.app.ui.plans

import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.graphics.Insets
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.domain.stats.PlanValidationError
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanEditorScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun state(
        scheduleType: ScheduleType = ScheduleType.DAILY,
        valueType: ValueType = ValueType.NONE,
        endDate: java.time.LocalDate? = null,
        errors: List<PlanValidationError> = emptyList(),
        notice: String? = null,
    ) = PlanEditorUiState(isNew = true, loading = false, notFound = false, title = "", scheduleType = scheduleType,
        weekDays = emptySet(), timesPerWeek = "", valueType = valueType, unit = "", target = "", endDate = endDate,
        totalTarget = "", reactivate = false, errors = errors, notice = notice, formError = null, saved = false)

    @Test fun `weekly days shows the weekday chips and weekly times shows the times field`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(scheduleType = ScheduleType.WEEKLY_DAYS), PlanEditorActions()) } }
        compose.onNodeWithText("新建计划").assertIsDisplayed()
        compose.onNodeWithTag("editor-day-MONDAY").assertIsDisplayed()
        compose.onNodeWithTag("editor-times").assertDoesNotExist()
        compose.onNodeWithTag("editor-unit").assertDoesNotExist()
        compose.onNodeWithTag("editor-target").assertDoesNotExist()
    }

    @Test fun `weekly times shows the times field and no weekday chips`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(scheduleType = ScheduleType.WEEKLY_TIMES), PlanEditorActions()) } }
        compose.onNodeWithTag("editor-times").assertIsDisplayed()
        compose.onNodeWithTag("editor-day-MONDAY").assertDoesNotExist()
    }

    @Test fun `a count plan with an end date shows unit, target, and the stage total`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(valueType = ValueType.COUNT, endDate = d("2027-01-31")), PlanEditorActions()) } }
        compose.onNodeWithTag("editor-unit").assertExists()
        compose.onNodeWithTag("editor-target").assertExists()
        compose.onNodeWithTag("editor-total-target").assertExists()
        compose.onNodeWithTag("editor-total-hint").assertDoesNotExist()      // 没填总量时没有提示
    }

    @Test fun `the stage total field says how much that is per day`() {
        val hint = "到 2027年1月31日 共 44 天，平均每天约 227 个"
        val s = state(valueType = ValueType.COUNT, endDate = d("2027-01-31")).copy(totalTarget = "10000", totalHint = hint)
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions()) } }
        compose.onNodeWithTag("editor-total-hint").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(hint).assertIsDisplayed()
        // 提示在输入框下面
        val field = compose.onNodeWithTag("editor-total-target").getBoundsInRoot()
        val h = compose.onNodeWithTag("editor-total-hint").getBoundsInRoot()
        assertTrue("提示要在输入框下面: $h / $field", h.top >= field.bottom)
    }

    @Test fun `a duration plan shows the target but no unit field and no stage total without an end date`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(valueType = ValueType.DURATION), PlanEditorActions()) } }
        compose.onNodeWithTag("editor-target").assertExists()
        compose.onNodeWithTag("editor-unit").assertDoesNotExist()
        compose.onNodeWithTag("editor-total-target").assertDoesNotExist()
    }

    @Test fun `field errors, the notice, and the form error are shown`() {
        val s = state(
            valueType = ValueType.COUNT,
            errors = listOf(
                PlanValidationError(PlanField.TITLE, "名称不能为空"),
                PlanValidationError(PlanField.TARGET, "每次目标要大于 0"),
            ),
            notice = "已去掉截止日期，阶段总量随之清空",
        ).copy(formError = "计划不存在")
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions()) } }
        compose.onNodeWithText("名称不能为空").assertIsDisplayed()
        compose.onNodeWithText("每次目标要大于 0").assertIsDisplayed()
        compose.onNodeWithText("已去掉截止日期，阶段总量随之清空").assertIsDisplayed()
        compose.onNodeWithText("计划不存在").assertIsDisplayed()
    }

    @Test fun `choosing a schedule, a day, and save calls back`() {
        var schedule: ScheduleType? = null
        var day: DayOfWeek? = null
        var saved = 0
        val s = state(scheduleType = ScheduleType.WEEKLY_DAYS)
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions(onScheduleTypeChange = { schedule = it }, onToggleDay = { day = it }, onSave = { saved++ })) } }
        compose.onNodeWithTag("editor-schedule-WEEKLY_TIMES").performClick()
        assertEquals(ScheduleType.WEEKLY_TIMES, schedule)
        compose.onNodeWithTag("editor-day-MONDAY").performClick()
        assertEquals(DayOfWeek.MONDAY, day)
        compose.onNodeWithTag("editor-save").performClick()
        assertEquals(1, saved)
    }

    @Test
    fun `the save button can be scrolled above the keyboard`() {
        val longForm = state(valueType = ValueType.COUNT, endDate = d("2027-01-31"))     // 单位、每次目标、阶段总量都显示
        compose.setContent { DailyProgressTheme { PlanEditorContent(longForm, PlanEditorActions()) } }
        val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val imeHeight = 400.dp
        val imeHeightPx = with(compose.density) { imeHeight.roundToPx() }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeightPx))
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        compose.waitForIdle()

        val save = compose.onNodeWithTag("editor-save")
        save.performScrollTo()
        val rootHeight = with(compose.density) { compose.onRoot().fetchSemanticsNode().size.height.toDp() }
        val keyboardTop = rootHeight - imeHeight
        assertTrue("保存按钮在键盘下面: ${save.getBoundsInRoot().bottom} > $keyboardTop", save.getBoundsInRoot().bottom <= keyboardTop + 1.dp)
    }

}
