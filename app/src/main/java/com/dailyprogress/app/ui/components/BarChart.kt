package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import kotlin.math.ceil

/** rate 是 0..100；null 表示没有应做项 */
data class Bar(val label: String, val rate: Int?, val tag: String)

/**
 * 柱状图。每根柱占同样宽的一列，柱子是半列宽，有数据的柱子在顶上标出百分比（小号绿字）。
 * 横轴标签放不下就隔几个显示一个，数值标签也一样；首尾一定有，标签之间不重叠。
 * 标签比列宽时居中探出一点，所以两侧要留出边距（调用方的内边距）。
 */
@Composable
fun BarChart(bars: List<Bar>, modifier: Modifier = Modifier) {
    if (bars.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val column = maxWidth / bars.size
        val need = remember(bars, labelStyle, density) {
            val widest = bars.maxOfOrNull { textMeasurer.measure(AnnotatedString(it.label), labelStyle).size.width } ?: 0
            with(density) { (widest + 6.dp.roundToPx()).toFloat() }
        }
        val shown = remember(bars, column, need) { shownLabelIndices(bars.size, with(density) { column.toPx() }, need) }
        // 哪些柱子标数值：只有有数据的柱子；按最宽的数值标签算间隔
        val valueShown = remember(bars, column, density) {
            val widest = bars.filter { (it.rate ?: 0) > 0 }.maxOfOrNull { textMeasurer.measure(AnnotatedString("${it.rate}%"), labelStyle).size.width } ?: 0
            val valueNeed = with(density) { (widest + 2.dp.roundToPx()).toFloat() }
            spacedIndices(bars.indices.filter { (bars[it].rate ?: 0) > 0 }, with(density) { column.toPx() }, valueNeed)
        }
        Row(Modifier.fillMaxWidth()) {
            bars.forEachIndexed { index, bar ->
                Column(Modifier.weight(1f).testTag(bar.tag), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) {
                        if (index in valueShown) {
                            Text(
                                "${bar.rate}%",
                                style = labelStyle.copy(fontWeight = FontWeight.W700),
                                color = app.onTint,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.wrapContentWidth(unbounded = true, align = Alignment.CenterHorizontally).testTag("${bar.tag}-value"),
                            )
                        }
                    }
                    // 画柱子的那一块（高 120dp）：柱子占半列宽、高度是完成率；完成率是 0 的留一道 3dp 的矮桩；
                    // 没有应做项的只是一道 2dp 的细线
                    Box(Modifier.fillMaxWidth().height(120.dp).testTag("${bar.tag}-plot"), contentAlignment = Alignment.BottomCenter) {
                        when (bar.rate) {
                            null -> Box(
                                Modifier.fillMaxWidth().height(2.dp).background(app.hairline),
                            )
                            0 -> Box(
                                Modifier.fillMaxWidth(0.5f).height(3.dp).clip(RoundedCornerShape(topStart = 2.5.dp, topEnd = 2.5.dp))
                                    .background(app.chartStub),
                            )
                            else -> Box(
                                Modifier
                                    .fillMaxWidth(0.5f)
                                    .fillMaxHeight(bar.rate / 100f)
                                    .clip(RoundedCornerShape(topStart = Dimens.heatCellRadius, topEnd = Dimens.heatCellRadius))
                                    .background(scheme.primary),
                            )
                        }
                    }
                    if (index in shown) {
                        Text(
                            bar.label,
                            style = labelStyle,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.wrapContentWidth(unbounded = true, align = Alignment.CenterHorizontally),
                        )
                    }
                }
            }
        }
    }
}

/** 要显示标签的列：从 0 起每隔 stride 个一个；最后一个一定显示，和前一个挤不下时只留最后一个 */
internal fun shownLabelIndices(count: Int, columnPx: Float, needPx: Float): Set<Int> {
    if (count <= 0) return emptySet()
    val stride = ceil(needPx / columnPx).toInt().coerceAtLeast(1)
    val indices = (0 until count step stride).toMutableList()
    val last = count - 1
    if (indices.last() != last) {
        if ((last - indices.last()) * columnPx >= needPx) indices += last else indices[indices.size - 1] = last
    }
    return indices.toSet()
}

/** 从候选列里挑出彼此隔得开的一组：先每隔 stride 个留一个，最后一个一定留，和前一个挤不下时把前一个换掉 */
internal fun spacedIndices(candidates: List<Int>, columnPx: Float, needPx: Float): Set<Int> {
    if (candidates.isEmpty()) return emptySet()
    val stride = ceil(needPx / columnPx).toInt().coerceAtLeast(1)
    val picked = candidates.filterIndexed { i, _ -> i % stride == 0 }.toMutableList()
    val last = candidates.last()
    if (picked.last() != last) {
        if ((last - picked.last()) * columnPx >= needPx) picked += last else picked[picked.size - 1] = last
    }
    return picked.toSet()
}
