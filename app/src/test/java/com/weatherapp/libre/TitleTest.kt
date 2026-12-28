// Tests the title of the main page, the name of the place: its words stay whole at the start and at a change of place, with letters of every size, by day and in the dark theme.
package com.weatherapp.libre

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
// A sandbox of its own by a package that does not exist, as in ThemeSettingsScreenTest: this test changes between day and night, and
// AppCompat would build again the screens that other test classes left open, which change it back.
@Config(sdk = [34], instrumentedPackages = ["com.weatherapp.libre.ownsandbox.title"])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TitleTest {

    private val localeBefore = Locale.getDefault()
    private var screen: MainScreenHarness? = null

    @After
    fun tearDown() {
        screen?.close()
        endOfLook(localeBefore)
    }

    private fun place(name: String, region: String) = edmonton.copy(id = name.hashCode().toLong(), name = name, admin1 = region)

    private val places = listOf(
        place("Regina", "Saskatchewan"), place("Garmisch-Partenkirchen", "Mecklenburg-Vorpommern"), place("Pietermaritzburg", "KwaZulu-Natal"),
        place("Ottawa", "Ontario"), place("Llanfairpwllgwyngyll", "Wales")
    )

    /** The title of each place, opened with it and changed to from another. */
    private fun cutAt(letters: Float, width: Int, theme: Int): List<String> {
        val cut = mutableListOf<String>()
        for (place in places) for (isAtStart in listOf(true, false)) {
            screen?.close()
            Look("en", letters, width).set()
            val screen = MainScreenHarness().also { this.screen = it }
            screen.setAnimations(false)
            screen.preferences.saveThemeMode(theme)
            if (isAtStart) screen.preferences.saveTabLocation(0, place)
            screen.open()
            if (!isAtStart) screen.main.weatherDisplayManager.showPlace(place)
            screen.idle()
            val title = screen.main.binding.tvLocationName
            assertEquals(place.displayName, title.text.toString().replace("\u200b", ""))
            cut += title.cutTexts().map { "$letters, $width dp, theme $theme, ${if (isAtStart) "start" else "change"}: $it" }
        }
        return cut
    }

    private fun check(theme: Int) =
        assertEquals("", listOf(1f, 1.3f, 2f).flatMap { letters -> listOf(360, 411).flatMap { cutAt(letters, it, theme) } }.joinToString("\n"))

    @Test
    fun itsWordsStayWhole() = check(LocationPreferences.THEME_LIGHT)

    /** The theme of the night is a file of its own, and there no text kept its words whole. */
    @Test
    fun itsWordsStayWholeInTheDarkTheme() = check(LocationPreferences.THEME_DARK)

    /** A name is never made smaller than with the usual letters where a line can end at a hyphen instead. */
    @Test
    fun aNameWithAHyphenTakesAnotherLineAndKeepsLargeLetters() {
        Look("en", 2f).set()
        val screen = MainScreenHarness().also { this.screen = it }
        screen.preferences.saveTabLocation(0, places[1])
        screen.open()
        val title = screen.main.binding.tvLocationName
        val lines = (0 until title.lineCount).map { title.layout.text.substring(title.layout.getLineStart(it), title.layout.getLineEnd(it)).trim(' ', '\u200b') }
        assertEquals(listOf("Garmisch-", "Partenkirchen,", "Mecklenburg-", "Vorpommern"), lines)
    }
}
