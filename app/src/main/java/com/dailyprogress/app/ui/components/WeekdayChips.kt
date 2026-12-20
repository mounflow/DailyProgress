package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import java.time.DayOfWeek

/**
 * 七个等宽的星期胶囊（一到日），一行排开，每个 36dp 高。选中的是浅绿底、绿字、带一个勾。
 * 每一个是可选中的节点（读屏知道哪个星期选中了），testTag 由 [tagFor] 给出。
 */
@Composable
fun WeekdayChips(selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit, modifier: Modifier = Modifier, tagFor: (DayOfWeek) -> String) {
    val app = MaterialTheme.appColors
    val labels = listOf("一", "二", "三", "四", "五", "六", "日")
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEachIndexed { index, day ->
            val on = day in selected
            Box(
                Modifier.weight(1f)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(if (on) app.tint else app.track)
                    .selectable(selected = on, role = Role.Checkbox, interactionSource = remember { MutableInteractionSource() }, indication = ripple()) {
                        onToggle(day)
                    }
                    .testTag(tagFor(day)),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (on) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = app.onTint, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                    }
                    Text(
                        labels[index],
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.W700),
                        color = if (on) app.onTint else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
