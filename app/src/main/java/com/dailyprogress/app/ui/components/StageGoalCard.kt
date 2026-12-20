package com.dailyprogress.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/**
 * 阶段目标卡片，五行：浅绿图标底块加“阶段目标”和计划名、右边的百分比；累计和目标（累计是大数字）；
 * 进度条和时间竖线；时间那一句话（灰色小标签）；细分隔线加每天做多少（一句一行）。
 * [heading] 是计划名那一行，默认是计划名；放在标题栏已经写着计划名的页面（计划详情、阶段目标页）时传 null。
 * [onClick] 不为空时整张卡片能点开（进阶段目标页，看整个目标期的记录），百分比后面带一个箭头；阶段目标页上的卡片不传，点不动。
 * 进度条上的竖线是时间走到哪了；填充超过竖线，就是比截止日期要求的快。
 */
@Composable
fun StageGoalCard(
    goal: StageGoal,
    modifier: Modifier = Modifier,
    heading: String? = goal.title,
    onClick: (() -> Unit)? = null,
) {
    val time = Formatting.stageTime(goal)
    val pace = Formatting.stagePace(goal)
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val numbers = Formatting.stageNumbers(goal)
    val split = numbers.indexOf(" / ")
    AppCard(
        modifier
            .clip(RoundedCornerShape(Dimens.cardRadius))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("stage-card"),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(Dimens.tile).clip(RoundedCornerShape(12.dp)).background(app.tint).testTag("stage-tile"),
                contentAlignment = Alignment.Center,
            ) {
                // 靶心：三个同心圆（material-icons-core 里没有这个图标，自己画）
                Canvas(Modifier.size(20.dp)) {
                    val unit = size.minDimension / 24f
                    val middle = Offset(size.width / 2, size.height / 2)
                    drawCircle(app.onTint, radius = 9f * unit, center = middle, style = Stroke(2f * unit))
                    drawCircle(app.onTint, radius = 5f * unit, center = middle, style = Stroke(2f * unit))
                    drawCircle(app.onTint, radius = 1.6f * unit, center = middle)
                }
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("阶段目标", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
                heading?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                Formatting.stagePercent(goal),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W700),
                color = app.onTint,
                maxLines = 1,
                modifier = Modifier.clip(CircleShape).background(app.tint).padding(horizontal = 11.dp, vertical = 4.dp),
            )
            if (onClick != null) {
                // 这张卡片能点开：箭头告诉人往哪儿点
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "查看整个目标期的记录",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // 累计是大数字，“/ 目标”跟在后面小一号，同一个文字节点
        Text(
            buildAnnotatedString {
                if (split < 0) {
                    append(numbers)
                } else {
                    withStyle(SpanStyle(fontSize = MaterialTheme.typography.headlineSmall.fontSize, fontWeight = FontWeight.W700)) { append(numbers.substring(0, split)) }
                    withStyle(bodySpanStyle(MaterialTheme.typography.bodyMedium)) { append(numbers.substring(split)) }
                }
            },
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
            Box(
                Modifier.fillMaxWidth().height(Dimens.progressBar).align(Alignment.Center)
                    .clip(RoundedCornerShape(4.dp)).background(app.track)
                    .testTag("stage-bar"),
            ) {
                Box(
                    Modifier.fillMaxWidth(goal.progress.toFloat()).fillMaxHeight()
                        .background(scheme.primary).testTag("stage-fill"),
                )
            }
            // 竖线的左边缘 = (条宽 − 2dp) × 时间进度，走到头时右边缘正好落在条的末端
            Box(
                Modifier.offset(x = (maxWidth - 2.dp) * goal.timeProgress.toFloat()).width(2.dp).fillMaxHeight()
                    .clip(RoundedCornerShape(1.dp)).background(scheme.onSurfaceVariant)
                    .testTag("stage-marker"),
            )
        }
        if (time.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.testTag("stage-time").clip(RoundedCornerShape(7.dp)).background(app.chip).padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(time, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.W500), color = scheme.onSurface)
            }
        }
        // 一句一行：卡片变窄（同时有几个目标）时也不会折行后剩一个字掉到下一行
        pace.forEachIndexed { index, line ->
            if (index == 0) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, app.hairline)
                Spacer(Modifier.height(10.dp))
            } else {
                Spacer(Modifier.height(4.dp))
            }
            Text(line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = if (index == 0) Modifier.testTag("stage-pace") else Modifier)
        }
    }
}

@Composable
private fun bodySpanStyle(style: TextStyle): SpanStyle = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant).toSpanStyle()
