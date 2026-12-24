// Draws the real main page to look at: closed, with Natural Light open and with Hourly open, light and dark. Runs only when MAIN_PAGE_PICTURES names a folder.
package com.weatherapp.libre

import android.graphics.Bitmap
import android.graphics.Canvas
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

    /** The screen as it is [open], in the light and in the dark theme. */
    private fun draw(name: String, open: InlineSubTab?) {
        for ((theme, mode) in listOf("light" to LocationPreferences.THEME_LIGHT, "dark" to LocationPreferences.THEME_DARK)) {
            screen.preferences.saveThemeMode(mode)
            screen.preferences.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
            screen.open()
            if (open != null) screen.tap(open)
            repeat(20) {
                shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(100))
                Thread.sleep(50) // what is worked out off the main thread
            }
            val view = screen.main.binding.root
            val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(picture))
            File(folder, "$name-$theme.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (theme == "light") screen.controller.pause().stop().destroy()
        }
    }

    /** On a tall screen, so that the whole page is in the picture. */
    @Test
    @Config(qualifiers = "en-w400dp-h1350dp-xhdpi")
    fun allClosed() = draw("main-closed", null)

    @Test
    fun naturalLightOpen() = draw("main-natural-light", InlineSubTab.NATURAL_LIGHT)

    @Test
    fun hourlyOpen() = draw("main-hourly", InlineSubTab.HOURLY)

    @Test
    @Config(qualifiers = "fr-w360dp-h1700dp-xhdpi")
    fun largestLettersInFrench() {
        RuntimeEnvironment.setFontScale(2f)
        draw("main-closed-french-letters-x2", null)
    }
}
