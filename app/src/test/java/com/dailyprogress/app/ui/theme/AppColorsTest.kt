package com.dailyprogress.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** 设计语言里的规则：要读的字在自己的底色上对比度不低于 4.5；热力图、月历的格子分得清；卡片和页面分得开 */
class AppColorsTest {
    private fun channel(c: Double) = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Color) = 0.2126 * channel(c.red.toDouble()) + 0.7152 * channel(c.green.toDouble()) + 0.0722 * channel(c.blue.toDouble())
    private fun contrast(a: Color, b: Color) = (max(lum(a), lum(b)) + 0.05) / (min(lum(a), lum(b)) + 0.05)

    private val themes = listOf("浅色" to (LightColors to LightAppColors), "深色" to (DarkColors to DarkAppColors))

    @Test fun `文字在自己的底色上都看得清`() {
        for ((name, scheme) in themes) {
            val (s, a) = scheme
            val pairs = listOf(
                "正文·卡片" to (s.onSurface to a.card), "正文·页面" to (s.onSurface to s.background),
                "次要·卡片" to (s.onSurfaceVariant to a.card), "次要·页面" to (s.onSurfaceVariant to s.background),
                "次要·做过的行" to (s.onSurfaceVariant to a.rowDone),
                "次要·没有应做项的格子" to (s.onSurfaceVariant to a.calNone), "次要·没做完的格子" to (s.onSurfaceVariant to a.calMiss),
                "浅绿底上的字" to (a.onTint to a.tint), "暖色底上的字" to (a.onAttention to a.attention),
                "主色上的字" to (s.onPrimary to s.primary),
                "低档格子里的字" to (a.onCalLow to a.calLow), "中档格子里的字" to (a.onCalMid to a.calMid), "高档格子里的字" to (s.onPrimary to a.calHigh),
            )
            for ((what, fgToBg) in pairs) {
                val c = contrast(fgToBg.first, fgToBg.second)
                assertTrue("$name：$what 的对比度只有 ${"%.2f".format(c)}", c >= 4.5)
            }
        }
    }

    @Test fun `heat colours run from faint to strong and stand out from the card`() {
        // 浅色下越浓越深，深色下越浓越亮
        assertTrue(lum(LightAppColors.heatNone) > lum(LightAppColors.heatMissed) && lum(LightAppColors.heatMissed) > lum(LightAppColors.heatPartial) && lum(LightAppColors.heatPartial) > lum(LightAppColors.heatDone))
        assertTrue(lum(DarkAppColors.heatNone) < lum(DarkAppColors.heatMissed) && lum(DarkAppColors.heatMissed) < lum(DarkAppColors.heatPartial) && lum(DarkAppColors.heatPartial) < lum(DarkAppColors.heatDone))
        for ((name, scheme) in themes) {
            val (_, a) = scheme
            assertTrue("$name：有记录的格子不够显眼", contrast(a.heatDone, a.card) >= 3.0)
            assertTrue("$name：没记录和没有应做项分不开", contrast(a.heatMissed, a.heatNone) >= 1.15)
        }
    }

    @Test fun `calendar cells tell their five kinds apart`() {
        val l = LightAppColors
        assertTrue(lum(l.calNone) > lum(l.calMiss) && lum(l.calMiss) > lum(l.calLow) && lum(l.calLow) > lum(l.calMid) && lum(l.calMid) > lum(l.calHigh))
        val d = DarkAppColors
        assertTrue(lum(d.calNone) < lum(d.calMiss) && lum(d.calMiss) < lum(d.calLow) && lum(d.calLow) < lum(d.calMid) && lum(d.calMid) < lum(d.calHigh))
    }

    @Test fun `the card is not the same colour as the page behind it`() {
        for ((name, scheme) in themes) assertTrue("$name：卡片和页面一样，看不出卡片", contrast(scheme.first.background, scheme.second.card) >= 1.05)
    }

    @Test fun `the type scale is the one in the design`() {
        fun style(s: TextStyle, size: Int, weight: FontWeight) { assertEquals(size.sp, s.fontSize); assertEquals(weight, s.fontWeight) }
        style(AppTypography.displaySmall, 32, FontWeight.W700); style(AppTypography.headlineSmall, 28, FontWeight.W700)
        style(AppTypography.titleLarge, 22, FontWeight.W700); style(AppTypography.titleMedium, 17, FontWeight.W700)
        style(AppTypography.titleSmall, 15, FontWeight.W700); style(AppTypography.bodyLarge, 16, FontWeight.W700)
        style(AppTypography.bodyMedium, 14, FontWeight.W500); style(AppTypography.bodySmall, 12, FontWeight.W400)
        style(AppTypography.labelLarge, 14, FontWeight.W700); style(AppTypography.labelMedium, 12, FontWeight.W600)
        style(AppTypography.labelSmall, 11, FontWeight.W500)
        // 数字用的几档是等宽数字
        for (s in listOf(AppTypography.displaySmall, AppTypography.headlineSmall, AppTypography.bodyLarge, AppTypography.bodyMedium, AppTypography.labelMedium)) {
            assertTrue("这一档不是等宽数字: ${s.fontSize}", s.fontFeatureSettings?.contains("tnum") == true)
        }
    }
}
