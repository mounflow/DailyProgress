package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HeatmapCell
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import java.time.LocalDate
import java.time.YearMonth

/**
 * 月历（统计 · 日视图）：周一到周日七列。
 * 每天一格：按期完成（应做项全做完）盖一朵小红花，有应做项没做完是伤心表情，没有应做项是素格，未来的日子只有一圈淡描边。
 * 有章的日子把日期缩在左上角；选中那天围一圈 onSurface 描边、里面留一圈卡片色；[today] 不为空、又不是选中的那天时，今天围一圈主色描边。
 * 下面一行图例说明两种章。
 * testTag：格子 heat-{日期}，章 stamp-flower / stamp-sad，图例 stamp-legend，星期小格子 heat-weekday
 */
@Composable
fun HeatmapCalendar(
    month: YearMonth,
    cells: List<HeatmapCell>,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate? = null,
) {
    val byDate = cells.associateBy { it.date }
    val leading = month.atDay(1).dayOfWeek.value - 1
    val total = leading + month.lengthOfMonth()
    val rows = (total + 6) / 7
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val shape = RoundedCornerShape(Dimens.calendarCellRadius)
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            for (label in listOf("一", "二", "三", "四", "五", "六", "日")) {
                // 外面一层只负责和下面的格子同宽同高、留一样的缝
                Box(Modifier.weight(1f).aspectRatio(1f).padding(Dimens.calendarGap / 2)) {
                    Box(Modifier.fillMaxSize().clip(shape).background(app.track).testTag("heat-weekday"), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val index = row * 7 + column
                    val cell = if (index in leading until total) byDate[month.atDay(1).plusDays((index - leading).toLong())] else null
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(Dimens.calendarGap / 2)) {
                        if (cell != null) {
                            val mark = markOf(cell)
                            val isSelected = cell.date == selected
                            val ringColour = when {
                                isSelected -> scheme.onSurface
                                today != null && cell.date == today -> scheme.primary
                                else -> null
                            }
                            val colour = when {
                                cell.isFuture -> Color.Transparent
                                else -> markBackground(mark)
                            }
                            val ink = if (cell.isFuture) app.muted else scheme.onSurface
                            // 从外到内：描边、一圈卡片色的留白、格子
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .testTag("heat-${cell.date}")
                                    .semantics { contentDescription = dayDescription(cell, mark) }
                                    .then(if (cell.isFuture) Modifier else Modifier.clickable { onSelect(cell.date) }),
                            ) {
                                if (ringColour != null) {
                                    Box(Modifier.fillMaxSize().border(2.dp, ringColour, shape))
                                    Box(Modifier.fillMaxSize().padding(2.dp).border(2.dp, app.card, shape))
                                }
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(if (ringColour != null) 4.dp else 0.dp)
                                        .clip(shape)
                                        .background(colour)
                                        .then(if (cell.isFuture) Modifier.border(1.dp, app.outlineSoft, shape) else Modifier),
                                ) {
                                    BoxWithConstraints(Modifier.fillMaxSize()) {
                                        if (mark == DayMark.NONE) {
                                            // 没有章的日子：日期居中，安安静静
                                            Text(
                                                "${cell.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = ink,
                                                modifier = Modifier.align(Alignment.Center),
                                            )
                                        } else {
                                            // 有章的日子：日期缩在左上角，章像贴纸一样盖在右下角
                                            Text(
                                                "${cell.date.dayOfMonth}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.W700),
                                                color = ink,
                                                modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp).testTag("heat-day-${cell.date}"),
                                            )
                                            val stamp = (maxWidth * 0.5f).coerceAtMost(24.dp)
                                            DayStamp(
                                                mark,
                                                Modifier.align(Alignment.BottomEnd).padding(end = 3.dp, bottom = 3.dp).testTag(
                                                    if (mark == DayMark.FLOWER) "heat-flower-${cell.date}" else "heat-sad-${cell.date}",
                                                ),
                                                size = stamp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        StampLegend(Modifier.align(Alignment.CenterHorizontally))
    }
}

private fun dayDescription(cell: HeatmapCell, mark: DayMark): String = when {
    cell.isFuture -> "${cell.date.monthValue}月${cell.date.dayOfMonth}日，还没到"
    mark == DayMark.FLOWER -> "${cell.date.monthValue}月${cell.date.dayOfMonth}日，按期完成"
    mark == DayMark.SAD -> "${cell.date.monthValue}月${cell.date.dayOfMonth}日，未完成"
    else -> "${cell.date.monthValue}月${cell.date.dayOfMonth}日，没有应做项"
}
