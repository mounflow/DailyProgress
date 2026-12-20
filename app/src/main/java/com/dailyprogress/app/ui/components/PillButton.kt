package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/** 胶囊按钮的四种样子：实心绿 / 浅绿 / 白底描边 / 红字描边 */
enum class PillKind { SOLID, TONAL, OUTLINE, DANGER }

/** 胶囊按钮：高 pillHeight，外面留出 48dp 的触摸区 */
@Composable
fun PillButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: PillKind = PillKind.OUTLINE) {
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
            .background(background)
            .then(if (outline != null) Modifier.border(1.dp, outline, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = foreground, maxLines = 1, modifier = Modifier.padding(horizontal = 20.dp))
    }
}
