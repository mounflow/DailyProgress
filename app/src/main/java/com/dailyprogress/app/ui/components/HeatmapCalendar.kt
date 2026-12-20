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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.HeatmapCell
import java.time.LocalDate
import java.time.YearMonth

/** 月历热力图：周一到周日七列，按 done/due 的比例上色，未来的日子只有边框 */
@Composable
fun HeatmapCalendar(
    month: YearMonth,
    cells: List<HeatmapCell>,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val byDate = cells.associateBy { it.date }
    val leading = month.atDay(1).dayOfWeek.value - 1
    val total = leading + month.lengthOfMonth()
    val rows = (total + 6) / 7
    val primary = MaterialTheme.colorScheme.primary
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            for (label in listOf("一", "二", "三", "四", "五", "六", "日")) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                )
            }
        }
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val index = row * 7 + column
                    val cell = if (index in leading until total) byDate[month.atDay(1).plusDays((index - leading).toLong())] else null
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp)) {
                        if (cell != null) {
                            val ratio = if (cell.due == 0) 0.0 else cell.done.toDouble() / cell.due
                            val color = when {
                                cell.isFuture -> Color.Transparent
                                cell.due == 0 -> MaterialTheme.colorScheme.surfaceVariant
                                ratio < 0.25 -> primary.copy(alpha = 0.25f)
                                ratio < 0.5 -> primary.copy(alpha = 0.45f)
                                ratio < 0.75 -> primary.copy(alpha = 0.65f)
                                else -> primary
                            }
                            val shape = RoundedCornerShape(6.dp)
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .clip(shape)
                                    .background(color)
                                    .then(if (cell.isFuture) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier)
                                    .then(if (cell.date == selected) Modifier.border(2.dp, primary, shape) else Modifier)
                                    .testTag("heat-${cell.date}")
                                    .then(if (cell.isFuture) Modifier else Modifier.clickable { onSelect(cell.date) }),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${cell.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
