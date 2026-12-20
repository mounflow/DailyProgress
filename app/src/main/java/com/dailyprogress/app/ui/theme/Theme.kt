package com.dailyprogress.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 整套配色都从主色（绿）出发：容器色是深浅不同的绿，表面是带一点绿的中性色。
 * 不这么定的话，Material 默认的紫色会混进来（悬浮按钮、底部标签、分段按钮、日历格子、弹窗）。
 */
val LightColors = lightColorScheme(
    primary = Color(0xFF2E6B5A), onPrimary = Color.White, primaryContainer = Color(0xFFB0F0D9), onPrimaryContainer = Color(0xFF002017),
    secondary = Color(0xFF4A635A), onSecondary = Color.White, secondaryContainer = Color(0xFFCCE9DC), onSecondaryContainer = Color(0xFF072019),
    tertiary = Color(0xFF3E6373), onTertiary = Color.White, tertiaryContainer = Color(0xFFC2E8FB), onTertiaryContainer = Color(0xFF001F2A),
    background = Color(0xFFF5FAF6), onBackground = Color(0xFF171D1A),
    surface = Color(0xFFF5FAF6), onSurface = Color(0xFF171D1A), surfaceVariant = Color(0xFFDBE5DE), onSurfaceVariant = Color(0xFF404944),
    surfaceContainerLowest = Color(0xFFFBFDFC), surfaceContainerLow = Color(0xFFEFF5F0), surfaceContainer = Color(0xFFE9EFEA),
    surfaceContainerHigh = Color(0xFFE3EAE4), surfaceContainerHighest = Color(0xFFDDE4DF),
    surfaceDim = Color(0xFFD5DBD6), surfaceBright = Color(0xFFFBFDF9),
    inverseSurface = Color(0xFF2A322D), inverseOnSurface = Color(0xFFEDF2ED), inversePrimary = Color(0xFF8FD3BD),
    outline = Color(0xFF707974), outlineVariant = Color(0xFFBFC9C1),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD3BD), onPrimary = Color(0xFF00382B), primaryContainer = Color(0xFF145242), onPrimaryContainer = Color(0xFFB0F0D9),
    secondary = Color(0xFFB1CCC0), onSecondary = Color(0xFF1D352B), secondaryContainer = Color(0xFF334B41), onSecondaryContainer = Color(0xFFCCE9DC),
    tertiary = Color(0xFFA6CCDF), onTertiary = Color(0xFF073543), tertiaryContainer = Color(0xFF254B5A), onTertiaryContainer = Color(0xFFC2E8FB),
    background = Color(0xFF0F1511), onBackground = Color(0xFFDDE4DF),
    surface = Color(0xFF0F1511), onSurface = Color(0xFFDDE4DF), surfaceVariant = Color(0xFF404944), onSurfaceVariant = Color(0xFFBFC9C1),
    surfaceContainerLowest = Color(0xFF0A100C), surfaceContainerLow = Color(0xFF171D19), surfaceContainer = Color(0xFF1B211D),
    surfaceContainerHigh = Color(0xFF252C27), surfaceContainerHighest = Color(0xFF303731),
    surfaceDim = Color(0xFF0F1511), surfaceBright = Color(0xFF353B36),
    inverseSurface = Color(0xFFDDE4DF), inverseOnSurface = Color(0xFF2A322D), inversePrimary = Color(0xFF2E6B5A),
    outline = Color(0xFF89938B), outlineVariant = Color(0xFF404944),
)

@Composable
fun DailyProgressTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, content = content)
}
