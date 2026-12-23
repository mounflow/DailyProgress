package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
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
import com.dailyprogress.app.ui.theme.Dimens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val MinPitch = 16.dp          // 最密的格距；格子之间留 4dp 的缝
private val MaxPitch = 24.dp
private val WeekdayColumn = 16.dp      // 左边标星期的那一列
private val LabelLine = 16.dp          // 月份标签那一行的高度

/** 月份标签比一列宽：按自己的宽度排，但只向父布局要一格的大小，多出来的向右伸出去。
 *  直接放进 Box 的话，比格子宽的内容会被居中，左边伸到滚动区外面被裁掉（“10月” 剩下 “0月”） */
private fun Modifier.overflowRight() = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
}

/**
 * 把 cells 按周排成列、周一到周日排成 7 行，左边标星期，上面标月份，这样才读得出是日历。
 * 按期完成（DONE）的格子是浅绿底、盖一朵小红花；部分完成、未完成是浅暖底、盖一个伤心表情；不计入和还没到是素格（PRD 3.6）。
 * 格子铺满给定的宽度：格距 =（宽度 − 左边星期一列 16dp − 右边给月份标签留的量）÷ 列数，夹在 16dp 和 24dp 之间；
 * 放不下（算出来不到 16dp）时格距取 16dp、横向滚动。格子是“格距 − 4dp”的方块。
 * [today] 不为空、又在 cells 里时，这一格外面加一圈主色描边、里面留一圈卡片色（节点 history-today）。
 * 每个有状态的格子都带 testTag（history-cell-日期，落在里面的格子上）；除了不计入以外的格子都能点。
 */
@Composable
fun HistoryHeatmap(cells: List<PlanHistoryCell>, onCellClick: (LocalDate) -> Unit, modifier: Modifier = Modifier, today: LocalDate? = null) {
    if (cells.isEmpty()) return
    val firstMonday = cells.first().date.with(DayOfWeek.MONDAY)
    val columns = (ChronoUnit.DAYS.between(firstMonday, cells.last().date) / 7 + 1).toInt()
    val byDate = cells.associateBy { it.date }
    val primary = MaterialTheme.colorScheme.primary
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelWidth = remember(labelStyle, density) {
        with(density) { textMeasurer.measure(AnnotatedString("10月"), labelStyle).size.width.toDp() }
    }
    BoxWithConstraints(modifier.testTag("history-heatmap")) {
        // 右边要给“伸到格子区外面的月份标签”留的量：标签比一格宽多少就留多少
        val room = (labelWidth + 2.dp - WeekdayColumn).coerceAtLeast(0.dp)
        val pitch = ((maxWidth - WeekdayColumn - room) / columns).coerceIn(MinPitch, MaxPitch)
        // 月份标签：每个月的 1 号所在的列。起始月份的标签只在离下一个标签够远时才标，免得两个叠在一起
        val monthLabels = remember(columns, byDate, firstMonday, labelStyle, density, pitch) {
            val need = with(density) { (labelWidth + 2.dp).toPx() }
            val pitchPx = with(density) { pitch.toPx() }
            fun dayOf(column: Int, row: Int) = firstMonday.plusDays((column * 7 + row).toLong())
            val starts = (0 until columns).mapNotNull { column ->
                (0 until 7).map { dayOf(column, it) }.firstOrNull { it in byDate && it.dayOfMonth == 1 }?.let { column to it }
            }.toMutableList()
            if (starts.isEmpty() || starts.first().first * pitchPx >= need) starts.add(0, 0 to cells.first().date)
            starts
        }
        // 标签从列的左边缘向右伸出列外。1 号落在最后一列时（每月头几天），标签就伸到格子区外面，
        // 而滚动区只到自己内容的宽度，所以要特意在右边留出它的宽度，否则会被裁掉
        val labelRoom = (labelWidth + 2.dp - pitch).coerceAtLeast(0.dp)
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(top = LabelLine)) {
                for (label in listOf("一", "二", "三", "四", "五", "六", "日")) {
                    Box(Modifier.size(WeekdayColumn, pitch), contentAlignment = Alignment.Center) {
                        Text(label, style = labelStyle, color = labelColor, maxLines = 1, softWrap = false)
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                repeat(columns) { column ->
                    Column {
                        val monthStart = monthLabels.firstOrNull { it.first == column }?.second
                        Box(Modifier.size(pitch, LabelLine), contentAlignment = Alignment.TopStart) {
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
                            val clickable = state != null && state != HistoryCellState.EXCLUDED
                            val isToday = date == today
                            Box(Modifier.size(pitch)) {
                                if (isToday) {
                                    Box(
                                        Modifier.fillMaxSize().padding(1.dp)
                                            .border(2.dp, primary, RoundedCornerShape(6.dp))
                                            .testTag("history-today"),
                                    )
                                }
                                // 今天那一格往里缩一圈（描边 2dp、卡片色 2dp），别的格子四周各留一半格距
                                val mark = markOf(state)
                                Box(
                                    Modifier.fillMaxSize()
                                        .padding(if (isToday) 4.dp else Dimens.heatGap / 2)
                                        .clip(RoundedCornerShape(Dimens.heatCellRadius))
                                        .background(markBackground(mark))
                                        .then(if (state != null) Modifier.testTag("history-cell-$date") else Modifier)
                                        .then(if (clickable) Modifier.clickable { onCellClick(date) } else Modifier),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (state != null && mark != DayMark.NONE) {
                                        DayStamp(
                                            mark,
                                            Modifier.fillMaxSize(0.78f).testTag(if (mark == DayMark.FLOWER) "history-flower-$date" else "history-sad-$date"),
                                            size = null,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(labelRoom))
            }
        }
    }
}
