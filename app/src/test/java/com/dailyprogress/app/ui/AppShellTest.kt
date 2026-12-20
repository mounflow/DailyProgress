package com.dailyprogress.app.ui

import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.dailyprogress.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class AppShellTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `the four tabs switch pages`() {
        compose.onNodeWithTag("page-today").assertIsDisplayed()
        compose.onNodeWithTag("tab-plans").performClick()
        compose.onNodeWithTag("page-plans").assertIsDisplayed()
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.onNodeWithTag("page-workspace").assertIsDisplayed()
        compose.onNodeWithTag("tab-stats").performClick()
        compose.onNodeWithTag("page-stats").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").performClick()
        compose.onNodeWithTag("page-today").assertIsDisplayed()
    }

    @Test fun `the settings icon opens the settings page without the tabs`() {
        compose.onNodeWithContentDescription("设置").performClick()
        compose.onNodeWithTag("page-settings").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-today").assertIsDisplayed()
    }

    @Test fun `the app draws its own background behind the system bars`() {
        // 不再是框架主题的灰条：页面内容画到状态栏和导航栏后面，由各页面的顶栏和底部标签栏自己留出位置。
        // Robolectric 的窗口里栏位颜色一开始就是透明的，能盯住的是系统不再自作主张往状态栏后面垫遮罩。
        // 真机上的样子另外用截图核对过。导航栏的对比度保护保留：三键导航时系统要保证按键看得清。
        val window = compose.activity.window
        @Suppress("DEPRECATION")
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        @Suppress("DEPRECATION")
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
        assertFalse(window.isStatusBarContrastEnforced)
    }

    @Test fun `a page is not padded twice above the tabs when the system bars are drawn behind the app`() {
        val decor = compose.activity.window.decorView
        val top = with(compose.density) { 24.dp.roundToPx() }
        val bottom = with(compose.density) { 48.dp.roundToPx() }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, top, 0, 0))
            .setVisible(WindowInsetsCompat.Type.statusBars(), true)
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
            .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
            .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(decor, insets) }
        compose.waitForIdle()

        val page = compose.onNodeWithTag("page-today").getBoundsInRoot()
        val tabs = compose.onNodeWithTag("tab-today").getBoundsInRoot()
        assertEquals("页面贴着底部标签栏", tabs.top, page.bottom)
        assertEquals("页面内部不再多留一条导航栏的高度", page.bottom, compose.onNodeWithTag("today-body").getBoundsInRoot().bottom)
    }
}
