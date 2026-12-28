// Tests that the current weather is one part on the page itself: the clock, the globe, the temperature and the facts in the middle, without boxes, readable on every theme.
package com.weatherapp.libre

import android.graphics.Rect
import android.view.View
import android.widget.ImageView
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
import org.robolectric.util.ReflectionHelpers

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

    private fun place(id: Int) = place(screen.main.findViewById<View>(id))

    private fun page() = screen.page(InlineSubTab.CURRENT)

    @Test
    fun allOfItStandsOnThePageWithoutBoxes() {
        screen.open()
        val parts = page().withDescendants()
        for (id in PARTS) assertTrue(screen.main.resources.getResourceEntryName(id), parts.any { it.id == id })
        for (part in parts) assertTrue("$part", part !is MaterialCardView && part.elevation == 0f)
        var holder = page().parent as View
        while (holder.id != R.id.scrollMain) {
            assertTrue("$holder is a cell", holder !is MaterialCardView && holder.background == null && holder.elevation == 0f)
            holder = holder.parent as View
        }
    }

    private fun checkPlaces() {
        screen.open()
        val row = place(screen.row(InlineSubTab.HOURLY))
        val middle = row.exactCenterX()
        for ((above, below) in PARTS.map(::place).zipWithNext()) assertTrue("$above, $below", above.bottom <= below.top)
        for (id in PARTS + TEXTS_IN_THE_MIDDLE) assertEquals(screen.main.resources.getResourceEntryName(id), middle, place(id).exactCenterX(), 1f)
        for (id in PARTS) assertEquals("As wide as a row", listOf(row.left, row.right), place(id).run { listOf(left, right) })
        assertEquals("As between two groups", dp(24), place(screen.row(InlineSubTab.HOURLY)).top - place(R.id.layoutMetricMoon).bottom)
    }

    @Test
    fun itsPartsStandInTheMiddleOneUnderTheOther() = checkPlaces()

    @Test
    @Config(qualifiers = "de-w411dp-h891dp-xhdpi")
    fun theyDoOnAWiderPhoneToo() = checkPlaces()

    /** "Переменная облачность" takes two lines then, and the icon stands above them. */
    @Test
    @Config(qualifiers = "ru-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun longWordsForTheWeatherStandInTheMiddleToo() {
        val json = forecastJson(edmontonZone, minutesAgo(0), 5.5).replace(""""weather_code":3,""", """"weather_code":2,""")
        screen.preferences.storeForecastFile(edmonton, json, System.currentTimeMillis())
        screen.open()
        val middle = place(R.id.globe).exactCenterX()
        val (icon, words) = place(R.id.ivMainConditionIcon) to place(R.id.tvMainCondition)
        assertTrue("$icon, $words", icon.bottom <= words.top)
        assertEquals(listOf(middle, middle), listOf(icon.exactCenterX(), words.exactCenterX()))
        assertEquals(android.view.Gravity.CENTER_HORIZONTAL, screen.main.binding.tvMainCondition.gravity and android.view.Gravity.HORIZONTAL_GRAVITY_MASK)
    }

    @Test
    fun theFactsStandSideBySide() {
        screen.open()
        val sun = SUN.map(::place)
        assertTrue("West is on the left: $sun", sun[0].right <= sun[1].left && sun[1].right <= sun[2].left)
        assertEquals(1, sun.map { it.top to it.bottom }.distinct().size)
        val (wind, air, uv, visibility) = AIR.map(::place)
        assertTrue(wind.right <= air.left && wind.top == air.top && wind.bottom == uv.top && uv.right <= visibility.left && uv.top == visibility.top)
    }

    /** In French "Ensoleillement total" takes two lines beside "Coucher du soleil". */
    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun theValuesBesideEachOtherStandOnOneLevel() {
        screen.open()
        assertEquals(1, listOf(R.id.tvSunset, R.id.tvTotalDaylight, R.id.tvSunrise).map { place(it).top }.distinct().size)
        assertEquals(1, listOf(R.id.tvSunsetAzimuth, R.id.tvSunriseAzimuth).map { place(it).top }.distinct().size)
    }

    /** With the letters so large that a word has no room beside the others, each fact has a line of its own. */
    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun withTheLargestLettersTheFactsStandUnderEachOther() {
        screen.open()
        val row = place(screen.row(InlineSubTab.HOURLY))
        val sun = SUN.map(::place)
        for (place in sun) assertEquals(listOf(row.left, row.right), listOf(place.left, place.right))
        for ((above, below) in sun.zipWithNext()) assertEquals(above.bottom, below.top)
    }

    /** On a phone that lies on its side the globe leaves room for the temperature. */
    @Test
    @Config(qualifiers = "en-w740dp-h360dp-land-xhdpi")
    fun onItsSideThePhoneShowsTheWholeGlobe() {
        screen.open()
        assertEquals(dp(216), screen.main.binding.globe.height)
    }

    // Colours

    @Test
    fun onEveryThemeItCanBeRead() {
        screen.open()
        for (mode in THEMES) {
            screen.preferences.saveThemeMode(mode)
            screen.main.themeManager.applyTheme(mode)
            val palette: ColorPalette = BoutiqueThemeEngine.getThemePalette(mode)
            val texts = page().withDescendants().filterIsInstance<TextView>().filter { it.text.isNotEmpty() }
            assertTrue("Only ${texts.size} texts", texts.size > 20)
            for (text in texts) {
                val contrast = ColorUtils.calculateContrast(text.currentTextColor, palette.background)
                assertTrue("Theme $mode: '${text.text}' has a contrast of $contrast", contrast >= 4.5)
            }
            for (icon in page().withDescendants().filterIsInstance<ImageView>().filter { it.visibility == View.VISIBLE }) {
                val contrast = ColorUtils.calculateContrast(ReflectionHelpers.getField(checkNotNull(icon.colorFilter), "mColor"), palette.background)
                assertTrue("Theme $mode: ${screen.main.resources.getResourceEntryName(icon.id)} has a contrast of $contrast", contrast >= 3)
            }
            for (cells in page().withDescendants().filterIsInstance<LinedCells>()) assertEquals(palette.dividerColor, cells.lineColour)
        }
    }

    companion object {
        /** From top to bottom. */
        private val PARTS = listOf(R.id.layoutPlaceClock, R.id.globe, R.id.layoutHeroSection, R.id.layoutSunFacts, R.id.layoutAirFacts, R.id.layoutMetricMoon)
        private val TEXTS_IN_THE_MIDDLE = listOf(R.id.tvPlaceTime, R.id.tvPlaceDate, R.id.tvCurrentTemp, R.id.tvFeelsLike, R.id.tvTotalDaylight)
        private val SUN = listOf(R.id.layoutMetricSunset, R.id.layoutMetricDaylight, R.id.layoutMetricSunrise)
        private val AIR = listOf(R.id.layoutMetricWind, R.id.layoutMetricAqi, R.id.layoutMetricUv, R.id.layoutMetricVisibility)

        val THEMES = listOf(
            LocationPreferences.THEME_LIGHT, LocationPreferences.THEME_DARK, LocationPreferences.THEME_CREMA, LocationPreferences.THEME_CHARCOAL,
            LocationPreferences.THEME_COBALT, LocationPreferences.THEME_JADE, LocationPreferences.THEME_AURORA, LocationPreferences.THEME_TERRACOTTA,
            LocationPreferences.THEME_FROST, LocationPreferences.THEME_ORANGE_GROVE, LocationPreferences.THEME_FRUTIGER_AERO, LocationPreferences.THEME_HARDY_HERON
        )
    }
}
