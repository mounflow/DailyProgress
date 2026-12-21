package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.appColors

/**
 * 一排可以多选的小标签：选中的是浅绿底、绿字、带一个勾，没选中的是灰底。一行放不下就换行。
 * 每一个是可以选中的节点（读屏知道哪个选中了），testTag 默认是 "chip-{名称}"，可以由 [tagFor] 改。
 * 单选也用它：调用方只放一个选中的，点了谁就把谁当成新的选择。
 * 放在能横向滑动的行里时排成一行（宽度不受限就不换行）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceChips(
    options: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    tagFor: (String) -> String = { "chip-$it" },
) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    FlowRow(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { name ->
            val on = name in selected
            Box(
                Modifier.height(36.dp)
                    .clip(CircleShape)
                    .background(if (on) app.tint else app.track)
                    .selectable(selected = on, role = Role.Checkbox, interactionSource = remember { MutableInteractionSource() }, indication = ripple()) {
                        onToggle(name)
                    }
                    .testTag(tagFor(name)),
                contentAlignment = Alignment.Center,
            ) {
                Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (on) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = app.onTint, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                    }
                    Text(name, style = MaterialTheme.typography.labelLarge, color = if (on) app.onTint else scheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}
