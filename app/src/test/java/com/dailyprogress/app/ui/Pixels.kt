package com.dailyprogress.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import kotlin.math.abs
import kotlin.math.roundToInt

/** 界面测试共用：读一个节点上的像素、读一行字的排版结果。像素用 captureToImage 读，Robolectric NATIVE 下是真实像素 */
object Px {
    /** 节点中心偏移 (dx, dy) 处的颜色 */
    fun at(density: Density, node: SemanticsNodeInteraction, dx: Dp = 0.dp, dy: Dp = 0.dp): Color {
        val bitmap = node.captureToImage()
        val x = (bitmap.width / 2f + with(density) { dx.roundToPx() }).roundToInt().coerceIn(0, bitmap.width - 1)
        val y = (bitmap.height / 2f + with(density) { dy.roundToPx() }).roundToInt().coerceIn(0, bitmap.height - 1)
        return bitmap.toPixelMap()[x, y]
    }

    /** 页面上离左上角 (x, y) 处的颜色 */
    fun inRoot(density: Density, root: SemanticsNodeInteraction, x: Dp, y: Dp): Color {
        val bitmap = root.captureToImage()
        val px = with(density) { x.roundToPx() }.coerceIn(0, bitmap.width - 1)
        val py = with(density) { y.roundToPx() }.coerceIn(0, bitmap.height - 1)
        return bitmap.toPixelMap()[px, py]
    }

    fun same(a: Color, b: Color) = abs(a.red - b.red) < 0.01f && abs(a.green - b.green) < 0.01f && abs(a.blue - b.blue) < 0.01f
}

/** 节点中心偏移 (dx, dy) 处的颜色。写法：`compose.px(节点, dx = 2.dp)` */
fun ComposeTestRule.px(node: SemanticsNodeInteraction, dx: Dp = 0.dp, dy: Dp = 0.dp): Color {
    val first = Px.at(density, node, dx, dy)
    // 什么都没画的地方是测试窗口的底色。整套测试一起跑时偶尔会读到一片空白（2026-12-20 在 8 次里见过 1 次，
    // 单跑那一个类从不出现）：等界面闲下来再读一次。真该是空白的地方再读还是空白，不影响断言
    if (!Px.same(BLANK, first)) return first
    waitForIdle()
    return Px.at(density, node, dx, dy)
}

/** 测试窗口的底色（约 250/255）：页面没画到的地方就是它 */
val BLANK: Color = Color(0.98f, 0.98f, 0.98f, 1f)

/** 页面上离左上角 (x, y) 处的颜色。写法：`compose.pxAt(x, y)` */
fun ComposeTestRule.pxAt(x: Dp, y: Dp): Color = Px.inRoot(density, onRoot(), x, y)

/** 这行字的排版结果 */
fun textLayoutOf(node: SemanticsNodeInteraction): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
    return results.single()
}

/** 这行字的颜色：Text 的 color 参数，否则是第一个片段的颜色 */
fun textColorOf(node: SemanticsNodeInteraction): Color {
    val input = textLayoutOf(node).layoutInput
    return input.style.color.takeIf { it != Color.Unspecified } ?: input.text.spanStyles.first().item.color
}

fun assertColour(expected: Color, actual: Color, what: String) {
    assertTrue("$what 的颜色是 $actual，应该是 $expected", Px.same(expected, actual))
}

/** 一块区域的中点（DpRect 没有 center） */
val DpRect.midX: Dp get() = (left + right) / 2
val DpRect.midY: Dp get() = (top + bottom) / 2
