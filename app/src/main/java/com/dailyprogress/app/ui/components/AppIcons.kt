package com.dailyprogress.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 项目里只带了 Material 的 core 图标库。缺的那几个照 Material Design 的原图在这里画出来
 * （图形是 Apache-2.0 的 Material Icons），不为几个图标背上整个扩展库。
 */
object AppIcons {
    /** filter_list：三条从长到短的横线 */
    val FilterList: ImageVector by lazy {
        materialPath("FilterList", "M10 18h4v-2h-4v2zM3 6v2h18V6H3zm3 7h12v-2H6v2z")
    }

    /** history：顺时针的箭头围着一个钟表盘（对话页的“历史”） */
    val History: ImageVector by lazy {
        materialPath(
            "History",
            "M13,3c-4.97,0 -9,4.03 -9,9H1l3.89,3.89 0.07,0.14L9,12H6c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zm-1,5v5l4.28,2.54 0.72,-1.21 -3.5,-2.08V8h-1.5z",
        )
    }

    /** attach_file：回形针（对话页的“附带”） */
    val Attach: ImageVector by lazy {
        materialPath(
            "Attach",
            "M16.5,6v11.5c0,2.21 -1.79,4 -4,4s-4,-1.79 -4,-4V5c0,-1.38 1.12,-2.5 2.5,-2.5s2.5,1.12 2.5,2.5v10.5c0,0.55 -0.45,1 -1,1s-1,-0.45 -1,-1V6H10v9.5c0,1.93 1.57,3.5 3.5,3.5s3.5,-1.57 3.5,-3.5V5c0,-2.76 -2.24,-5 -5,-5S7,2.24 7,5v12.5c0,3.04 2.46,5.5 5.5,5.5s5.5,-2.46 5.5,-5.5V6h-1.5z",
        )
    }

    private fun materialPath(name: String, path: String): ImageVector = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd).build()
}
