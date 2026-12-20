package com.dailyprogress.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class ThemeProvidingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `the theme hands out the extended colours that match light or dark`() {
        var light: AppColors? = null
        var dark: AppColors? = null
        var type: Typography? = null
        compose.setContent {
            DailyProgressTheme(darkTheme = false) {
                light = MaterialTheme.appColors
                type = MaterialTheme.typography
                DailyProgressTheme(darkTheme = true) { dark = MaterialTheme.appColors }
            }
        }
        compose.waitForIdle()
        assertEquals(LightAppColors, light)
        assertEquals(DarkAppColors, dark)
        assertSame(AppTypography, type)
    }
}
