package com.dailyprogress.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** 配色是一套：主色是绿色，容器色要跟着是绿的；表面只能是绿灰色或纯中性色，不能混进 Material 默认的紫色 */
class ThemeTest {
    private fun red(c: Color) = (c.toArgb() shr 16) and 0xff
    private fun green(c: Color) = (c.toArgb() shr 8) and 0xff
    private fun blue(c: Color) = c.toArgb() and 0xff
    private fun hex(c: Color) = "#%08X".format(c.toArgb())

    /** 色相角 0..360 */
    private fun hue(c: Color): Double {
        val r = red(c).toDouble(); val g = green(c).toDouble(); val b = blue(c).toDouble()
        val top = max(r, max(g, b)); val spread = top - min(r, min(g, b))
        if (spread == 0.0) return 0.0
        return when (top) {
            r -> 60 * (((g - b) / spread) % 6)
            g -> 60 * (((b - r) / spread) + 2)
            else -> 60 * (((r - g) / spread) + 4)
        }.let { (it + 360) % 360 }
    }

    private val schemes = listOf("light" to LightColors, "dark" to DarkColors)

    @Test fun `containers and accents stay in the green family of the primary`() {
        for ((name, scheme) in schemes) {
            val primaryHue = hue(scheme.primary)
            val roles = listOf(
                "primaryContainer" to scheme.primaryContainer, "onPrimaryContainer" to scheme.onPrimaryContainer,
                "secondaryContainer" to scheme.secondaryContainer, "onSecondaryContainer" to scheme.onSecondaryContainer,
                "tertiaryContainer" to scheme.tertiaryContainer, "inversePrimary" to scheme.inversePrimary,
            )
            for ((role, color) in roles) {
                val distance = min(abs(hue(color) - primaryHue), 360 - abs(hue(color) - primaryHue))
                assertTrue("$name.$role ${hex(color)} 不在绿色的色系里（和主色相差 ${"%.0f".format(distance)}°）", distance < 60.0)
            }
        }
    }

    /** 绿灰色和纯中性色可以；紫色、暖色不行：红色分量不能是最大的 */
    private fun greenGrey(c: Color) = green(c) >= red(c) && blue(c) >= red(c)

    @Test fun `surfaces are green-grey or plain neutral, never purple`() {
        for ((name, scheme) in schemes) {
            val roles = listOf(
                "surface" to scheme.surface, "surfaceContainerLowest" to scheme.surfaceContainerLowest,
                "surfaceContainerLow" to scheme.surfaceContainerLow, "surfaceContainer" to scheme.surfaceContainer,
                "surfaceContainerHigh" to scheme.surfaceContainerHigh, "surfaceContainerHighest" to scheme.surfaceContainerHighest,
                "surfaceVariant" to scheme.surfaceVariant, "inverseSurface" to scheme.inverseSurface,
            )
            for ((role, color) in roles) assertTrue("$name.$role ${hex(color)} 带的是紫色或暖色", greenGrey(color))
        }
    }

    @Test fun `the surface rule still rejects purple and warm colours`() {
        assertFalse(greenGrey(Color(0xFFF5F0FB)))      // 紫
        assertFalse(greenGrey(Color(0xFFFBF0F0)))      // 暖
        assertTrue(greenGrey(Color.White))
    }
}
