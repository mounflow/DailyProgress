package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/**
 * 状态圆，三种样子：完成 = 实心绿圆加白勾；部分完成 = 琥珀描边、左半边填色；没做 = 灰描边的空圆。
 * [highlight] = true 时没做的圆用琥珀色描边（今天还没做完）。
 */
@Composable
fun CircleCheck(state: ItemState?, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    IconToggleButton(
        checked = state == ItemState.DONE || state == ItemState.PARTIAL,
        onCheckedChange = { onClick() },
        enabled = enabled,
        modifier = modifier,
    ) {
        when (state) {
            ItemState.DONE -> Box(
                Modifier.size(Dimens.statusCircle).clip(CircleShape).background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = "已完成", tint = scheme.onPrimary, modifier = Modifier.size(14.dp))
            }
            // 部分完成：填了一半的圆。实心圆点会读成“已选中的单选按钮”
            ItemState.PARTIAL -> Box(Modifier.size(Dimens.statusCircle).border(2.dp, app.attentionOutline, CircleShape).clip(CircleShape)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(0.5f).background(app.attentionFill))
            }
            // 没做：空圆
            ItemState.MISSED, null -> Box(Modifier.size(Dimens.statusCircle).border(2.dp, if (highlight) app.attentionOutline else app.outlineSoft, CircleShape))
        }
    }
}
