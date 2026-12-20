package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HeatmapCell
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import java.time.LocalDate
import java.time.YearMonth

/** 月历格子的六种样子（设计文档「统计 · 日视图」的表） */
enum class CalendarTone { NONE, MISS, LOW, MID, HIGH, FUTURE }

/** 没有应做项；有应做项但完成不到 25%；25% 起；50% 起；75% 起；未来 */
internal fun calendarTone(cell: HeatmapCell): CalendarTone {
    if (cell.isFuture) return CalendarTone.FUTURE
    if (cell.due == 0) return CalendarTone.NONE
    val ratio = cell.done.toDouble() / cell.due
    return when {
        ratio >= 0.75 -> CalendarTone.HIGH
        ratio >= 0.5 -> CalendarTone.MID
        ratio >= 0.25 -> CalendarTone.LOW
        else -> CalendarTone.MISS
    }
}

/**
 * 月历：周一到周日七列，格子按完成比例分成几档颜色，未来的日子只有一圈淡描边。
 * 选中那天围一圈 onSurface 描边、里面留一圈卡片色；[today] 不为空、又不是选中的那天时，今天围一圈主色描边。
 * testTag：格子 heat-{日期}，星期小格子 heat-weekday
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
                            val tone = calendarTone(cell)
                            val isSelected = cell.date == selected
                            val ringColour = when {
                                isSelected -> scheme.onSurface
                                today != null && cell.date == today -> scheme.primary
                                else -> null
                            }
                            val colour = when (tone) {
                                CalendarTone.NONE -> app.calNone
                                CalendarTone.MISS -> app.calMiss
                                CalendarTone.LOW -> app.calLow
                                CalendarTone.MID -> app.calMid
                                CalendarTone.HIGH -> app.calHigh
                                CalendarTone.FUTURE -> Color.Transparent
                            }
                            val ink = when (tone) {
                                CalendarTone.NONE, CalendarTone.MISS -> scheme.onSurfaceVariant
                                CalendarTone.LOW -> app.onCalLow
                                CalendarTone.MID -> app.onCalMid
                                CalendarTone.HIGH -> scheme.onPrimary
                                CalendarTone.FUTURE -> app.muted
                            }
                            // 从外到内：描边、一圈卡片色的留白、格子
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .testTag("heat-${cell.date}")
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
                                        .then(if (tone == CalendarTone.FUTURE) Modifier.border(1.dp, app.outlineSoft, shape) else Modifier),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("${cell.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = ink)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
