package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/**
 * 圆形图标按钮。background = true 是白色圆底带浅阴影（顶栏）；false 是只有图标（日期前后切换）。
 * 外观直径 [size]，外面留出 48dp 的触摸区。enabled = false 时点了没反应，整个按钮淡到四成。
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Boolean = true,
    size: Dp = Dimens.roundButton,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
) {
    val look = if (background) Modifier.shadow(2.dp, CircleShape).background(MaterialTheme.appColors.card, CircleShape) else Modifier
    Box(
        modifier = Modifier.minimumInteractiveComponentSize().size(size).then(modifier).then(look)
            .alpha(if (enabled) 1f else 0.4f).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(iconSize))
    }
}

/** 顶栏的返回键 */
@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) = RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack, modifier)
