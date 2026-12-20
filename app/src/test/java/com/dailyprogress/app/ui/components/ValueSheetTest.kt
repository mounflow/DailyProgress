package com.dailyprogress.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.midX
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.assertTextWhole
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.Dimens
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class ValueSheetTest {
    @get:Rule val compose = createComposeRule()

    private val day = d("2026-12-19")
    @Composable
    private fun page(state: ValueSheetState) {
        DailyProgressTheme { ValueSheetContent(state, onInput = {}, onSave = {}, onQuick = {}, onFillTarget = {}, onClear = {}) }
    }
    private fun show(state: ValueSheetState) = compose.setContent { page(state) }
    private fun height(n: SemanticsNodeInteraction) = n.getBoundsInRoot().let { (it.bottom - it.top).value }
    private fun sheet(valueType: ValueType, unit: String, target: Double?, hasRecord: Boolean = false, input: String = "", error: String? = null) =
        ValueSheetState(1, day, if (valueType == ValueType.DURATION) "阅读" else "背单词", valueType, unit, target, hasRecord, input, error)

    @Test fun `the title is followed by the target only when there is one`() {
        show(sheet(ValueType.DURATION, "分钟", 30.0))
        compose.onNodeWithText("目标 30 分钟").assertIsDisplayed()
        val style = textLayoutOf(compose.onNodeWithText("目标 30 分钟")).layoutInput.style
        assertEquals(12.sp, style.fontSize)
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("目标 30 分钟")), "目标那一行")
        assertTrue("目标那一行不在标题右边", compose.onNodeWithTag("value-target").getBoundsInRoot().left >= compose.onNodeWithText("阅读").getBoundsInRoot().right)
        assertEquals(22.sp, textLayoutOf(compose.onNodeWithText("阅读")).layoutInput.style.fontSize)
    }

    @Test fun `without a target there is no target line`() {
        show(sheet(ValueType.DURATION, "分钟", target = null))
        compose.onNodeWithTag("value-target").assertDoesNotExist()
        compose.onNodeWithText("目标", substring = true).assertDoesNotExist()
    }

    @Test fun `the input is a tall grey box with the number large in the middle and the unit after it`() {
        show(sheet(ValueType.COUNT, "个", 50.0, input = "20"))
        val box = compose.onNodeWithTag("value-box")
        val b = box.getBoundsInRoot()
        assertEquals(Dimens.sheetInputHeight.value, (b.bottom - b.top).value, 0.01f)
        assertColour(LightAppColors.track, compose.px(box, dx = -((b.right - b.left) / 2 - 20.dp)), "输入框的底")
        val input = compose.onNodeWithTag("value-input").getBoundsInRoot()
        val unit = compose.onNodeWithText("个").getBoundsInRoot()
        assertTrue("单位没有跟在数字后面: $input / $unit", unit.left >= input.right && abs((unit.midY - input.midY).value) < 3f)
        // “数字 + 单位”这一组在框里左右居中
        assertTrue("数字没有居中", abs((b.midX - (input.left + unit.right) / 2).value) < 1.5f)
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("个")), "单位")
    }

    @Test fun `the quick button that matches the number typed is the one that stands out`() {
        show(sheet(ValueType.DURATION, "分钟", target = null, input = "30"))
        assertEquals(36f, height(compose.onNodeWithTag("value-quick-30")), 0.01f)
        assertColour(LightAppColors.tint, compose.px(compose.onNodeWithTag("value-quick-30"), dy = 12.dp), "选中的快捷按钮")
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("30 分钟", useUnmergedTree = true)), "选中的快捷按钮的字")
        for (m in listOf(15, 45, 60)) {
            assertColour(LightAppColors.track, compose.px(compose.onNodeWithTag("value-quick-$m"), dy = 12.dp), "没选中的快捷按钮")
            assertColour(LightColors.onSurface, textColorOf(compose.onNodeWithText("$m 分钟", useUnmergedTree = true)), "没选中的快捷按钮的字")
        }
    }

    @Test fun `fill comes before save on one row, and clear sits alone below in red`() {
        show(sheet(ValueType.COUNT, "个", 50.0, hasRecord = true, input = "20"))
        val fill = compose.onNodeWithTag("value-fill").getBoundsInRoot()
        val save = compose.onNodeWithTag("value-save").getBoundsInRoot()
        val clear = compose.onNodeWithTag("value-clear").getBoundsInRoot()
        assertTrue("记满目标不在保存左边: $fill / $save", fill.right <= save.left && abs((fill.top - save.top).value) < 0.01f)
        assertEquals(44f, (save.bottom - save.top).value, 0.01f)
        assertColour(LightAppColors.tint, compose.px(compose.onNodeWithTag("value-fill"), dy = 15.dp), "记满目标")
        assertColour(LightColors.primary, compose.px(compose.onNodeWithTag("value-save"), dy = 15.dp), "保存")
        assertTrue("清除没有单独占一行: $clear / $save", clear.top >= save.bottom)
        assertColour(LightColors.error, textColorOf(compose.onNodeWithText("清除", useUnmergedTree = true)), "清除的字")
    }

    @Test
    @Config(qualifiers = "w320dp-h891dp-xxhdpi")
    fun `on a 320dp screen the quick buttons fall back to two rows`() {
        show(sheet(ValueType.DURATION, "分钟", target = null))
        val tops = mutableSetOf<Dp>()
        for (m in listOf(15, 30, 45, 60)) {
            compose.onNodeWithTag("value-quick-$m").assertIsDisplayed()
            val b = compose.onNodeWithTag("value-quick-$m").getBoundsInRoot()
            assertTrue("$m 分钟按钮太窄: ${b.right - b.left}", (b.right - b.left) >= 64.dp)
            assertEquals("$m 分钟的字折行了", 1, textLayoutOf(compose.onNodeWithText("$m 分钟", useUnmergedTree = true)).lineCount)
            assertTextWhole(compose.onNodeWithText("$m 分钟", useUnmergedTree = true))
            tops += b.top
        }
        assertEquals("窄屏上四个快捷按钮应当排成两行", 2, tops.size)
    }

    @Test fun `an error is spelled out under the input in red`() {
        show(sheet(ValueType.COUNT, "个", 50.0, input = "0", error = "数值要大于 0"))
        assertColour(LightColors.error, textColorOf(compose.onNodeWithText("数值要大于 0")), "错误提示")
        assertTrue("错误提示不在输入框下面", compose.onNodeWithTag("value-error").getBoundsInRoot().top >= compose.onNodeWithTag("value-box").getBoundsInRoot().bottom)
    }
}
