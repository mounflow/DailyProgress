package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/** 清单行的三种样子：普通；做完的（淡）；今天还没做完的（暖色） */
enum class RowTone { NORMAL, DONE, ATTENTION }

/**
 * 清单的一行：左边可以是状态圆，中间是名字和第二行（第二行后面可以跟一个浅绿小标签），右边是 trailing（数值，或上下两行）。
 * 第二行小字是次要色（subtitleAccent 绿、subtitleError 红）。
 * NORMAL：透明底，名字正文色粗体；DONE：行底 rowDone，名字次要色、中等字重（PRD 4.2“打勾并弱化”）；
 * ATTENTION：暖色底，名字正文色粗体，圆圈用暖色描边（数值的颜色交给 trailing 自己定）。
 * 一行最矮 48dp、圆角 listRowRadius。状态圆只占 statusCircle 宽，它的 48dp 触摸区向四周伸出去，不挤名字。
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    state: ItemState? = null,
    circle: Boolean = false,
    tone: RowTone = RowTone.NORMAL,
    subtitle: String? = null,
    subtitleAccent: Boolean = false,
    subtitleError: Boolean = false,
    subtitleTag: String? = null,
    enabled: Boolean = true,
    onCircleClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    circleTag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val done = tone == RowTone.DONE
    val click = when {
        onLongClick != null -> Modifier.combinedClickable(enabled = enabled, onClick = { onClick?.invoke() }, onLongClick = onLongClick)
        onClick != null -> Modifier.clickable(enabled = enabled, onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.listRowRadius))
            .background(when (tone) { RowTone.NORMAL -> Color.Transparent; RowTone.DONE -> app.rowDone; RowTone.ATTENTION -> app.attention })
            .then(click)
            .heightIn(min = Dimens.listRowMinHeight)
            .padding(horizontal = Dimens.listRowPaddingH, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (circle) {
            Box(Modifier.width(Dimens.statusCircle), contentAlignment = Alignment.Center) {
                Box(Modifier.requiredSize(48.dp)) {
                    CircleCheck(
                        state = state,
                        enabled = enabled,
                        onClick = onCircleClick ?: {},
                        modifier = if (circleTag != null) Modifier.testTag(circleTag) else Modifier,
                        highlight = tone == RowTone.ATTENTION,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (done) FontWeight.W500 else FontWeight.W700),
                color = if (done) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null || subtitleTag != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (subtitle != null) {
                        // 带宽度的后排：先量小标签，排期拿剩下的宽度让位。不然排期一长或字体放大，小标签就被挤没了
                        Text(
                            subtitle,
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (done) FontWeight.W400 else FontWeight.W500),
                            color = when {
                                subtitleError -> scheme.error
                                subtitleAccent -> scheme.primary
                                else -> scheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (subtitleTag != null) {
                        if (subtitle != null) Spacer(Modifier.width(6.dp))
                        MiniTag(subtitleTag)
                    }
                }
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** 清单行右边的数值。accent = true 用绿色；warm = true 是暖色粗体（今天还没做完的数值） */
@Composable
fun RowValue(text: String, modifier: Modifier = Modifier, accent: Boolean = false, warm: Boolean = false) {
    val app = MaterialTheme.appColors
    Text(
        text,
        style = if (warm) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W700) else MaterialTheme.typography.bodyMedium,
        color = when {
            warm -> app.onAttention
            accent -> app.onTint
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        modifier = modifier,
    )
}

/** 清单行右边上下两行：小字标签，下面粗体的值 */
@Composable
fun StackedValue(label: String, value: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    val app = MaterialTheme.appColors
    val colour = if (accent) app.onTint else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, horizontalAlignment = Alignment.End) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colour, maxLines = 1)
        Text(value, style = MaterialTheme.typography.labelLarge, color = colour, maxLines = 1)
    }
}
