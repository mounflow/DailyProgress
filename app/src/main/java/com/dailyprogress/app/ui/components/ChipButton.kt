package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.appColors

/**
 * 单选的一排小标签里的一个（预设服务商、成果的类型）：看着是 36dp 高的胶囊，选中的是浅绿底。
 * 能点的是当中至少 48dp 见方的一块（能点的范围放在“至少 48dp”的外面，上下各多出来的 6dp 也点得到）。
 * 读屏知道它是单选里的一个、选没选中。里面的字用 [ChipText]
 */
@Composable
internal fun ChipButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val app = MaterialTheme.appColors
    Box(
        modifier.clip(CircleShape).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(36.dp).clip(CircleShape).background(if (selected) app.tint else app.track).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

/** [ChipButton] 里的字 */
@Composable
internal fun ChipText(text: String, on: Boolean) {
    Text(
        text, style = MaterialTheme.typography.labelLarge,
        color = if (on) MaterialTheme.appColors.onTint else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
