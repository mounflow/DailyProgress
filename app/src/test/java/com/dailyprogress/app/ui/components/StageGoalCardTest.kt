package com.dailyprogress.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.StageGoal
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class StageGoalCardTest {
    @get:Rule val compose = createComposeRule()

    private val goal = StageGoal(1, "俯卧撑", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)

    private fun show(g: StageGoal) {
        compose.setContent { DailyProgressTheme { StageGoalCard(g, Modifier.padding(16.dp)) } }
    }

    @Test fun `the card shows the goal, where it stands, and how much per day`() {
        show(goal)
        listOf("俯卧撑", "23.5%", "2350 / 10000 个", "按时间应到 19% · 还剩 295 天", "目前每天 34 个，之后每天 26 个就能完成").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test fun `the bar fills to the progress and marks where time says it should be`() {
        show(goal)
        fun width(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().let { it.right - it.left }
        fun middle(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().let { (it.left + it.right) / 2 }
        assertEquals(0.235f, (width("stage-fill") / width("stage-bar")), 0.01f)
        val bar = compose.onNodeWithTag("stage-bar").getBoundsInRoot()
        assertEquals((70.0 / 365).toFloat(), ((middle("stage-marker") - bar.left) / width("stage-bar")), 0.01f)
    }

    @Test fun `a finished goal that fell short shows the result and nothing about time`() {
        show(goal.copy(done = 9200.0, elapsedDays = 365, status = PlanStatus.ENDED))
        compose.onNodeWithText("共完成 9200 个，是目标的 92%").assertIsDisplayed()
        compose.onNodeWithTag("stage-time").assertDoesNotExist()
        compose.onNodeWithText("92%").assertIsDisplayed()
    }

    @Test fun `a finished goal that was reached says so`() {
        show(goal.copy(done = 10000.0, elapsedDays = 365, status = PlanStatus.ENDED))
        compose.onNodeWithText("目标已达成").assertIsDisplayed()
        compose.onNodeWithText("100%").assertIsDisplayed()
        compose.onNodeWithTag("stage-pace").assertDoesNotExist()
    }

    @Test fun `a card can take a heading in place of the plan title`() {
        // 计划详情页的标题栏已经写着计划名
        compose.setContent { DailyProgressTheme { StageGoalCard(goal, Modifier.padding(16.dp), heading = "阶段目标") } }
        compose.onNodeWithText("阶段目标").assertIsDisplayed()
        compose.onNodeWithText("俯卧撑").assertDoesNotExist()
        compose.onNodeWithText("23.5%").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `a long title and a duration goal fit on a narrow screen with large text`() {
        val longName = "每天坚持做俯卧撑锻炼上肢力量争取一年之内完成一万 个".padEnd(50, '好')
        val g = StageGoal(1, longName, ValueType.DURATION, null, 2720.0, 6000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(compose.density.density, fontScale = 1.3f)) {
                DailyProgressTheme { StageGoalCard(g, Modifier.padding(16.dp)) }
            }
        }
        compose.onNodeWithTag("stage-card").assertIsDisplayed()
        compose.onNodeWithText("45 小时 20 分钟 / 100 小时").assertIsDisplayed()
        compose.onNodeWithText("目前每天 39 分钟，之后每天 12 分钟就能完成").assertIsDisplayed()
        // 所有文字都在卡片里，没有被挤出边界
        val card = compose.onNodeWithTag("stage-card").getBoundsInRoot()
        listOf("45 小时 20 分钟 / 100 小时", "按时间应到 19% · 还剩 295 天", "目前每天 39 分钟，之后每天 12 分钟就能完成", "45.3%").forEach { text ->
            val b = compose.onNodeWithText(text).getBoundsInRoot()
            assertTrue("$text 被挤出卡片: $b / $card", b.left >= card.left && b.right <= card.right && b.bottom <= card.bottom)
        }
    }
}
