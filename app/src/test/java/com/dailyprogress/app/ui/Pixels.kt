package com.dailyprogress.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpRect
import org.junit.Assert.assertTrue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 把这个节点所在的 Compose 根视图**同步**画出来，裁出节点的那一块（按根坐标里的边界取整）。
 * 不用 captureToImage：它走的是“等窗口画出下一帧再截”的路。Robolectric 下 waitForIdle 之后偶尔还没画出第一帧，
 * 截到的是一整片窗口底色（2026-12-20 在整套测试里十次里出过两三次，单跑那一个类从来不出）。自己画是同步的，没有这个竞态。
 */
internal fun SemanticsNodeInteraction.drawToBitmap(): ImageBitmap {
    val node = fetchSemanticsNode("Failed to retrieve bounds of the node.")
    val bounds = node.boundsInRoot
    val view = (node.root as ViewRootForTest).view
    val left = floor(bounds.left).toInt().coerceIn(0, view.width)
    val top = floor(bounds.top).toInt().coerceIn(0, view.height)
    val width = (ceil(bounds.right).toInt() - left).coerceIn(1, view.width - left)
    val height = (ceil(bounds.bottom).toInt() - top).coerceIn(1, view.height - top)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.translate(-left.toFloat(), -top.toFloat())
    view.draw(canvas)
    return bitmap.asImageBitmap()
}

/** 整个页面同步画出来 */
internal fun ComposeTestRule.drawPage(): ImageBitmap {
    val view = (onRoot().fetchSemanticsNode().root as ViewRootForTest).view
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    return bitmap.asImageBitmap()
}

/** 界面测试共用：读一个节点上的像素、读一行字的排版结果。像素是同步画出来再读的，Robolectric NATIVE 下是真实像素 */
object Px {
    /** 节点中心偏移 (dx, dy) 处的颜色。dy 为正是往下 */
    fun at(density: Density, node: SemanticsNodeInteraction, dx: Dp = 0.dp, dy: Dp = 0.dp): Color {
        val bitmap = node.drawToBitmap()
        val x = (bitmap.width / 2f + with(density) { dx.roundToPx() }).roundToInt().coerceIn(0, bitmap.width - 1)
        val y = (bitmap.height / 2f + with(density) { dy.roundToPx() }).roundToInt().coerceIn(0, bitmap.height - 1)
        return bitmap.toPixelMap()[x, y]
    }

    /** 页面上离左上角 (x, y) 处的颜色 */
    fun inRoot(density: Density, rule: ComposeTestRule, x: Dp, y: Dp): Color {
        val bitmap = rule.drawPage()
        val px = with(density) { x.roundToPx() }.coerceIn(0, bitmap.width - 1)
        val py = with(density) { y.roundToPx() }.coerceIn(0, bitmap.height - 1)
        return bitmap.toPixelMap()[px, py]
    }

    fun same(a: Color, b: Color) = abs(a.red - b.red) < 0.01f && abs(a.green - b.green) < 0.01f && abs(a.blue - b.blue) < 0.01f
}

/** 节点中心偏移 (dx, dy) 处的颜色。写法：`compose.px(节点, dx = 2.dp)` */
fun ComposeTestRule.px(node: SemanticsNodeInteraction, dx: Dp = 0.dp, dy: Dp = 0.dp): Color = Px.at(density, node, dx, dy)

/** 页面上离左上角 (x, y) 处的颜色。写法：`compose.pxAt(x, y)` */
fun ComposeTestRule.pxAt(x: Dp, y: Dp): Color = Px.inRoot(density, this, x, y)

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

/** 这段字为什么没有完整显示；完整时返回 null */
private fun unwholeReason(layout: TextLayoutResult): String? {
    if (layout.multiParagraph.didExceedMaxLines) return "超过了 ${layout.layoutInput.maxLines} 行，后面的字没有显示"
    for (i in 0 until layout.lineCount) {
        if (layout.isLineEllipsized(i)) return "第 $i 行被省略了"
        if (layout.getLineRight(i) > layout.size.width + 1f) return "第 $i 行超出了宽度（${layout.getLineRight(i)} > ${layout.size.width}）"
    }
    return null
}

/**
 * 这段字是不是一个不缺地显示出来了：没有被行数上限丢掉后面的行、没有省略、每一行都没有超出自己的宽度。
 * overflow = Clip 的字被裁掉后 lineCount 仍是 1、也不算省略，只有行宽看得出来，所以三者都要查。
 */
fun textIsWhole(node: SemanticsNodeInteraction): Boolean = unwholeReason(textLayoutOf(node)) == null

/** 断言这段字完整显示 */
fun assertTextWhole(node: SemanticsNodeInteraction) {
    val layout = textLayoutOf(node)
    val reason = unwholeReason(layout)
    assertTrue("'${layout.layoutInput.text.text}' 没有完整显示：$reason", reason == null)
}

/** 这段字完整显示，并且只占一行 */
fun fitsOnOneLine(node: SemanticsNodeInteraction): Boolean {
    val layout = textLayoutOf(node)
    return layout.lineCount == 1 && unwholeReason(layout) == null
}

/** 一块区域的中点（DpRect 没有 center） */
val DpRect.midX: Dp get() = (left + right) / 2
val DpRect.midY: Dp get() = (top + bottom) / 2
