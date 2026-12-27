// Tests the row above the current weather on the real main page: it opens and closes the card alone, says what the card shows, and stays under the finger.
package com.weatherapp.libre

import android.content.Intent
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val CURRENT = InlineSubTab.CURRENT

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CurrentWeatherRowTest {

    private lateinit var screen: MainScreenHarness

    private val scroll get() = screen.main.binding.scrollMain

    @Before
    fun setUp() {
        ShadowSettings.set24HourTimeFormat(true)
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.preferences.menu.saveDefaultLaunchSubTab(CURRENT) // no section open at the start
        store(edmonton, minutesAgo(0), -1.5)
        screen.preferences.storeForecast(montreal, montrealZone, minutesAgo(0), -7.5)
    }

    @After
    fun tearDown() = screen.close()

    /** Measured: [temperature] and Mainly Clear (code 1); the days are Overcast. */
    private fun store(place: LocationItem, fetched: Instant, temperature: Double) {
        val json = forecastJson(edmontonZone, fetched, temperature).replace(""""weather_code":3,""", """"weather_code":1,""")
        screen.preferences.storeForecastFile(place, json, fetched.toEpochMilli())
    }

    private fun assertCurrent(what: String, isOpen: Boolean) {
        assertEquals("$what: the card", if (isOpen) View.VISIBLE else View.GONE, screen.page(CURRENT).visibility)
        assertEquals("$what: the arrow", if (isOpen) 180f else 0f, screen.row(CURRENT).findViewById<View>(R.id.ivSectionArrow).rotation, 0f)
        val spoken = screen.button(CURRENT).contentDescription
        assertTrue("$what: $spoken", spoken.startsWith("Current Weather") && spoken.endsWith(if (isOpen) ", expanded" else ", collapsed"))
    }

    private fun back() {
        screen.main.onBackPressedDispatcher.onBackPressed()
        screen.idle()
    }

    // Open and closed

    @Test
    fun itIsOpenAtTheStartAndATapClosesAndOpensIt() {
        screen.open()
        assertCurrent("At the start", isOpen = true)
        screen.tap(CURRENT)
        assertCurrent("A tap", isOpen = false)
        screen.tap(CURRENT)
        assertCurrent("Another tap", isOpen = true)
    }

    @Test
    fun itAndTheSectionsLeaveEachOtherAlone() {
        screen.open()
        screen.tap(CURRENT)
        screen.tap(InlineSubTab.HOURLY)
        assertCurrent("Hourly opened", isOpen = false)
        screen.tap(InlineSubTab.SOLUNAR)
        screen.tap(InlineSubTab.SOLUNAR)
        assertCurrent("A section closed", isOpen = false)

        screen.tap(InlineSubTab.SEVEN_DAY)
        for (isOpen in listOf(true, false)) {
            screen.tap(CURRENT)
            assertCurrent("With the 7 days open", isOpen)
            assertEquals(listOf(InlineSubTab.SEVEN_DAY), screen.openPages())
            assertEquals(InlineSubTab.SEVEN_DAY, screen.main.astronomyManager.activeInlineSubTab)
            assertEquals(InlineSubTab.SEVEN_DAY.ordinal, screen.preferences.getSavedInlineSubTab())
        }
    }

    @Test
    fun itComesBackAsItWasAndIsOpenAtAFreshStart() {
        screen.open()
        screen.tap(CURRENT)
        screen.toTheBackAndToTheFront()
        assertCurrent("From the background", isOpen = false)
        screen.turnThePhone() // the same as when Android ended the app in the background
        assertCurrent("Turned", isOpen = false)

        val first = screen.main
        screen.main.themeManager.applyTheme(LocationPreferences.THEME_JADE)
        assertCurrent("Another theme", isOpen = false)
        screen.main.recreate() // light to dark
        screen.idle()
        assertNotSame(first, screen.main)
        assertCurrent("Built again for a theme", isOpen = false)

        screen.tap(CURRENT)
        screen.turnThePhone()
        assertCurrent("Opened and turned", isOpen = true)

        screen.tap(CURRENT)
        screen.controller.pause().stop().destroy()
        screen.open()
        assertCurrent("A fresh start", isOpen = true)
    }

    @Test
    fun backLeavesItAlone() {
        screen.open()
        screen.tap(CURRENT)
        screen.tap(InlineSubTab.HOURLY)
        back()
        assertEquals(emptyList<InlineSubTab>(), screen.openPages())
        assertCurrent("Back closed the section", isOpen = false)
        assertFalse(screen.main.isFinishing)
        back()
        assertCurrent("Back closes the app", isOpen = false)
        assertTrue(screen.main.isFinishing)
    }

    // The widget and the notification

    private fun tapTheWidget(section: InlineSubTab) {
        screen.main.handleWidgetIntent(
            Intent().putExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX, 1).putExtra(WeatherWidgetProvider.EXTRA_WIDGET_SUBTAB, section.name)
        )
        screen.idle()
    }

    @Test
    fun aTapOnTheWidgetOpensItAndGoesToTheTop() {
        screen.open()
        screen.tap(CURRENT)
        tapTheWidget(InlineSubTab.SOLUNAR)
        assertCurrent("A widget of another page", isOpen = false)

        screen.tap(InlineSubTab.HOURLY)
        assertTrue("Scrolled: ${scroll.scrollY}", scroll.scrollY > 0)
        repeat(2) {
            // closed, then open
            tapTheWidget(CURRENT)
            assertCurrent("The widget", isOpen = true)
            assertEquals(0, scroll.scrollY)
            assertEquals("-7.5°C", screen.text(R.id.tvCurrentTemp))
        }
    }

    @Test
    fun aTapOnANotificationGoesToTheTopAndOpensNothing() {
        screen.open()
        screen.tap(CURRENT)
        screen.tap(InlineSubTab.HOURLY)
        scroll.scrollBy(0, 300)
        screen.main.handleNotificationIntent(Intent().putExtra("EXTRA_LOCATION_KEY", GlobalAlertCache.cacheKey(montreal)))
        screen.idle()
        assertEquals(0, scroll.scrollY)
        assertEquals("Montreal", screen.main.weatherDisplayManager.currentLocation.name)
        assertCurrent("The notification", isOpen = false)
    }

    // What the row says

    private fun checkLine(what: String, expected: String, spoken: String = expected.replace(" • ", ", ")) {
        assertEquals(what, expected, screen.line(CURRENT))
        assertEquals(what, View.VISIBLE, screen.row(CURRENT).findViewById<View>(R.id.tvSectionFact).visibility)
        val heard = screen.button(CURRENT).contentDescription.toString()
        assertEquals(what, spoken, heard.substringAfter(", ").substringBeforeLast(", "))
    }

    private fun timeAt(moment: Instant, pattern: String, locale: Locale): String =
        moment.atZone(edmontonZone).format(DateTimeFormatter.ofPattern(pattern, locale))

    /** Opens the page within one minute, and gives the header of that minute. */
    private fun openAt(pattern: String, locale: Locale): String {
        keepClearOfTheEndOf(ChronoUnit.MINUTES, seconds = 20)
        val time = timeAt(Instant.now(), pattern, locale)
        screen.open()
        return time
    }

    @Test
    fun openItSaysDateAndTimeAndClosedTheWeather() {
        val time = openAt("EEE, MMM d • HH:mm", Locale.US).uppercase(Locale.US)
        checkLine("Open", "$time • Local Time")
        screen.tap(CURRENT)
        checkLine("Closed", "-1.5°C • Mainly Clear")
    }

    @Test
    fun itFollowsTheUnits() {
        screen.preferences.saveUnitSystem(UnitSystem.US_CUSTOMARY)
        screen.open()
        screen.tap(CURRENT)
        checkLine("-1.5 × 9 / 5 + 32", "29.3°F • Mainly Clear")
        screen.preferences.saveUnitSystem(UnitSystem.METRIC)
        screen.main.weatherDisplayManager.showInCurrentUnits()
        checkLine("While it is closed", "-1.5°C • Mainly Clear")
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun itSpeaksFrench() {
        val time = openAt("EEE d MMM • HH:mm", Locale.FRENCH).uppercase(Locale.FRENCH)
        checkLine("Open", "$time • Heure locale")
        screen.tap(CURRENT)
        checkLine("Closed", "-1,5°C • Généralement dégagé")
        assertEquals("Météo actuelle, -1,5°C, Généralement dégagé, réduit", screen.button(CURRENT).contentDescription)
    }

    private fun openWithOneOf(minutes: Long): Instant {
        val fetched = minutesAgo(minutes)
        store(edmonton, fetched, -1.5)
        screen.open()
        screen.awaitFailedLoad()
        return fetched
    }

    @Test
    fun anOldForecastSaysSoAlsoWhenItIsClosed() {
        val from = "Forecast from " + timeAt(openWithOneOf(minutes = 180), "EEE, MMM d • HH:mm", Locale.US)
        checkLine("Open", from)
        screen.tap(CURRENT)
        checkLine("Closed", "$from • -1.5°C • Mainly Clear")
        val line = screen.row(CURRENT).findViewById<TextView>(R.id.tvSectionFact)
        assertTrue("Whole, in ${line.layout.lineCount} lines", line.layout.lineCount == 2 && line.height >= line.layout.height)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi")
    fun anOldForecastSaysSoInFrench() {
        val from = "Prévisions de " + timeAt(openWithOneOf(minutes = 180), "EEE d MMM • HH:mm", Locale.FRENCH)
        screen.tap(CURRENT)
        checkLine("Closed", "$from • -1,5°C • Généralement dégagé")
    }

    /** Older than the user's cache time, but not an hour old: its header is the moment it was fetched. */
    @Test
    fun aForecastPastTheCacheTimeSaysItsTimeToo() {
        screen.preferences.saveCacheTtlMinutes(30)
        val time = timeAt(openWithOneOf(minutes = 45), "EEE, MMM d • HH:mm", Locale.US).uppercase(Locale.US)
        checkLine("Open", "$time • Local Time")
        screen.tap(CURRENT)
        checkLine("Closed", "$time • Local Time • -1.5°C • Mainly Clear")
    }

    /** A forecast of [minutes] ago without a temperature or without words, of now and of the day. The words are else those of the day: Overcast. */
    private fun openIncomplete(minutes: Long, hasTemperature: Boolean, hasWords: Boolean): String {
        val fetched = minutesAgo(minutes)
        var json = forecastJson(edmontonZone, fetched, -1.5)
        fun remove(ofNow: String, value: String, ofTheDays: String) {
            json = json.replace(""""$ofNow":$value,""", """"$ofNow":null,""")
                .replace(Regex(""""$ofTheDays":\[[^]]*]"""), """"$ofTheDays":[${List(8) { null }.joinToString(",")}]""")
        }
        if (!hasTemperature) remove("temperature_2m", "-1.5", "temperature_2m_max")
        if (!hasWords) remove("weather_code", "3", "weather_code")
        screen.preferences.storeForecastFile(edmonton, json, fetched.toEpochMilli())
        screen.open()
        if (minutes > 0) screen.awaitFailedLoad()
        assertEquals("Sanity", listOf(!hasTemperature, !hasWords), listOf(R.id.tvCurrentTemp, R.id.tvMainCondition).map { screen.text(it) == "——" })
        screen.tap(CURRENT)
        return "Forecast from " + timeAt(fetched, "EEE, MMM d • HH:mm", Locale.US)
    }

    @Test
    fun withoutTemperatureAndWordsItSaysDashesThatAreNotHeard() {
        openIncomplete(minutes = 0, hasTemperature = false, hasWords = false)
        assertEquals("——", screen.line(CURRENT))
        assertEquals("Current Weather, collapsed", screen.button(CURRENT).contentDescription)
    }

    @Test
    fun anOldForecastWithoutBothSaysWhenItIsFromAndDashes() {
        val from = openIncomplete(minutes = 180, hasTemperature = false, hasWords = false)
        checkLine("Old", "$from • ——", spoken = from.replace(" • ", ", "))
    }

    @Test
    fun whereOnlyOneIsMissingItSaysTheOther() {
        openIncomplete(minutes = 0, hasTemperature = false, hasWords = true)
        checkLine("Without a temperature", "Overcast")
        screen.close()
        openIncomplete(minutes = 0, hasTemperature = true, hasWords = false)
        checkLine("Without words", "-1.5°C")
        screen.close()
        val from = openIncomplete(minutes = 180, hasTemperature = true, hasWords = false)
        checkLine("Old, without words", "$from • -1.5°C")
    }

    @Test
    fun withoutAForecastItHasDashesAndIsAsHigh() {
        screen.open()
        val height = screen.row(CURRENT).height
        screen.selectTab(2)
        screen.awaitFailedLoad()
        for (isOpen in listOf(true, false)) {
            assertCurrent("Without a forecast", isOpen)
            assertEquals("——", screen.line(CURRENT))
            assertEquals("Current Weather, ${if (isOpen) "expanded" else "collapsed"}", screen.button(CURRENT).contentDescription)
            assertEquals(height, screen.row(CURRENT).height)
            screen.tap(CURRENT)
        }
    }

    @Test
    fun closedItIsKeptUpToDate() {
        screen.open()
        screen.tap(CURRENT)
        screen.selectTab(1)
        checkLine("Another place", "-7.5°C • Overcast")
        screen.tap(CURRENT)
        assertEquals("-7.5°C", screen.text(R.id.tvCurrentTemp))
        assertEquals("Overcast", screen.text(R.id.tvMainCondition))
        assertTrue(screen.line(CURRENT), screen.line(CURRENT).endsWith(" • Local Time"))
    }

    // The place on the screen

    private fun topOnScreen(): Int = Rect().also { assertTrue("Not on the screen", screen.row(CURRENT).getGlobalVisibleRect(it)) }.top

    /** Both states with the same finger; the page is long enough by the open hours. */
    @Test
    fun theRowStaysUnderTheFinger() {
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        scroll.scrollTo(0, 60)
        screen.idle()
        val finger = topOnScreen()
        repeat(4) {
            screen.tap(CURRENT)
            assertEquals("Tap ${it + 1}", finger, topOnScreen())
            assertEquals(60, scroll.scrollY)
        }
    }

    /** The last section cannot come to the top while the card is closed; when the card opens it could, and would take the page along. */
    @Test
    fun aSectionThatIsHeldAtTheTopLetsGo() {
        screen.open()
        screen.tap(CURRENT)
        screen.tap(InlineSubTab.SOLUNAR)
        idleMainLooperUntil { screen.rowsOf(R.id.rvSolunarDays).isNotEmpty() && screen.main.findViewById<View>(R.id.rvSolunarDays).height > 0 }
        scroll.requestLayout()
        screen.idle()
        val position = scroll.scrollY
        screen.tap(CURRENT)
        assertEquals("The page stays", position, scroll.scrollY)
        screen.main.weatherDisplayManager.showInCurrentUnits()
        screen.idle()
        assertEquals("And goes on staying", position, scroll.scrollY)
    }

    // The look of the other rows

    @Test
    fun theRowLooksAndIsReadLikeTheOthers() {
        screen.open()
        val (row, other) = screen.row(CURRENT) to screen.row(InlineSubTab.HOURLY)
        for (isOpen in listOf(true, false)) {
            assertEquals(other.height to other.width, row.height to row.width)
            assertEquals(other.left, row.left)
            val node = screen.button(CURRENT).createAccessibilityNodeInfo()
            assertEquals(Button::class.java.name, node.className)
            assertTrue(node.isHeading && node.isClickable && screen.button(CURRENT).isFocusable)
            for (mode in listOf(LocationPreferences.THEME_CREMA, LocationPreferences.THEME_JADE)) {
                screen.preferences.saveThemeMode(mode)
                screen.main.themeManager.applyTheme(mode)
                val palette = BoutiqueThemeEngine.getThemePalette(mode)
                val card = row as MaterialCardView
                assertEquals(if (isOpen) palette.surfaceCardSecondary else palette.surfaceCard, card.cardBackgroundColor.defaultColor)
                assertEquals(palette.textPrimary, row.findViewById<TextView>(R.id.tvSectionName).currentTextColor)
                assertEquals(palette.textSecondary, row.findViewById<TextView>(R.id.tvSectionFact).currentTextColor)
                assertEquals(palette.brandPrimary, row.findViewById<ImageView>(R.id.ivSectionIcon).imageTintList!!.defaultColor)
            }
            screen.tap(CURRENT)
        }
        val icon = shadowOf(row.findViewById<ImageView>(R.id.ivSectionIcon).drawable).createdFromResId
        assertEquals(R.drawable.ic_weather, icon)
        assertEquals("Current Weather", row.findViewById<TextView>(R.id.tvSectionName).text.toString())
        val list = screen.main.findViewById<ViewGroup>(R.id.layoutSections)
        assertEquals("Not one of those that can be moved", -1, list.indexOfChild(row))
    }

    private fun checkTextsAreWhole() {
        ShadowSettings.set24HourTimeFormat(false)
        openWithOneOf(minutes = 180)
        for (isOpen in listOf(true, false)) {
            for (id in listOf(R.id.tvSectionName, R.id.tvSectionFact)) {
                val text = screen.row(CURRENT).findViewById<TextView>(id)
                assertTrue("${text.text} is cut", text.layout.height <= text.height && text.layout.text.toString() == text.text.toString())
                assertTrue("${text.text}", (0 until text.layout.lineCount).all { text.layout.getEllipsisCount(it) == 0 })
            }
            screen.tap(CURRENT)
        }
    }

    @Test
    @Config(fontScale = 2f)
    fun itsTextsAreWholeWithTheLargestLetters() = checkTextsAreWhole()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun itsTextsAreWholeInFrenchWithTheLargestLetters() = checkTextsAreWhole()

    // What stands in the card

    @Test
    fun theCardAnswersATapAfterItWasClosed() {
        screen.open()
        screen.tap(CURRENT)
        screen.tap(CURRENT)
        screen.main.binding.layoutHeroSection.performClick()
        screen.idle()
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
    }

    /** The only buttons that stop the snow and the heat stand in the card. */
    @Test
    fun theSnowAndTheHeatEndWithTheCard() {
        screen.open()
        for ((card, stop) in listOf(R.id.cardLowTemp to R.id.btnDismissLowEffect, R.id.cardHighTemp to R.id.btnDismissHighEffect)) {
            repeat(5) { screen.main.findViewById<View>(card).performClick() }
            val button = screen.main.findViewById<View>(stop)
            assertEquals("Sanity", View.VISIBLE, button.visibility)
            screen.tap(CURRENT)
            assertEquals(View.GONE, button.visibility)
            screen.tap(CURRENT)
        }
    }
}
