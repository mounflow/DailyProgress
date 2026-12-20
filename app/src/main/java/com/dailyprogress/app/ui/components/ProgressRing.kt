package com.dailyprogress.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/** 进度环：外径 ringSize、线宽 ringStroke，从顶上顺时针画 percent%；环里写“N%”。读屏读“完成 N%” */
@Composable
fun ProgressRing(percent: Int, modifier: Modifier = Modifier) {
    val track = MaterialTheme.appColors.track
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier.size(Dimens.ringSize).semantics { contentDescription = "完成 $percent%" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Dimens.ringStroke.toPx()
            val radius = (size.minDimension - stroke) / 2
            val centre = Offset(size.width / 2, size.height / 2)
            drawCircle(track, radius, centre, style = Stroke(stroke))
            drawArc(
                color = primary,
                startAngle = -90f,
                sweepAngle = percent.coerceIn(0, 100) * 3.6f,
                useCenter = false,
                topLeft = Offset(centre.x - radius, centre.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text("$percent%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.appColors.onTint)
    }
}
