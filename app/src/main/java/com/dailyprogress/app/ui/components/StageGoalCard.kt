package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.StageGoal

/**
 * 阶段目标卡片：标题和完成百分比、累计 / 目标、带时间刻度的进度条、“按时间应到 …”、“目前每天 …”“之后每天 …”（各占一行）。只读，不点。
 * 进度条上的竖线是时间走到哪了；填充超过竖线，就是比截止日期要求的快。
 * [heading] 默认是计划名；放在计划详情页时传 “阶段目标”，因为标题栏已经写着计划名。
 */
@Composable
fun StageGoalCard(goal: StageGoal, modifier: Modifier = Modifier, heading: String = goal.title) {
    val time = Formatting.stageTime(goal)
    val pace = Formatting.stagePace(goal)
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainerHigh)
            .testTag("stage-card")
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                heading,
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                Formatting.stagePercent(goal),
                style = MaterialTheme.typography.titleMedium, color = colors.primary, maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(Formatting.stageNumbers(goal), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp)) {
            Box(
                Modifier.fillMaxWidth().height(10.dp).align(Alignment.Center)
                    .clip(RoundedCornerShape(5.dp)).background(colors.surfaceContainerHighest)
                    .testTag("stage-bar"),
            ) {
                Box(
                    Modifier.fillMaxWidth(goal.progress.toFloat()).fillMaxHeight()
                        .background(colors.primary).testTag("stage-fill"),
                )
            }
            // 竖线的左边缘 = (条宽 − 2dp) × 时间进度，走到头时右边缘正好落在条的末端
            Box(
                Modifier.offset(x = (maxWidth - 2.dp) * goal.timeProgress.toFloat()).width(2.dp).fillMaxHeight()
                    .clip(RoundedCornerShape(1.dp)).background(colors.onSurfaceVariant)
                    .testTag("stage-marker"),
            )
        }
        if (time.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(time, Modifier.testTag("stage-time"), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        // 一句一行：卡片变窄（同时有几个目标）时也不会折行后剩一个字掉到下一行
        pace.forEachIndexed { index, line ->
            Spacer(Modifier.height(if (index == 0) 12.dp else 4.dp))
            Text(line, if (index == 0) Modifier.testTag("stage-pace") else Modifier, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
