package com.dailyprogress.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.ui.theme.appColors

/** 两处热力图共用的取色，四种状态（PRD 3.6）。null 是还没到的日子，和不计入同色 */
@Composable
fun heatColor(state: HistoryCellState?): Color {
    val c = MaterialTheme.appColors
    return when (state) {
        HistoryCellState.DONE -> c.heatDone
        HistoryCellState.PARTIAL -> c.heatPartial
        HistoryCellState.MISSED -> c.heatMissed
        else -> c.heatNone
    }
}
