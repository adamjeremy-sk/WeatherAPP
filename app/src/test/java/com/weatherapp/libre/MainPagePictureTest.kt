// Draws the real main page (closed, Natural Light open, Hourly open, the current weather open and closed) and Organize Menu to look at, light and dark. Runs only when MAIN_PAGE_PICTURES names a folder.
package com.weatherapp.libre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w400dp-h840dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainPagePictureTest {

    private val folder = System.getenv("MAIN_PAGE_PICTURES")?.let(::File)
    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        assumeTrue("MAIN_PAGE_PICTURES is not set", folder != null)
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
    }

    @After
    fun tearDown() {
        if (::screen.isInitialized) screen.close()
        RuntimeEnvironment.setFontScale(1f)
    }

    private fun mainPage(open: InlineSubTab?): View {
        if (open != null) screen.tap(open)
        return screen.main.binding.root
    }

    private fun organizeMenu(): View {
        screen.main.settingsDialogManager.showMenuOrganizationScreen()
        return ShadowDialog.getLatestDialog().window!!.decorView
    }

    /** What [show] brings to the screen, in the light and in the dark theme; [start] is the section of the start. */
    private fun draw(name: String, start: InlineSubTab = InlineSubTab.CURRENT, show: () -> View) {
        for ((theme, mode) in listOf("light" to LocationPreferences.THEME_LIGHT, "dark" to LocationPreferences.THEME_DARK)) {
            screen.preferences.saveThemeMode(mode)
            screen.preferences.menu.saveDefaultLaunchSubTab(start)
            screen.open()
            val view = show()
            repeat(20) {
                shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(100))
                Thread.sleep(50) // what is worked out off the main thread
            }
            val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(picture))
            File(folder, "$name-$theme.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (theme == "light") screen.controller.pause().stop().destroy()
        }
    }

    /** On a tall screen, so that the whole page is in the picture. */
    @Test
    @Config(qualifiers = "en-w400dp-h1350dp-xhdpi")
    fun allClosed() = draw("main-closed") { mainPage(null) }

    @Test
    fun naturalLightOpen() = draw("main-natural-light") { mainPage(InlineSubTab.NATURAL_LIGHT) }

    @Test
    fun hourlyOpen() = draw("main-hourly") { mainPage(InlineSubTab.HOURLY) }

    @Test
    @Config(qualifiers = "fr-w360dp-h2500dp-xhdpi")
    fun largestLettersInFrench() {
        RuntimeEnvironment.setFontScale(2f)
        draw("main-closed-french-letters-x2") { mainPage(null) }
    }

    /** The row of the current weather, 720 px wide: open, closed, and closed with an old forecast. */
    private fun drawCurrentWeather(name: String) {
        draw("$name-open") { mainPage(null) }
        screen.controller.pause().stop().destroy()
        draw("$name-closed") { mainPage(InlineSubTab.CURRENT) }
        screen.controller.pause().stop().destroy()
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(180), 5.5)
        draw("$name-old-closed") { mainPage(InlineSubTab.CURRENT) }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h1300dp-xhdpi")
    fun currentWeather() = drawCurrentWeather("current")

    @Test
    @Config(qualifiers = "en-w360dp-h2300dp-xhdpi")
    fun currentWeatherWithTheLargestLetters() {
        RuntimeEnvironment.setFontScale(2f)
        drawCurrentWeather("current-letters-x2")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h2300dp-xhdpi")
    fun currentWeatherWithTheLargestLettersInFrench() {
        RuntimeEnvironment.setFontScale(2f)
        drawCurrentWeather("current-french-letters-x2")
    }

    /** The 7 days are the start section, and Solunar is hidden. */
    private fun drawOrganizeMenu(name: String) {
        screen.preferences.menu.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { it != InlineSubTab.SOLUNAR })
        draw(name, InlineSubTab.SEVEN_DAY, ::organizeMenu)
    }

    @Test
    @Config(qualifiers = "en-w400dp-h1000dp-xhdpi")
    fun organizeMenuOpen() = drawOrganizeMenu("organize-menu")

    @Test
    @Config(qualifiers = "fr-w360dp-h2500dp-xhdpi")
    fun organizeMenuWithTheLargestLettersInFrench() {
        RuntimeEnvironment.setFontScale(2f)
        drawOrganizeMenu("organize-menu-french-letters-x2")
    }
}
