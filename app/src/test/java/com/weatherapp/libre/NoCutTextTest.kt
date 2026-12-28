// Tests that no text of the app is cut: every page, screen and dialog, in every language of the app, with usual and the largest letters, and with longer words.
package com.weatherapp.libre

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowUpdateFactory::class], instrumentedPackages = ["com.google.android.play.core.appupdate"])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoCutTextTest {

    private val localeBefore = Locale.getDefault()

    private var screen: MainScreenHarness? = null

    @After
    fun tearDown() {
        screen?.close()
        endOfLook(localeBefore)
    }

    /**
     * What ends in "…", or breaks, on purpose:
     * - the name of a place on a tab, longer than a tab can be: a screen reader reads it whole;
     * - names of files and the start of their content in the list of cached data, which have no words;
     * - the library's own calendar, whose cells and buttons have fixed sizes.
     */
    private fun isAllowed(place: String, text: CutText): Boolean = when (place) {
        "cache-entries" -> '_' in text.text || '{' in text.text
        "date-of-the-moon" -> true
        else -> "tabLayoutLocations" in text.name && text.fault == "ends in an ellipsis" && text.text.length > 20
    }

    /** The cut texts of every place in this look, each with the look. */
    private fun cutIn(look: Look, withLongerTexts: Boolean = false, theme: Int = LocationPreferences.THEME_LIGHT): List<String> {
        screen?.close()
        look.set()
        ShadowSettings.set24HourTimeFormat(look.language != "en") // times with AM and PM are longer
        val screen = MainScreenHarness().also { this.screen = it }
        screen.setAnimations(false)
        screen.preferences.saveThemeMode(theme)
        val places = EveryScreen(screen)
        places.store()
        screen.open()
        val cut = mutableListOf<String>()
        places.visit { name, root ->
            val view = if (withLongerTexts) root.withLongerTexts() else root
            cut += view.cutTexts().filterNot { isAllowed(name, it) }.map { "$look | $name • $it" }
        }
        return cut.distinct()
    }

    /** With usual and the largest letters, and those in between where [ALL_LOOKS] asks for them or [inBetween] says so. */
    private fun check(language: String, inBetween: Boolean = false) {
        val sizes = if (inBetween || ALL_LOOKS) listOf(1f, 1.3f, 2f) else listOf(1f, 2f)
        assertEquals("", sizes.flatMap { cutIn(Look(language, it)) }.joinToString("\n"))
    }

    @Test
    fun english() = check("en")

    @Test
    fun french() = check("fr")

    @Test
    fun german() = check("de")

    @Test
    fun spanish() = check("es")

    @Test
    fun indonesian() = check("in")

    @Test
    fun portuguese() = check("pt")

    @Test
    fun russian() = check("ru", inBetween = true)

    /** The dark themes have a file of their own, which can differ from that of the day. */
    @Test
    fun germanInTheDark() = assertEquals("", cutIn(Look("de", 2f), theme = LocationPreferences.THEME_DARK).joinToString("\n"))

    /** Tablets and unfolded phones have no layout of their own yet, but all can be read there. */
    @Test
    fun onWideWindows() = assertEquals("", listOf(Look("de", 1f, 800), Look("de", 2f, 800), Look("en", 1f, 1280)).flatMap { cutIn(it) }.joinToString("\n"))

    /** For the languages to come. */
    @Test
    fun longerWords() = assertEquals("", cutIn(Look("en", 1f), withLongerTexts = true).joinToString("\n"))

    @Test
    fun longerWordsWithTheLargestLetters() = assertEquals("", cutIn(Look("en", 2f), withLongerTexts = true).joinToString("\n"))

    private companion object {
        val ALL_LOOKS = System.getenv("ALL_LOOKS") != null
    }
}
