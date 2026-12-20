package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.midY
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetsTest {
    @get:Rule val compose = createComposeRule()

    @Composable private fun page(content: @Composable () -> Unit) = DailyProgressTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) { content() } }
    private fun width(n: SemanticsNodeInteraction) = n.getBoundsInRoot().let { (it.right - it.left).value }
    private fun height(n: SemanticsNodeInteraction) = n.getBoundsInRoot().let { (it.bottom - it.top).value }

    @Test fun `a card is white, rounded, and pads its content by 14dp`() {
        compose.setContent { page { AppCard(Modifier.width(200.dp).testTag("card")) { Box(Modifier.size(10.dp).testTag("probe")) } } }
        val card = compose.onNodeWithTag("card")
        val c = card.getBoundsInRoot()
        val halfW = (c.right - c.left) / 2
        val halfH = (c.bottom - c.top) / 2
        assertFalse("左上角还是方的", Px.same(LightAppColors.card, compose.px(card, dx = -(halfW - 0.5.dp), dy = -(halfH - 0.5.dp))))
        assertColour(LightAppColors.card, compose.px(card, dx = 2.dp), "卡片里面")
        val p = compose.onNodeWithTag("probe").getBoundsInRoot()
        assertEquals(14f, (p.left - c.left).value, 0.01f)
        assertEquals(14f, (p.top - c.top).value, 0.01f)
    }

    @Test fun `a section title is bold with an optional small line on the right`() {
        compose.setContent { page { SectionTitle("本周目标", Modifier.width(300.dp), trailing = "2 个") } }
        val title = compose.onNodeWithText("本周目标")
        val style = textLayoutOf(title).layoutInput.style
        assertEquals(15.sp, style.fontSize); assertEquals(FontWeight.W700, style.fontWeight)
        val t = title.getBoundsInRoot()
        val trailing = compose.onNodeWithText("2 个").getBoundsInRoot()
        assertTrue(trailing.left >= t.right)
        assertEquals(300f, (trailing.right - t.left).value, 0.01f)              // 一个靠左、一个靠右
    }

    @Test fun `a round icon button is 38dp across and takes taps 48dp across`() {
        var clicks = 0
        compose.setContent { page { RoundIconButton(Icons.Filled.Settings, "设置", { clicks++ }, Modifier.testTag("b")) } }
        val b = compose.onNodeWithTag("b")
        assertEquals(38f, width(b), 0.01f); assertEquals(38f, height(b), 0.01f)
        assertColour(LightAppColors.card, compose.px(b, dx = 17.dp), "圆底")
        // 圆的左边缘外面 4dp：在 48dp 的触摸区里
        b.performTouchInput { click(Offset(-4.dp.toPx(), centerY)) }
        compose.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test fun `pill buttons come in four looks, 44dp tall, and take taps 48dp tall`() {
        var clicks = 0
        compose.setContent {
            page {
                Column {
                    PillButton("编辑", { clicks++ }, Modifier.testTag("solid"), PillKind.SOLID)
                    PillButton("记满", { clicks++ }, Modifier.testTag("tonal"), PillKind.TONAL)
                    PillButton("暂停", { clicks++ }, Modifier.testTag("outline"), PillKind.OUTLINE)
                    PillButton("删除", { clicks++ }, Modifier.testTag("danger"), PillKind.DANGER)
                }
            }
        }
        for (tag in listOf("solid", "tonal", "outline", "danger")) assertEquals(44f, height(compose.onNodeWithTag(tag)), 0.01f)
        assertColour(LightColors.primary, compose.px(compose.onNodeWithTag("solid"), dx = 30.dp), "实心")
        assertColour(LightAppColors.tint, compose.px(compose.onNodeWithTag("tonal"), dx = 30.dp), "浅绿")
        assertColour(LightAppColors.card, compose.px(compose.onNodeWithTag("outline"), dx = 30.dp), "描边")
        assertColour(LightColors.onPrimary, textColorOf(compose.onNodeWithText("编辑", useUnmergedTree = true)), "实心按钮的字")
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("记满", useUnmergedTree = true)), "浅绿按钮的字")
        assertColour(LightColors.error, textColorOf(compose.onNodeWithText("删除", useUnmergedTree = true)), "红字按钮的字")
        compose.onNodeWithTag("solid").performTouchInput { click(Offset(centerX, bottom + 1.5.dp.toPx())) }   // 下边缘外面 1.5dp
        compose.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test fun `the progress ring shows its share and draws it from the top`() {
        compose.setContent { page { ProgressRing(25, Modifier.testTag("ring")) } }
        compose.onNodeWithText("25%").assertIsDisplayed()
        compose.onNodeWithTag("ring").assertContentDescriptionEquals("完成 25%")
        assertColour(LightColors.primary, compose.px(compose.onNodeWithTag("ring"), dy = -19.5.dp), "环的顶上")
        assertColour(LightAppColors.track, compose.px(compose.onNodeWithTag("ring"), dy = 19.5.dp), "环的底下")
    }

    @Test fun `a segmented control marks the chosen option with a white pill`() {
        var chosen: Int? = null
        val options = listOf(SegmentOption("日", "seg-day"), SegmentOption("周", "seg-week"), SegmentOption("月", "seg-month"))
        compose.setContent { page { SegmentedControl(options, 1, { chosen = it }, Modifier.width(300.dp).testTag("seg")) } }
        compose.onNodeWithTag("seg-week").assertIsSelected()
        compose.onNodeWithTag("seg-day").assertIsNotSelected()
        assertColour(LightAppColors.card, compose.px(compose.onNodeWithTag("seg-week"), dy = -14.dp), "选中项")
        assertColour(LightAppColors.track, compose.px(compose.onNodeWithTag("seg-day"), dy = -14.dp), "没选中的一项")
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("周", useUnmergedTree = true)), "选中项的字")
        assertEquals(40f, height(compose.onNodeWithTag("seg")), 0.01f)                   // 整条控件高 40dp
        compose.onNodeWithTag("seg-month").performClick()
        assertEquals(2, chosen)
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text on a narrow screen segment labels are never cut off`() {
        val density = compose.density.density
        val options = listOf(SegmentOption("每日", "s1"), SegmentOption("每周固定星期", "s2"), SegmentOption("每周 N 次", "s3"))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                page { SegmentedControl(options, 1, {}, Modifier.width(300.dp)) }
            }
        }
        for (label in listOf("每日", "每周固定星期", "每周 N 次")) {
            val layout = textLayoutOf(compose.onNodeWithText(label, useUnmergedTree = true))
            assertTrue("$label 折成三行以上", layout.lineCount <= 2)
            for (i in 0 until layout.lineCount) assertTrue("$label 第 $i 行被省略了", !layout.isLineEllipsized(i))
        }
    }

    @Test fun `an empty state explains in the secondary colour and offers a solid pill`() {
        var created = 0
        compose.setContent { page { EmptyState("还没有计划。", "新建计划", { created++ }, Modifier.testTag("empty")) } }
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("还没有计划。")), "说明")
        assertColour(LightColors.onPrimary, textColorOf(compose.onNodeWithText("新建计划", useUnmergedTree = true)), "按钮")
        compose.onNodeWithText("新建计划").performClick()
        assertEquals(1, created)
    }

    @Test fun `a list row puts the circle, the name, and the value in their places`() {
        compose.setContent { page { AppCard { ListRow("背单词", Modifier.testTag("row"), state = ItemState.MISSED, circle = true, circleTag = "c", subtitle = "每天", subtitleTag = "阶段 45%", trailing = { RowValue("50 个") }) } } }
        val row = compose.onNodeWithTag("row")
        assertTrue(height(row) >= 48f - 0.01f)
        val name = compose.onNodeWithText("背单词", useUnmergedTree = true).getBoundsInRoot()
        val value = compose.onNodeWithText("50 个", useUnmergedTree = true).getBoundsInRoot()
        val r = row.getBoundsInRoot()
        // 状态圆占 24dp，再隔 10dp 才是名字；数值靠右，离行的右边缘 12dp
        assertEquals(46f, (name.left - r.left).value, 0.5f)
        assertTrue((r.right - value.right).value in 11.5f..12.5f)
        assertColour(LightColors.onSurface, textColorOf(compose.onNodeWithText("背单词", useUnmergedTree = true)), "名字")
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("50 个", useUnmergedTree = true)), "数值")
        compose.onNodeWithTag("c").assertHasClickAction()
        // 第二行后面的小标签：绿字，和第二行在同一行、排在它右边
        val schedule = compose.onNodeWithText("每天", useUnmergedTree = true).getBoundsInRoot()
        val mini = compose.onNodeWithText("阶段 45%").getBoundsInRoot()
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("阶段 45%")), "小标签的字")
        assertTrue("小标签没有排在第二行右边: $schedule / $mini", mini.left >= schedule.right && abs((mini.midY - schedule.midY).value) < 3f)
    }

    @Test fun `a stacked value is a small label over a bold number, green when asked`() {
        compose.setContent { page { StackedValue("本周", "2/2", Modifier.testTag("v"), accent = true) } }
        compose.onNodeWithText("本周").assertIsDisplayed()
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("2/2")), "数值")
        assertTrue(compose.onNodeWithText("2/2").getBoundsInRoot().top >= compose.onNodeWithText("本周").getBoundsInRoot().bottom - 1.dp)
    }

    @Test fun `a value can be warm for something still open today`() {
        compose.setContent { page { RowValue("20/50 个", Modifier.testTag("v"), warm = true) } }
        assertColour(LightAppColors.onAttention, textColorOf(compose.onNodeWithText("20/50 个")), "暖色数值")
        assertEquals(FontWeight.W700, textLayoutOf(compose.onNodeWithText("20/50 个")).layoutInput.style.fontWeight)
    }

    @Test fun `a mini tag and a stat tile look the part`() {
        compose.setContent { page { Column { MiniTag("阶段 45%", Modifier.testTag("tag")); Spacer(Modifier.height(10.dp)); StatTile("累计完成", "1 次", Modifier.width(150.dp).testTag("tile")) } } }
        assertColour(LightAppColors.tint, compose.px(compose.onNodeWithTag("tag"), dy = -8.dp), "小标签的底")
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("阶段 45%")), "小标签的字")
        assertEquals(28.sp, textLayoutOf(compose.onNodeWithText("1 次")).layoutInput.style.fontSize)
    }
}
