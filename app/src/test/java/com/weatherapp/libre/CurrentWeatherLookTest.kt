// Tests that the current weather stands directly on the page: its parts have the look, the width and the gaps of the page's rows, on every theme.
package com.weatherapp.libre

import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.google.android.material.card.MaterialCardView
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CurrentWeatherLookTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
    }

    @After
    fun tearDown() = screen.close()

    private fun dp(value: Int) = (value * screen.main.resources.displayMetrics.density).toInt()

    /** In the page, whatever is scrolled. */
    private fun place(view: View) = Rect(0, 0, view.width, view.height).also { screen.main.binding.scrollMain.offsetDescendantRectToMyCoords(view, it) }

    private fun hero(): View = screen.main.findViewById(R.id.layoutHeroSection)

    private fun tiles(): List<View> = TILES.map { screen.main.findViewById(it) }

    @Test
    fun noBigCellHoldsThePartsTogether() {
        screen.open()
        var holder = hero().parent as View
        while (holder.id != R.id.scrollMain) {
            assertTrue("$holder is a cell", holder !is MaterialCardView && holder.background == null && holder.elevation == 0f)
            holder = holder.parent as View
        }
        assertEquals("They open and close as one", screen.page(InlineSubTab.CURRENT), hero().parent)
        for (tile in tiles()) assertTrue(generateSequence(tile.parent) { it.parent }.any { it === screen.page(InlineSubTab.CURRENT) })
    }

    private fun checkPlaces() {
        screen.open()
        val row = place(screen.row(InlineSubTab.CURRENT))
        val next = place(screen.row(InlineSubTab.HOURLY))
        assertEquals("The rows", dp(16), row.left)
        val hero = place(hero())
        assertEquals("The hero part is as wide as a row", listOf(row.left, row.right), listOf(hero.left, hero.right))
        assertEquals("Under the row", dp(8), hero.top - row.bottom)

        val pairs = tiles().map(::place).chunked(2)
        assertEquals("Under the hero part", dp(8), pairs.first()[0].top - hero.bottom)
        for ((left, right) in pairs) {
            assertEquals("Edges", listOf(row.left, row.right), listOf(left.left, right.right))
            assertEquals("Between the columns", dp(8), right.left - left.right)
            assertEquals("As wide", left.width(), right.width())
            assertEquals("As high", listOf(left.top, left.bottom), listOf(right.top, right.bottom))
            assertTrue("${left.height()}", left.height() >= dp(82))
        }
        for ((above, below) in pairs.zipWithNext()) assertEquals("Between the lines", dp(8), below[0].top - above[0].bottom)
        assertEquals("As between two groups", dp(24), next.top - pairs.last()[0].bottom)
    }

    @Test
    fun thePartsStandInTheMeasureOfTheRows() = checkPlaces()

    @Test
    @Config(qualifiers = "en-w600dp-h1000dp-xhdpi")
    fun theyDoOnAWideScreenToo() = checkPlaces()

    /** With the letters so large that a word has no room in half the width, each tile has a line of its own. */
    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun withTheLargestLettersTheTilesStandUnderEachOther() {
        screen.open()
        val row = place(screen.row(InlineSubTab.CURRENT))
        val places = tiles().map(::place)
        for (place in places) assertEquals(listOf(row.left, row.right), listOf(place.left, place.right))
        for ((above, below) in places.zipWithNext()) assertEquals(dp(8), below.top - above.bottom)
    }

    /** The button that stops an easter egg leaves no gap when it is hidden. */
    @Test
    fun theLabelsOfHighAndLowStandInTheMiddle() {
        screen.open()
        for (tile in tiles().take(2)) {
            val label = tile.withDescendants().filterIsInstance<TextView>().first()
            assertEquals(place(tile).exactCenterX(), place(label).exactCenterX(), 1f)
        }
    }

    // Colours

    private fun fillOf(view: View): Int = (view.background as GradientDrawable).color!!.defaultColor

    private fun checkText(what: String, text: TextView, fill: Int) {
        val contrast = ColorUtils.calculateContrast(text.currentTextColor, fill)
        assertTrue("$what: '${text.text}' has a contrast of $contrast", contrast >= 4.5)
    }

    @Test
    fun onEveryThemeThePartsLookLikeTheRowsAndCanBeRead() {
        screen.open()
        for (mode in THEMES) {
            screen.preferences.saveThemeMode(mode)
            screen.main.themeManager.applyTheme(mode)
            val palette: ColorPalette = BoutiqueThemeEngine.getThemePalette(mode)
            for (part in listOf(hero()) + tiles()) {
                val fill = when (part.id) {
                    R.id.cardHighTemp -> palette.tempHighBg
                    R.id.cardLowTemp -> palette.tempLowBg
                    else -> palette.surfaceCard
                }
                val name = "Theme $mode, ${part.resources.getResourceEntryName(part.id)}"
                assertEquals(name, fill, fillOf(part))
                assertEquals("$name: the corners of the rows", dp(16).toFloat(), (part.background as GradientDrawable).cornerRadius, 0f)
                val texts = part.withDescendants().filterIsInstance<TextView>().filter { it.text.isNotEmpty() }
                assertTrue(name, texts.isNotEmpty())
                for (text in texts) checkText(name, text, fill)
            }
        }
    }

    companion object {
        val TILES = listOf(
            R.id.cardHighTemp, R.id.cardLowTemp, R.id.layoutMetricWind, R.id.layoutMetricAqi, R.id.layoutMetricUv, R.id.layoutMetricVisibility,
            R.id.layoutMetricSunrise, R.id.layoutMetricSunset, R.id.layoutMetricDaylight, R.id.layoutMetricMoon
        )

        val THEMES = listOf(
            LocationPreferences.THEME_LIGHT, LocationPreferences.THEME_DARK, LocationPreferences.THEME_CREMA, LocationPreferences.THEME_CHARCOAL,
            LocationPreferences.THEME_COBALT, LocationPreferences.THEME_JADE, LocationPreferences.THEME_AURORA, LocationPreferences.THEME_TERRACOTTA,
            LocationPreferences.THEME_FROST, LocationPreferences.THEME_ORANGE_GROVE, LocationPreferences.THEME_FRUTIGER_AERO, LocationPreferences.THEME_HARDY_HERON
        )
    }
}
