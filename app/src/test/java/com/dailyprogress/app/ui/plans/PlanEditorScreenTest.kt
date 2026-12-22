package com.dailyprogress.app.ui.plans

import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertTextEquals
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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.domain.stats.PlanValidationError
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import kotlin.math.abs
import kotlin.math.roundToInt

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

    private val labels = listOf("名称", "排期", "记录方式", "单位（可不填）", "每次目标（可不填）", "截止日期", "阶段总量（可不填）")
    private val longForm get() = state(valueType = ValueType.COUNT, endDate = d("2027-01-31"))      // 单位、每次目标、阶段总量都显示

    @Test fun `the form is one card, each field with its label above it`() {
        val s = longForm.copy(title = "背单词", totalTarget = "10000", totalHint = "到 2027年1月31日 共 44 天，平均每天约 227 个")
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions()) } }
        val card = compose.onNodeWithTag("editor-card")
        val c = card.getBoundsInRoot()
        assertEquals(379f, (c.right - c.left).value, 0.01f)                                   // 411 − 16×2
        assertFalse("卡片左上角还是方的", Px.same(LightAppColors.card, compose.px(card, dx = -((c.right - c.left) / 2 - 0.5.dp), dy = -((c.bottom - c.top) / 2 - 0.5.dp))))
        assertColour(LightAppColors.card, compose.px(card, dx = 2.dp, dy = -((c.bottom - c.top) / 2 - 12.dp)), "卡片")
        val field = compose.onNodeWithTag("editor-title").getBoundsInRoot()
        val label = compose.onNodeWithText("名称").getBoundsInRoot()
        assertTrue("标签“名称”不在名称输入框上面: $label / $field", label.bottom <= field.top && abs((label.left - field.left).value) < 0.5f)
        for (text in labels) {
            compose.onNodeWithText(text).performScrollTo()
            val style = textLayoutOf(compose.onNodeWithText(text)).layoutInput.style
            assertEquals(text, 12.sp, style.fontSize)
            assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText(text)), text)
        }
        compose.onNodeWithTag("editor-total-hint").performScrollTo()
        assertEquals(12.sp, textLayoutOf(compose.onNodeWithTag("editor-total-hint")).layoutInput.style.fontSize)
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithTag("editor-total-hint")), "阶段总量的提示")
    }

    @Test fun `the end date shows the date with a clear button`() {
        var cleared = false
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(endDate = d("2027-01-31")), PlanEditorActions(onEndDateChange = { cleared = it == null })) } }
        compose.onNodeWithText("截止日期").assertIsDisplayed()
        compose.onNodeWithText("1月31日").assertIsDisplayed()                                  // 标签和日期是两个节点
        compose.onAllNodesWithText("截止日期：", substring = true).assertCountEquals(0)
        compose.onNodeWithTag("date-clear").performClick()
        assertTrue(cleared)
    }

    @Test fun `an end date that is not set says so and offers no clear button`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(), PlanEditorActions()) } }
        compose.onNodeWithText("截止日期").assertIsDisplayed()
        compose.onNodeWithText("未设置").assertIsDisplayed()
        compose.onNodeWithTag("date-clear").assertDoesNotExist()
        compose.onNodeWithText("未设置").performClick()                                        // 日期本身就是按钮
        compose.onNodeWithTag("date-confirm").assertIsDisplayed()
    }

    @Test fun `a field with an error is red and explains itself underneath`() {
        val s = state(valueType = ValueType.COUNT, errors = listOf(PlanValidationError(PlanField.TITLE, "名称不能为空"))).copy(title = "背单词")
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions()) } }
        assertColour(LightColors.error, textColorOf(compose.onNodeWithText("名称")), "出错的标签")
        assertColour(LightColors.error, compose.px(compose.onNodeWithTag("editor-title"), dy = -23.5.dp), "出错的输入框的边")
        assertTrue("错误说明不在输入框下面", compose.onNodeWithText("名称不能为空").getBoundsInRoot().top >= compose.onNodeWithTag("editor-title").getBoundsInRoot().bottom)
        compose.onNodeWithTag("editor-unit").performScrollTo()
        assertColour(LightAppColors.track, compose.px(compose.onNodeWithTag("editor-unit"), dy = -23.5.dp), "没出错的输入框的底")
    }

    @Test fun `the weekdays are one row of equal pills, and the chosen ones are green with a tick`() {
        var toggled: DayOfWeek? = null
        val s = state(scheduleType = ScheduleType.WEEKLY_DAYS).copy(weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions(onToggleDay = { toggled = it })) } }
        val bounds = DayOfWeek.entries.map { compose.onNodeWithTag("editor-day-${it.name}").getBoundsInRoot() }
        assertEquals("七个胶囊要在同一行", 1, bounds.map { it.top }.toSet().size)
        assertEquals("七个胶囊要一样宽", 1, bounds.map { (it.right - it.left).value.roundToInt() }.toSet().size)
        assertEquals(36f, (bounds[0].bottom - bounds[0].top).value, 0.01f)
        compose.onNodeWithTag("editor-day-MONDAY").assertIsSelected()
        compose.onNodeWithTag("editor-day-TUESDAY").assertIsNotSelected()
        assertColour(LightAppColors.tint, compose.px(compose.onNodeWithTag("editor-day-MONDAY"), dy = 12.dp), "选中的星期")
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("一", useUnmergedTree = true)), "选中的星期的字")
        assertColour(LightAppColors.track, compose.px(compose.onNodeWithTag("editor-day-TUESDAY"), dy = 12.dp), "没选的星期")
        compose.onNodeWithTag("editor-day-TUESDAY").performClick()
        assertEquals(DayOfWeek.TUESDAY, toggled)
    }

    @Test fun `save is a green pill across the form, under the last field`() {
        var saved = 0
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(), PlanEditorActions(onSave = { saved++ })) } }
        val save = compose.onNodeWithTag("editor-save")
        val b = save.getBoundsInRoot()
        assertEquals(351f, (b.right - b.left).value, 0.01f)                                   // 占满卡片里的一行：379 − 14×2
        assertEquals(44f, (b.bottom - b.top).value, 0.01f)
        assertColour(LightColors.primary, compose.px(save, dy = 16.dp), "保存按钮")
        assertColour(LightColors.onPrimary, textColorOf(compose.onNodeWithText("保存", useUnmergedTree = true)), "保存按钮的字")
        assertTrue("保存不在最后一项下面", b.top >= compose.onNodeWithTag("date-field").getBoundsInRoot().bottom)
        save.performClick()
        assertEquals(1, saved)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text no label is cut off and save still sits clear of the bottom`() {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                DailyProgressTheme { PlanEditorContent(longForm, PlanEditorActions()) }
            }
        }
        for (text in labels) {
            compose.onNodeWithText(text).performScrollTo()
            val layout = textLayoutOf(compose.onNodeWithText(text))
            assertTrue("$text 折行了", layout.lineCount == 1)
            assertTrue("$text 被省略了", !layout.isLineEllipsized(0))
        }
        val save = compose.onNodeWithTag("editor-save")
        save.performScrollTo().assertIsDisplayed()
        val rootHeight = with(compose.density) { compose.onRoot().fetchSemanticsNode().size.height.toDp() }
        assertTrue("保存按钮贴到了页面底边: ${save.getBoundsInRoot().bottom} / $rootHeight", save.getBoundsInRoot().bottom <= rootHeight - 12.dp)
    }

    @Test fun `a new plan offers the assistant`() {
        var assist = 0
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(), PlanEditorActions(onAssist = { assist++ })) } }
        val button = compose.onNodeWithTag("plan-editor-assist").performScrollTo().assertIsDisplayed().assertTextEquals("AI 帮我制定")
        // 在“保存”下面
        val save = compose.onNodeWithTag("editor-save").getBoundsInRoot()
        assertTrue("AI 帮我制定在保存下面", button.getBoundsInRoot().top >= save.bottom)
        compose.onNodeWithTag("plan-editor-assist").performClick()
        assertEquals(1, assist)
    }

    @Test fun `an existing plan does not offer the assistant`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state().copy(isNew = false), PlanEditorActions()) } }
        compose.onNodeWithText("编辑计划").assertIsDisplayed()
        compose.onNodeWithTag("plan-editor-assist").assertDoesNotExist()
    }
}
