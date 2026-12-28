// Draws every page, screen, dialog and widget to look at, and the current weather on every theme. Runs only when SCREEN_PICTURES names a folder.
package com.weatherapp.libre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], qualifiers = "en-w360dp-h1400dp-xhdpi",
    shadows = [ShadowUpdateFactory::class], instrumentedPackages = ["com.google.android.play.core.appupdate"]
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EveryScreenPictureTest {

    private val localeBefore = Locale.getDefault()

    private val folder = System.getenv("SCREEN_PICTURES")?.let(::File)
    private var screen: MainScreenHarness? = null

    @Before
    fun setUp() = assumeTrue("SCREEN_PICTURES is not set", folder != null)

    @After
    fun tearDown() {
        screen?.close()
        endOfLook(localeBefore)
    }

    private fun open(theme: Int): Pair<MainScreenHarness, EveryScreen> {
        screen?.close()
        val new = MainScreenHarness().also { screen = it }
        new.setAnimations(false)
        new.preferences.saveThemeMode(theme)
        val places = EveryScreen(new)
        places.store()
        new.open()
        settle(new)
        return new to places
    }

    /** What is worked out off the main thread. */
    private fun settle(screen: MainScreenHarness) = repeat(20) {
        shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(100))
        Thread.sleep(30)
    }

    private fun draw(view: View, background: Int): Bitmap {
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor(background)
        view.draw(canvas)
        return picture
    }

    private fun save(name: String, picture: Bitmap) {
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Several pictures at half their size beside each other, at most six in a row. */
    private fun sheet(name: String, pictures: List<Bitmap>) {
        val (width, height) = pictures.maxOf { it.width / 2 } + 10 to pictures.maxOf { it.height / 2 } + 10
        val columns = minOf(6, pictures.size)
        val all = Bitmap.createBitmap(width * columns, height * ((pictures.size + columns - 1) / columns), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(all)
        canvas.drawColor(android.graphics.Color.GRAY)
        for ((place, picture) in pictures.withIndex()) {
            val small = Bitmap.createScaledBitmap(picture, picture.width / 2, picture.height / 2, true)
            canvas.drawBitmap(small, (place % columns * width).toFloat(), (place / columns * height).toFloat(), null)
        }
        save(name, all)
    }

    private fun currentWeather(theme: Int): Bitmap = draw(open(theme).first.main.binding.root, BoutiqueThemeEngine.getThemePalette(theme).background)

    @Test
    fun currentWeatherOnEveryTheme() = sheet("current-all-themes", CurrentWeatherLookTest.THEMES.map(::currentWeather))

    @Test
    fun currentWeatherAt100() {
        save("current-light", currentWeather(LocationPreferences.THEME_LIGHT))
        save("current-dark", currentWeather(LocationPreferences.THEME_DARK))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h2400dp-xhdpi", fontScale = 2f)
    fun currentWeatherAt200() =
        sheet("current-letters-x2", listOf(LocationPreferences.THEME_LIGHT, LocationPreferences.THEME_DARK).map(::currentWeather))

    @Test
    @Config(qualifiers = "en-w600dp-h1400dp-xhdpi")
    fun currentWeatherOnAWideScreen() = save("current-600dp", currentWeather(LocationPreferences.THEME_LIGHT))

    /** Everything, on sheets of six. */
    private fun everything(name: String, theme: Int) {
        val pictures = mutableListOf<Bitmap>()
        open(theme).second.visit { _, root -> pictures += draw(root, BoutiqueThemeEngine.getThemePalette(theme).background) }
        pictures.chunked(6).forEachIndexed { number, some -> sheet("$name-${number + 1}", some) }
    }

    /** The main page closed and with each section open, and one screen of the settings, in every language; the widgets are in [NoCutWidgetTextTest]. */
    @Test
    fun theMainPageInEveryLanguage() {
        for (language in listOf("en", "fr", "de", "es", "in", "pt", "ru")) {
            Look(language, 1f).set()
            val pictures = mutableListOf<Bitmap>()
            val shown = InlineSubTab.entries.map { "main-${it.name.lowercase()}" } + listOf("main", "main-closed", "alerts")
            open(LocationPreferences.THEME_LIGHT).second.visit({ it in shown }) { _, root ->
                pictures += draw(root, BoutiqueThemeEngine.LIGHT_PALETTE.background)
            }
            pictures.chunked(5).forEachIndexed { number, some -> sheet("language-$language-${number + 1}", some) }
        }
    }

    /** At full size: a Canadian warning and a European one. */
    @Test
    fun theWarnings() {
        for ((language, letters) in listOf("en" to 1f, "fr" to 1f, "en" to 2f)) {
            Look(language, letters).set()
            open(LocationPreferences.THEME_LIGHT).second.visit({ it == "warning-details" }) { _, root ->
                save("warnings-$language-x${letters.toInt()}", draw(root, BoutiqueThemeEngine.LIGHT_PALETTE.background))
            }
        }
    }

    @Test
    fun everythingInEnglish() = everything("all-en", LocationPreferences.THEME_CREMA)

    @Test
    fun everythingDark() = everything("all-en-dark", LocationPreferences.THEME_JADE)

    @Test
    @Config(qualifiers = "fr-w360dp-h1400dp-xhdpi")
    fun everythingInFrench() = everything("all-fr", LocationPreferences.THEME_LIGHT)

    @Test
    @Config(qualifiers = "en-w360dp-h2400dp-xhdpi", fontScale = 2f)
    fun everythingWithTheLargestLetters() = everything("all-en-x2", LocationPreferences.THEME_LIGHT)

    @Test
    @Config(qualifiers = "fr-w360dp-h2400dp-xhdpi", fontScale = 2f)
    fun everythingInFrenchWithTheLargestLetters() = everything("all-fr-x2", LocationPreferences.THEME_LIGHT)
}
