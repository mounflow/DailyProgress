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

    private fun materialPath(name: String, path: String): ImageVector = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd).build()
}
