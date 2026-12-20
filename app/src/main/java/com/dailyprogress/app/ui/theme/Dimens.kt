package com.dailyprogress.app.ui.theme

import androidx.compose.ui.unit.dp

/** 设计文档「设计语言 · 圆角和尺寸」。页面和控件里的尺寸从这里取 */
object Dimens {
    val pagePadding = 16.dp          // 页面左右留白
    val cardGap = 10.dp              // 卡片之间、卡片和标题之间
    val cardRadius = 22.dp
    val cardPadding = 14.dp
    val listRowMinHeight = 48.dp     // 清单的一行
    val listRowRadius = 14.dp
    val listRowPaddingH = 12.dp
    val topBarHeight = 64.dp         // 不含状态栏
    val roundButton = 38.dp          // 白色圆形图标按钮的直径，触摸区 48dp
    val tile = 40.dp                 // 图标底块（浅绿方块）
    val statusCircle = 24.dp         // 状态圆的直径，触摸区 48dp
    val ringSize = 44.dp             // 进度环的外径
    val ringStroke = 5.dp
    val progressBar = 8.dp           // 进度条的高；时间竖线宽 2dp
    val pillHeight = 44.dp           // 胶囊按钮，触摸区 48dp
    val tabBarHeight = 64.dp         // 不含系统导航栏
    val tabBarRadius = 24.dp
    val tabPillWidth = 60.dp
    val tabPillHeight = 32.dp
    val segmentedHeight = 40.dp      // 分段控件
    val segmentedItemHeight = 34.dp
    val calendarGap = 5.dp           // 月历的格子
    val calendarCellRadius = 10.dp
    val heatGap = 4.dp               // 最近三个月热力图的格子
    val heatCellRadius = 5.dp
    val monthCellRadius = 3.dp       // 阶段目标页月历的格子
    val sheetTopRadius = 28.dp       // 记录面板
    val sheetInputHeight = 68.dp
    val quickChipHeight = 36.dp
    val dialogRadius = 28.dp
}
