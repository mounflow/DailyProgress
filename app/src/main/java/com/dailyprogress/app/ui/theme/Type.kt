package com.dailyprogress.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 设计文档「设计语言 · 字」：只改字号和字重，行高、字距这些沿用 Material 每一档的默认值 */
private val Defaults = Typography()

/** 数字要上下对齐的几档用等宽数字 */
private const val TABULAR = "tnum"

val AppTypography: Typography = Typography(
    displaySmall = Defaults.displaySmall.copy(fontSize = 32.sp, fontWeight = FontWeight.W700, fontFeatureSettings = TABULAR),   // 记录面板里输入的数
    headlineSmall = Defaults.headlineSmall.copy(fontSize = 28.sp, fontWeight = FontWeight.W700, fontFeatureSettings = TABULAR), // 统计的大数、阶段目标的累计
    titleLarge = Defaults.titleLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.W700),      // 顶层页面标题
    titleMedium = Defaults.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.W700),    // 带返回键的子页面标题
    titleSmall = Defaults.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.W700),      // 卡片标题、区块标题、清单表头
    bodyLarge = Defaults.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.W700, fontFeatureSettings = TABULAR),        // 列表行的名字
    bodyMedium = Defaults.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.W500, fontFeatureSettings = TABULAR),      // 行里的数值、第二行
    bodySmall = Defaults.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.W400),        // 提示、说明
    labelLarge = Defaults.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.W700),      // 按钮上的字
    labelMedium = Defaults.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.W600, fontFeatureSettings = TABULAR),    // 数字上面的小标签
    labelSmall = Defaults.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.W500),      // 星期、坐标轴
)
