package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.domain.stats.PlanHistoryCell
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val CellPitch = 16.dp          // 14dp 的格子加上四周 1dp 的缝
private val LabelLine = 16.dp          // 月份标签那一行的高度

/** 月份标签比一列宽：按自己的宽度排，但只向父布局要一格的大小，多出来的向右伸出去。
 *  直接放进 Box 的话，比格子宽的内容会被居中，左边伸到滚动区外面被裁掉（“10月” 剩下 “0月”） */
private fun Modifier.overflowRight() = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
}

/**
 * 把 cells 按周排成列、周一到周日排成 7 行，左边标星期，上面标月份，这样才读得出是日历。
 * 四种状态：完成（实心绿）、部分完成（浅绿）、未完成（灰绿）、不计入（很淡的中性色，包括还没开始的日子）。
 */
@Composable
fun HistoryHeatmap(cells: List<PlanHistoryCell>, onCellClick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    if (cells.isEmpty()) return
    val firstMonday = cells.first().date.with(DayOfWeek.MONDAY)
    val columns = (ChronoUnit.DAYS.between(firstMonday, cells.last().date) / 7 + 1).toInt()
    val byDate = cells.associateBy { it.date }
    val primary = MaterialTheme.colorScheme.primary
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 月份标签：每个月的 1 号所在的列。起始月份的标签只在离下一个标签够远时才标，免得两个叠在一起
    val monthLabels = remember(columns, byDate, firstMonday, labelStyle, density) {
        val need = with(density) { (textMeasurer.measure(AnnotatedString("10月"), labelStyle).size.width + 2.dp.roundToPx()).toFloat() }
        val pitch = with(density) { CellPitch.toPx() }
        fun dayOf(column: Int, row: Int) = firstMonday.plusDays((column * 7 + row).toLong())
        val starts = (0 until columns).mapNotNull { column ->
            (0 until 7).map { dayOf(column, it) }.firstOrNull { it in byDate && it.dayOfMonth == 1 }?.let { column to it }
        }.toMutableList()
        if (starts.isEmpty() || starts.first().first * pitch >= need) starts.add(0, 0 to cells.first().date)
        starts
    }
    // 标签从列的左边缘向右伸出列外。1 号落在最后一列时（每月头几天），标签就伸到格子区外面，
    // 而滚动区只到自己内容的宽度，所以要特意在右边留出它的宽度，否则会被裁掉
    val labelRoom = remember(labelStyle, density) {
        with(density) { textMeasurer.measure(AnnotatedString("10月"), labelStyle).size.width.toDp() } + 2.dp - CellPitch
    }
    Row(modifier) {
        Column(Modifier.padding(top = LabelLine)) {
            for (label in listOf("一", "二", "三", "四", "五", "六", "日")) {
                Box(Modifier.size(CellPitch), contentAlignment = Alignment.Center) {
                    Text(label, style = labelStyle, color = labelColor, maxLines = 1, softWrap = false)
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            repeat(columns) { column ->
                Column {
                    val monthStart = monthLabels.firstOrNull { it.first == column }?.second
                    Box(Modifier.size(CellPitch, LabelLine), contentAlignment = Alignment.TopStart) {
                        if (monthStart != null) {
                            Text(
                                "${monthStart.monthValue}月",
                                style = labelStyle,
                                color = labelColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.overflowRight(),
                            )
                        }
                    }
                    repeat(7) { row ->
                        val date = firstMonday.plusDays((column * 7 + row).toLong())
                        val state = byDate[date]?.state
                        val color = when (state) {
                            HistoryCellState.DONE -> primary
                            HistoryCellState.PARTIAL -> primary.copy(alpha = 0.45f)
                            HistoryCellState.MISSED -> MaterialTheme.colorScheme.outlineVariant
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val clickable = state != null && state != HistoryCellState.EXCLUDED
                        Box(
                            Modifier
                                .padding(1.dp)
                                .size(14.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(color)
                                .then(
                                    if (clickable) {
                                        Modifier.testTag("history-cell-$date").clickable { onCellClick(date) }
                                    } else Modifier,
                                ),
                        )
                    }
                }
            }
            Spacer(Modifier.width(labelRoom.coerceAtLeast(0.dp)))
        }
    }
}
