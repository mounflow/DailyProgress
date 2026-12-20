package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.GoalMonth
import com.dailyprogress.app.domain.stats.HistoryCellState
import java.time.LocalDate

private val MonthGap = 8.dp                 // 一行里月历之间的距离
private val RowGap = 12.dp                  // 月历行之间的距离
private const val PER_ROW = 4               // 一行放几个月历
private val WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 整个目标期的热力图，按月排：一行 4 个月历，周一到周日 7 列。只看，不能点。
 * 格宽跟着可用宽度走，4 个月历正好铺满。目标期里的每一天都有一格：今天及之前按状态上色（和计划详情页的热力图相同），
 * 还没到的日子和不计入画成同一种最淡的格子，这样看得出剩下多大一片。今天那一格外面加一圈边框。
 */
@Composable
fun MonthGrid(months: List<GoalMonth>, today: LocalDate, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.testTag("goal-grid")) {
        val pitch = (maxWidth - MonthGap * (PER_ROW - 1)) / (PER_ROW * 7)
        val style = MaterialTheme.typography.labelSmall
        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        val ringColor = MaterialTheme.colorScheme.onSurface
        val colors = MaterialTheme.colorScheme
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        // “一”比一格宽（大字号）时星期只留 一、四、日，免得相邻两个字叠在一起
        val weekdayWidth = remember(style, density) { with(density) { measurer.measure(AnnotatedString("一"), style).size.width.toDp() } }
        val weekdays = if (weekdayWidth <= pitch) WEEKDAYS else listOf("一", "", "", "四", "", "", "日")
        Column(verticalArrangement = Arrangement.spacedBy(RowGap)) {
            Row(Modifier.width(pitch * 7)) {
                weekdays.forEach { label ->
                    Box(Modifier.width(pitch), contentAlignment = Alignment.Center) {
                        if (label.isNotEmpty()) Text(label, style = style, color = labelColor, maxLines = 1, softWrap = false)
                    }
                }
            }
            months.chunked(PER_ROW).forEachIndexed { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(MonthGap)) {
                    row.forEachIndexed { i, month -> MonthBlock(month, first = rowIndex * PER_ROW + i == 0, pitch = pitch, today = today, colors = colors) }
                }
            }
        }
    }
}

/** 月历：月份标签在上，下面每周一行。不是目标期里的日子（别的月份的、开始日期之前、截止日期之后）留一个同样大小的空位 */
@Composable
private fun MonthBlock(month: GoalMonth, first: Boolean, pitch: Dp, today: LocalDate, colors: ColorScheme) {
    val style = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val blockWidth = pitch * 7
    // 第一个月历和每年 1 月带年份；带年份的字放不下（大字号）时只写月份
    val label = remember(month, first, pitch, style, density) {
        val full = Formatting.monthLabel(month.month)
        val short = "${month.month.monthValue}月"
        val fullWidth = with(density) { measurer.measure(AnnotatedString(full), style).size.width.toDp() }
        val withYear = first || month.month.monthValue == 1
        if (withYear && fullWidth <= blockWidth - 2.dp) full else short
    }
    Column(Modifier.width(blockWidth).testTag("goal-month-${month.month}")) {
        Text(label, style = style, color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
        val byDate = remember(month) { month.days.associateBy { it.date } }
        val firstDay = month.month.atDay(1)
        val leading = firstDay.dayOfWeek.value - 1
        val rows = (leading + month.month.lengthOfMonth() + 6) / 7
        repeat(rows) { row ->
            Row {
                repeat(7) { column ->
                    val date = firstDay.plusDays((row * 7 + column - leading).toLong())
                    val day = byDate[date]
                    if (day == null) Spacer(Modifier.size(pitch)) else Cell(date, colourFor(day.state, colors), date == today, pitch, colors.onSurface)
                }
            }
        }
    }
}

/** 一天一格。今天的话外面多一圈边框，里面的格子缩一点，边框不会压到旁边的格子 */
@Composable
private fun Cell(date: LocalDate, colour: Color, isToday: Boolean, pitch: Dp, ring: Color) {
    Box(Modifier.size(pitch).testTag("goal-cell-$date")) {
        if (isToday) Box(Modifier.fillMaxSize().border(1.dp, ring, RoundedCornerShape(3.dp)).testTag("goal-today"))
        Box(
            Modifier.padding(if (isToday) 2.dp else 1.dp).fillMaxSize()
                .clip(RoundedCornerShape(2.dp)).background(colour)
        )
    }
}

/** 和计划详情页的热力图相同的四种颜色；还没到（null）和不计入同色 */
private fun colourFor(state: HistoryCellState?, colors: ColorScheme): Color = when (state) {
    HistoryCellState.DONE -> colors.primary
    HistoryCellState.PARTIAL -> colors.primary.copy(alpha = 0.45f)
    HistoryCellState.MISSED -> colors.outlineVariant
    else -> colors.surfaceContainerHigh
}
