package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HeatmapCell
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class DayStampTest {
    @get:Rule val compose = createComposeRule()

    private fun show(mark: DayMark) {
        compose.setContent {
            DailyProgressTheme {
                Box(Modifier.background(MaterialTheme.colorScheme.background)) {
                    DayStamp(mark, Modifier, 48.dp)
                }
            }
        }
    }

    @Test fun `the flower has red petals and a yellow centre`() {
        show(DayMark.FLOWER)
        val node = compose.onNodeWithTag("stamp-flower")
        val half = node.getBoundsInRoot().let { (it.right - it.left) / 2 }
        assertColour(LightAppColors.flowerCenter, compose.px(node, dx = 0.dp, dy = 0.dp), "花心")
        // 正上方那片花瓣的中心在离圆心 0.40 个半径处
        assertColour(LightAppColors.flower, compose.px(node, dx = 0.dp, dy = -(half * 0.40f)), "花瓣")
    }

    @Test fun `the sad face has an outline, two eyes and a frown`() {
        show(DayMark.SAD)
        val node = compose.onNodeWithTag("stamp-sad")
        val half = node.getBoundsInRoot().let { (it.right - it.left) / 2 }
        assertColour(LightAppColors.sadFace, compose.px(node, dx = -(half * 0.84f), dy = 0.dp), "脸的边")
        assertColour(LightAppColors.sadFace, compose.px(node, dx = -(half * 0.30f), dy = -(half * 0.16f)), "眼睛")
        assertColour(LightAppColors.sadFace, compose.px(node, dx = 0.dp, dy = half * 0.23f), "嘴")
    }

    @Test fun `marks follow the states`() {
        assertEquals(DayMark.FLOWER, markOf(HistoryCellState.DONE))
        assertEquals(DayMark.SAD, markOf(HistoryCellState.PARTIAL))
        assertEquals(DayMark.SAD, markOf(HistoryCellState.MISSED))
        assertEquals(DayMark.NONE, markOf(HistoryCellState.EXCLUDED))
        assertEquals(DayMark.NONE, markOf(null as HistoryCellState?))
        val date = LocalDate.of(2026, 12, 1)
        assertEquals(DayMark.NONE, markOf(HeatmapCell(date, 0, 0, false)))
        assertEquals(DayMark.NONE, markOf(HeatmapCell(date, 3, 0, true)))
        assertEquals(DayMark.FLOWER, markOf(HeatmapCell(date, 3, 3, false)))
        assertEquals(DayMark.SAD, markOf(HeatmapCell(date, 3, 2, false)))
        assertEquals(DayMark.NONE, DayMark.NONE.let { DayMark.NONE })
    }
}
