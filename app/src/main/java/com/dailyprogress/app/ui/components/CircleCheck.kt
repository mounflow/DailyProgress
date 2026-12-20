package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.ItemState

@Composable
fun CircleCheck(state: ItemState?, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconToggleButton(
        checked = state == ItemState.DONE || state == ItemState.PARTIAL,
        onCheckedChange = { onClick() },
        enabled = enabled,
        modifier = modifier,
    ) {
        when (state) {
            ItemState.DONE -> Icon(
                Icons.Filled.CheckCircle,
                contentDescription = "已完成",
                tint = MaterialTheme.colorScheme.primary,
            )
            // 部分完成：填了一半的圆。实心圆点会读成“已选中的单选按钮”
            ItemState.PARTIAL -> Box(Modifier.size(24.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape).clip(CircleShape)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(0.5f).background(MaterialTheme.colorScheme.primary))
            }
            ItemState.MISSED, null -> Box(Modifier.size(24.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
    }
}
