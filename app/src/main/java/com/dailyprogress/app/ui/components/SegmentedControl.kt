package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class SegmentOption(val label: String, val tag: String)

/**
 * 分段控件：灰轨道（高 segmentedHeight，字放大了会跟着长高）里一颗白色胶囊落在选中的那一项上。
 * 每一项是一个可选中的节点（读屏知道哪一项选中了），testTag 是 option.tag；触摸区有 48dp 高。
 * 轨道不能裁剪（不加 clip），否则伸到轨道外面去的那一圈触摸区点不到。
 */
@Composable
fun SegmentedControl(options: List<SegmentOption>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    Box(modifier.heightIn(min = Dimens.segmentedHeight).background(app.track, CircleShape).padding(3.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { index, option ->
                val on = index == selected
                Box(
                    Modifier.weight(1f)
                        .heightIn(min = Dimens.segmentedItemHeight)
                        .clip(CircleShape)
                        .background(if (on) app.card else Color.Transparent)
                        .selectable(selected = on, interactionSource = remember { MutableInteractionSource() }, indication = ripple()) { onSelect(index) }
                        .testTag(option.tag)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.W700 else FontWeight.W600),
                        color = if (on) app.onTint else scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
