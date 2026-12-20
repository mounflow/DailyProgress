package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.textColorOf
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class StageGoalCardTest {
    @get:Rule val compose = createComposeRule()

    private val goal = StageGoal(1, "俯卧撑", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
    private val longName = "每天坚持做俯卧撑锻炼上肢力量争取一年之内完成一万 个".padEnd(50, '好')
    private val reading = StageGoal(1, longName, ValueType.DURATION, null, 2720.0, 6000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)

    // 真实的两处卡片都能点。能点的卡片在语义上合并成一点，文字节点要到 useUnmergedTree 的那棵树里才找得到自己
    private fun show(g: StageGoal, onClick: (() -> Unit)? = {}) {
        compose.setContent { DailyProgressTheme { StageGoalCard(g, Modifier.padding(16.dp), onClick = onClick) } }
    }

    private fun text(text: String) = compose.onNode(hasText(text), useUnmergedTree = true)
    private fun tag(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun chevron() = compose.onNode(hasContentDescription("查看整个目标期的记录"), useUnmergedTree = true)

    /** 大字号下显示一张给定宽度的卡片 */
    private fun showLarge(g: StageGoal, cardWidth: androidx.compose.ui.unit.Dp, onClick: (() -> Unit)? = {}) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(compose.density.density, fontScale = 1.3f)) {
                DailyProgressTheme { StageGoalCard(g, Modifier.padding(16.dp).width(cardWidth), onClick = onClick) }
            }
        }
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        text(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun SemanticsNodeInteraction.width() = getBoundsInRoot().let { it.right - it.left }

    /**
     * 这行字完整显示，而且整个落在卡片里。
     * 不用 hasVisualOverflow：它拿文字自己的宽度和排版时可用的最大宽度比，单行文字永远算“溢出”，测不出真被裁的情况。
     * 这里看的是每一行的两端都在文字自己的范围里、没有被省略、行数没被高度截掉；
     * 再量没被裁的边界（getBoundsInRoot 会被卡片的圆角裁掉，量出来永远在卡片里）。
     */
    private fun assertWholeInside(text: String) {
        val layout = layoutOf(text)
        assertFalse("$text 高度不够，行被截掉了", layout.didOverflowHeight)
        for (i in 0 until layout.lineCount) {
            assertFalse("$text 第 $i 行被省略了", layout.isLineEllipsized(i))
            assertTrue("$text 第 $i 行伸出了自己的范围: ${layout.getLineRight(i)} > ${layout.size.width}", layout.getLineRight(i) <= layout.size.width + 0.5f)
            assertTrue("$text 第 $i 行伸到了左边外面", layout.getLineLeft(i) >= -0.5f)
        }
        // 文字自己的宽度不能比它在屏幕上占的位置宽，宽出去的部分会被裁（比如被外面的小格子挤掉）
        val node = text(text).getBoundsInRoot()
        val nodeWidth = with(compose.density) { (node.right - node.left).toPx() }
        assertTrue("$text 比自己的位置宽，伸出去的部分会被裁: ${layout.size.width} > $nodeWidth", layout.size.width <= nodeWidth + 1f)
        val b = text(text).getUnclippedBoundsInRoot()
        val card = tag("stage-card").getBoundsInRoot()
        assertTrue("$text 被挤出卡片: $b / $card", b.left >= card.left && b.right <= card.right && b.bottom <= card.bottom && b.top >= card.top)
    }

    @Test fun `the card shows the goal, where it stands, and how much per day`() {
        show(goal)
        listOf("俯卧撑", "23.5%", "2350 / 10000 个", "按时间应到 19% · 还剩 295 天", "目前每天 34 个", "之后每天 26 个就能完成").forEach {
            text(it).assertIsDisplayed()
        }
    }

    @Test fun `the bar fills to the progress and marks where time says it should be`() {
        show(goal)
        assertEquals(0.235f, (tag("stage-fill").width() / tag("stage-bar").width()), 0.01f)
        val bar = tag("stage-bar").getBoundsInRoot()
        val marker = tag("stage-marker").getBoundsInRoot()
        assertEquals((70.0 / 365).toFloat(), (((marker.left + marker.right) / 2 - bar.left) / (bar.right - bar.left)), 0.01f)
    }

    @Test fun `a finished goal that fell short shows the result and nothing about time`() {
        show(goal.copy(done = 9200.0, elapsedDays = 365, status = PlanStatus.ENDED))
        text("共完成 9200 个，是目标的 92%").assertIsDisplayed()
        tag("stage-time").assertDoesNotExist()
        text("92%").assertIsDisplayed()
    }

    @Test fun `a goal that expired while paused reads like a finished one`() {
        show(goal.copy(elapsedDays = 365, status = PlanStatus.PAUSED, deadlinePassed = true))
        text("今天是最后一天").assertDoesNotExist()
        text("共完成 2350 个，是目标的 24%").assertIsDisplayed()
    }

    @Test fun `a finished goal that was reached says so`() {
        show(goal.copy(done = 10000.0, elapsedDays = 365, status = PlanStatus.ENDED))
        text("目标已达成").assertIsDisplayed()
        text("100%").assertIsDisplayed()
        tag("stage-pace").assertDoesNotExist()
    }

    @Test fun `by default the card says it is a stage goal and names the plan`() {
        show(goal)
        text("阶段目标").assertIsDisplayed()
        text("俯卧撑").assertIsDisplayed()
    }

    @Test fun `the card can drop the plan title when the title bar already shows it`() {
        compose.setContent { DailyProgressTheme { StageGoalCard(goal, Modifier.padding(16.dp), heading = null) } }
        text("阶段目标").assertIsDisplayed()
        text("俯卧撑").assertDoesNotExist()
        text("23.5%").assertIsDisplayed()
    }

    @Test fun `the accumulated amount is big and the target small, in one piece of text`() {
        show(goal)
        val spans = layoutOf("2350 / 10000 个").layoutInput.text.spanStyles
        assertEquals(2, spans.size)
        assertEquals(28.sp, spans[0].item.fontSize)
        assertEquals(14.sp, spans[1].item.fontSize)
    }

    @Test fun `the percentage sits in a tinted badge and the icon in a tinted tile`() {
        show(goal)
        // 百分比上面那一小条是胶囊自己的内边距
        assertColour(LightAppColors.tint, compose.px(text("23.5%"), dy = -9.dp), "百分比胶囊")
        assertColour(LightAppColors.tint, compose.px(tag("stage-tile"), dx = 15.dp), "图标底块")
        assertColour(LightAppColors.onTint, textColorOf(text("23.5%")), "百分比的字")
    }

    @Test fun `the sentence about time sits in a grey chip`() {
        show(goal)
        assertColour(LightAppColors.chip, compose.px(tag("stage-time"), dy = -9.dp), "时间小标签")
        assertColour(LightColors.onSurface, textColorOf(text("按时间应到 19% · 还剩 295 天")), "小标签里的字")
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `a long title and a duration goal fit on a narrow screen with large text`() {
        showLarge(reading, 328.dp)                                        // 360 − 16×2：只有一张卡片时的宽度
        tag("stage-card").assertIsDisplayed()
        listOf("45 小时 20 分钟 / 100 小时", "按时间应到 19% · 还剩 295 天", "目前每天 39 分钟", "之后每天 12 分钟就能完成", "45.3%").forEach {
            text(it).assertIsDisplayed()
            assertWholeInside(it)
        }
        // 标题只有一行，放不下就省略
        val title = text(longName)
        assertEquals(1, layoutOf(longName).lineCount)
        assertTrue(layoutOf(longName).hasVisualOverflow)                 // 50 个字，确实被省略了
        assertWholeInside("45.3%")
        title.getBoundsInRoot()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `each pace sentence keeps its own line in a card of the width used when there are several goals`() {
        // 今日页有两张卡片时每张 272dp 宽（360 − 16×2 − 56）
        showLarge(goal, 272.dp)
        // 两句各占一行，不会折行后剩一个字掉到下一行
        listOf("目前每天 34 个", "之后每天 26 个就能完成", "按时间应到 19% · 还剩 295 天").forEach {
            assertEquals("$it 折行了", 1, layoutOf(it).lineCount)
            assertWholeInside(it)
        }
        tag("stage-pace").assertIsDisplayed()
    }

    @Test fun `a card that can open the goal page shows a chevron and calls back`() {
        var opened = 0
        show(goal, onClick = { opened++ })
        chevron().assertIsDisplayed()
        tag("stage-card").assertHasClickAction().performClick()
        assertEquals(1, opened)
    }

    @Test fun `a card that opens nothing has no chevron and cannot be tapped`() {
        show(goal, onClick = null)
        chevron().assertDoesNotExist()
        tag("stage-card").assertHasNoClickAction()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `the chevron sits right of the percentage and stays inside the card`() {
        showLarge(goal, 272.dp)                                  // 今日页有两张卡片时每张的宽度
        assertWholeInside("23.5%")
        val percent = text("23.5%").getBoundsInRoot()
        val chevron = chevron().getUnclippedBoundsInRoot()
        assertTrue("箭头没有排在百分比右边: $percent / $chevron", chevron.left >= percent.right && chevron.right <= tag("stage-card").getBoundsInRoot().right)
    }
}
