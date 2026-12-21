package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/** 胶囊按钮的四种样子：实心绿 / 浅绿 / 白底描边 / 红字描边 */
enum class PillKind { SOLID, TONAL, OUTLINE, DANGER }

/**
 * 胶囊按钮：高 pillHeight，外面留出 48dp 的触摸区。
 * enabled = false 时点了没反应，整个按钮（底、字、图标）淡到 40%。
 * icon 画在字的左边，是装饰（读屏只读到字）。
 * 字只写一行：外面给的宽度不够时用省略号收尾。
 */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: PillKind = PillKind.OUTLINE,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val (background, foreground, outline) = when (kind) {
        PillKind.SOLID -> Triple(scheme.primary, scheme.onPrimary, null)
        PillKind.TONAL -> Triple(app.tint, app.onTint, null)
        PillKind.OUTLINE -> Triple(app.card, scheme.onSurface, app.track)
        PillKind.DANGER -> Triple(app.card, scheme.error, scheme.error)
    }
    Box(
        modifier = Modifier.minimumInteractiveComponentSize()
            .then(modifier)
            .height(Dimens.pillHeight)
            .clip(CircleShape)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .background(background)
            .then(if (outline != null) Modifier.border(1.dp, outline, CircleShape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(18.dp).testTag("pill-icon"))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val DISABLED_ALPHA = 0.4f
