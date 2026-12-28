// Tests that each theme mode colours the main screen and the system bar icons, the system mode included.
package com.weatherapp.libre

import android.graphics.drawable.ColorDrawable
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE) // for the bold texts, which have the first colour
class ThemeManagerTest {

    private class Screen(val activity: ThemedTestActivity, val binding: ActivityMainBinding, val themes: ThemeManager)

    private fun screen(): Screen {
        val activity = Robolectric.buildActivity(ThemedTestActivity::class.java).setup().get()
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        return Screen(activity, binding, ThemeManager(activity, binding, LocationPreferences(activity)))
    }

    private val lightModes = mapOf(
        LocationPreferences.THEME_LIGHT to BoutiqueThemeEngine.LIGHT_PALETTE,
        LocationPreferences.THEME_CREMA to BoutiqueThemeEngine.CREMA_PALETTE,
        LocationPreferences.THEME_FROST to BoutiqueThemeEngine.FROST_PALETTE,
        LocationPreferences.THEME_FRUTIGER_AERO to BoutiqueThemeEngine.FRUTIGER_AERO_PALETTE,
        LocationPreferences.THEME_ORANGE_GROVE to BoutiqueThemeEngine.ORANGE_GROVE_PALETTE,
        LocationPreferences.THEME_TERRACOTTA to BoutiqueThemeEngine.TERRACOTTA_PALETTE
    )

    private val darkModes = mapOf(
        LocationPreferences.THEME_DARK to BoutiqueThemeEngine.DARK_PALETTE,
        LocationPreferences.THEME_AURORA to BoutiqueThemeEngine.AURORA_PALETTE,
        LocationPreferences.THEME_CHARCOAL to BoutiqueThemeEngine.CHARCOAL_PALETTE,
        LocationPreferences.THEME_COBALT to BoutiqueThemeEngine.COBALT_PALETTE,
        LocationPreferences.THEME_HARDY_HERON to BoutiqueThemeEngine.HARDY_HERON_PALETTE,
        LocationPreferences.THEME_JADE to BoutiqueThemeEngine.JADE_PALETTE
    )

    private fun Screen.assertShows(palette: ColorPalette, label: String) {
        assertEquals("$label: background", palette.background, (binding.main.background as ColorDrawable).color)
        assertEquals("$label: drawer", palette.surfaceCard, (binding.drawerScrollView.background as ColorDrawable).color)
        assertEquals("$label: main text", palette.textPrimary, binding.tvCurrentTemp.currentTextColor)
        // It stands on the page, not on a card. Of a palette whose second colour is too pale for the page, the text has a stronger one
        if (ColorUtils.calculateContrast(palette.textSecondary, palette.background) >= 4.5) {
            assertEquals("$label: second text", palette.textSecondary, binding.tvFeelsLike.currentTextColor)
        }
        assertTrue("$label: second text", ColorUtils.calculateContrast(binding.tvFeelsLike.currentTextColor, palette.background) >= 4.5)
    }

    private fun Screen.assertDarkBarIcons(expected: Boolean, label: String) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        assertEquals("$label: status bar", expected, bars.isAppearanceLightStatusBars)
        assertEquals("$label: navigation bar", expected, bars.isAppearanceLightNavigationBars)
    }

    @Test
    fun everyLightModeGivesItsPaletteAndDarkBarIcons() {
        val screen = screen()
        for ((mode, palette) in lightModes) {
            screen.themes.applyTheme(mode)
            screen.assertShows(palette, "mode $mode")
            screen.assertDarkBarIcons(true, "mode $mode")
        }
    }

    @Test
    fun everyDarkModeGivesItsPaletteAndLightBarIcons() {
        val screen = screen()
        for ((mode, palette) in darkModes) {
            screen.themes.applyTheme(mode)
            screen.assertShows(palette, "mode $mode")
            screen.assertDarkBarIcons(false, "mode $mode")
        }
    }

    @Test
    fun theSystemModeFollowsTheLightOrDarkSettingAndItsChange() {
        RuntimeEnvironment.setQualifiers("+notnight")
        screen().run {
            themes.applyTheme(LocationPreferences.THEME_SYSTEM)
            assertShows(BoutiqueThemeEngine.LIGHT_PALETTE, "light phone")
            assertDarkBarIcons(true, "light phone")
        }

        RuntimeEnvironment.setQualifiers("+night")
        screen().run {
            themes.applyTheme(LocationPreferences.THEME_SYSTEM)
            assertShows(BoutiqueThemeEngine.DARK_PALETTE, "dark phone")
            assertDarkBarIcons(false, "dark phone")
        }
    }

    @Test
    fun aChosenModeIgnoresThePhoneSetting() {
        RuntimeEnvironment.setQualifiers("+night")
        screen().run {
            themes.applyTheme(LocationPreferences.THEME_CREMA)
            assertShows(BoutiqueThemeEngine.CREMA_PALETTE, "Crema on a dark phone")
        }
    }

    @Test
    fun anUnknownSavedModeFallsBackToTheDarkPalette() {
        val screen = screen()
        LocationPreferences(screen.activity).saveThemeMode(99)

        screen.themes.applyTheme(LocationPreferences(screen.activity).getThemeMode())

        screen.assertShows(BoutiqueThemeEngine.DARK_PALETTE, "mode 99")
    }
}
