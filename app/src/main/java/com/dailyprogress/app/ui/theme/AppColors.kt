package com.dailyprogress.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 设计语言里 ColorScheme 放不下的颜色。页面和控件只从这里取颜色。值见设计文档「设计语言 · 颜色」 */
@Immutable
data class AppColors(
    val card: Color,                                   // 卡片底
    val tint: Color, val onTint: Color,                // 浅绿底和它上面的字
    val chip: Color,                                   // 灰色小标签的底，字用 onSurface
    val attention: Color, val onAttention: Color,      // 今天还没做完：暖色底和字
    val attentionOutline: Color, val attentionFill: Color,   // 待做圆圈的描边；部分完成的填色
    val outlineSoft: Color,                            // “没做”的空圆的描边
    val muted: Color,                                  // 弱文字：未来的日期、占位提示
    val hairline: Color, val track: Color, val rowDone: Color, val chartStub: Color,
    val notice: Color,                                 // 出错提示条的底，字用 error
    // 日历和热力图的格子（PRD 3.6、3.7、5.3）：按期完成盖小红花，没按期完成是伤心表情，没有应做项/不计入/还没到是素格
    val calDone: Color, val calMiss: Color, val calNone: Color,
    val flower: Color, val flowerCenter: Color, val sadFace: Color,
)

val LightAppColors = AppColors(
    card = Color(0xFFFFFFFF),
    tint = Color(0xFFDFF2EA), onTint = Color(0xFF1F5A4A),
    chip = Color(0xFFF0F4F1),
    attention = Color(0xFFFFF1DC), onAttention = Color(0xFF9C5B16),
    attentionOutline = Color(0xFFD9953F), attentionFill = Color(0xFFE9A94F),
    outlineSoft = Color(0xFFC9D2CC),
    muted = Color(0xFF8A948E),
    hairline = Color(0xFFEEF1EF), track = Color(0xFFE8EDEA), rowDone = Color(0xFFF4F8F5), chartStub = Color(0xFFDDE4E0),
    notice = Color(0xFFFBEDEB),
    calDone = Color(0xFFE3F3EC), calMiss = Color(0xFFFFF3E2), calNone = Color(0xFFF3F6F4),
    flower = Color(0xFFE5484D), flowerCenter = Color(0xFFFFC83D), sadFace = Color(0xFFB56A24),
)

val DarkAppColors = AppColors(
    card = Color(0xFF1B211D),
    tint = Color(0xFF145242), onTint = Color(0xFFB0F0D9),
    chip = Color(0xFF252C27),
    attention = Color(0xFF3D2B12), onAttention = Color(0xFFF0C48A),
    attentionOutline = Color(0xFFA9762F), attentionFill = Color(0xFFA9762F),
    outlineSoft = Color(0xFF4A524D),
    muted = Color(0xFF7E8882),
    hairline = Color(0xFF2A312C), track = Color(0xFF343B36), rowDone = Color(0xFF171D19), chartStub = Color(0xFF343B36),
    notice = Color(0xFF3A1F1F),
    calDone = Color(0xFF173B30), calMiss = Color(0xFF3A2A16), calNone = Color(0xFF1F2621),
    flower = Color(0xFFFF5A5F), flowerCenter = Color(0xFFFFD666), sadFace = Color(0xFFE5B26C),
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

/** 这一套里 ColorScheme 放不下的颜色 */
val MaterialTheme.appColors: AppColors
    @Composable @ReadOnlyComposable get() = LocalAppColors.current
