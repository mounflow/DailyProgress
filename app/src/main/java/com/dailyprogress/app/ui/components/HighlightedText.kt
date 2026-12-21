package com.dailyprogress.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/**
 * 一段字，[ranges] 里的字加粗、换成 [accent] 色（搜索命中的地方）。区间按字符的下标算，两头都算在内。
 */
@Composable
fun HighlightedText(
    text: String,
    ranges: List<IntRange>,
    modifier: Modifier = Modifier,
    style: TextStyle,
    color: Color,
    accent: Color = MaterialTheme.colorScheme.primary,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val annotated = remember(text, ranges, accent) {
        buildAnnotatedString {
            append(text)
            ranges.forEach { range -> addStyle(SpanStyle(fontWeight = FontWeight.W700, color = accent), range.first, range.last + 1) }
        }
    }
    Text(annotated, modifier = modifier, color = color, style = style, maxLines = maxLines, overflow = overflow)
}
