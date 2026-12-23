package com.dailyprogress.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HeatmapCell
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.ui.theme.appColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 日历格子上盖的章（PRD 3.6、3.7、5.3）：按期完成是小红花，没按期完成是伤心表情 */
enum class DayMark { FLOWER, SAD, NONE }

/** 计划自己的日历（计划详情热力图、阶段目标月历）：完成 → 花，部分完成/未完成 → 伤心，其他不盖章 */
fun markOf(state: HistoryCellState?): DayMark = when (state) {
    HistoryCellState.DONE -> DayMark.FLOWER
    HistoryCellState.PARTIAL, HistoryCellState.MISSED -> DayMark.SAD
    else -> DayMark.NONE
}

/** 统计的月历：和应做项一样多算按期完成（小红花），有应做项但没做够是伤心表情，没有应做项或还没到不盖章 */
fun markOf(cell: HeatmapCell): DayMark = when {
    cell.isFuture || cell.due == 0 -> DayMark.NONE
    cell.done >= cell.due -> DayMark.FLOWER
    else -> DayMark.SAD
}

@Composable
fun markBackground(mark: DayMark): Color = when (mark) {
    DayMark.FLOWER -> MaterialTheme.appColors.calDone
    DayMark.SAD -> MaterialTheme.appColors.calMiss
    DayMark.NONE -> MaterialTheme.appColors.calNone
}

/**
 * 盖在日历格子上的小红花或伤心表情。用 Canvas 画，任意大小都清楚（阶段目标的格子只有 12dp 也认得出）。
 * 小红花：五片红花瓣、黄色花心；伤心表情：圆脸、两只眼睛、向上弯的嘴。
 */
@Composable
fun DayStamp(mark: DayMark, modifier: Modifier = Modifier, size: Dp? = 24.dp) {
    if (mark == DayMark.NONE) return
    val colors = MaterialTheme.appColors
    val label = if (mark == DayMark.FLOWER) "按期完成" else "未完成"
    Canvas(modifier.then(if (size != null) Modifier.size(size) else Modifier).semantics { contentDescription = label }.testTag(if (mark == DayMark.FLOWER) "stamp-flower" else "stamp-sad")) {
        val r = this.size.minDimension / 2f
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        if (mark == DayMark.FLOWER) {
            val petalRadius = r * 0.34f
            val petalDistance = r * 0.40f
            for (i in 0 until 5) {
                val angle = -PI / 2 + i * 2 * PI / 5
                val at = Offset(cx + (cos(angle) * petalDistance).toFloat(), cy + (sin(angle) * petalDistance).toFloat())
                drawCircle(colors.flower, radius = petalRadius, center = at)
            }
            drawCircle(colors.flowerCenter, radius = r * 0.25f, center = Offset(cx, cy))
            drawCircle(Color.White.copy(alpha = 0.45f), radius = r * 0.07f, center = Offset(cx - r * 0.07f, cy - r * 0.07f))
        } else {
            val stroke = maxOf(1.dp.toPx(), r * 0.13f)
            drawCircle(colors.sadFace, radius = r * 0.84f, center = Offset(cx, cy), style = Stroke(width = stroke))
            val eye = r * 0.11f
            drawCircle(colors.sadFace, radius = eye, center = Offset(cx - r * 0.30f, cy - r * 0.16f))
            drawCircle(colors.sadFace, radius = eye, center = Offset(cx + r * 0.30f, cy - r * 0.16f))
            val frown = Path().apply {
                moveTo(cx - r * 0.34f, cy + r * 0.36f)
                quadraticBezierTo(cx, cy + r * 0.10f, cx + r * 0.34f, cy + r * 0.36f)
            }
            drawPath(frown, colors.sadFace, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
    }
}

/** 图例：小红花 = 按期完成，伤心表情 = 未完成。日历卡片上放一行，短小不占地方 */
@Composable
fun StampLegend(modifier: Modifier = Modifier, compact: Boolean = false) {
    val icon = if (compact) 12.dp else 14.dp
    Row(modifier.testTag("stamp-legend"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayStamp(DayMark.FLOWER, size = icon)
        Text("按期完成", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(if (compact) 2.dp else 4.dp))
        DayStamp(DayMark.SAD, size = icon)
        Text("未完成", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
