// Tests the front page of the app: the clock of the place above the globe, always open, and first at every start.
package com.weatherapp.libre

import android.content.Intent
import android.view.View
import android.widget.TextView
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrontPageTest {

    private lateinit var screen: MainScreenHarness

    private val scroll get() = screen.main.binding.scrollMain

    @Before
    fun setUp() {
        ShadowSettings.set24HourTimeFormat(true)
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.phoneIn("America/Edmonton")
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT) // no section open at the start
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), -1.5)
        screen.preferences.storeForecast(sydney, sydneyZone, minutesAgo(0), 25.5)
    }

    @After
    fun tearDown() = screen.close()

    // The clock

    /** 2027-06-06 is a Sunday; 20:28 UTC is 14:28 in Edmonton and 6:28 of the Monday in Sydney. */
    private val sunday = Instant.parse("2027-06-06T20:28:40Z")

    private val clock get() = PlaceClock(screen.main, screen.main.binding)

    private fun shown(): List<String> = listOf(R.id.tvPlaceTime, R.id.tvPlaceDate, R.id.tvPlaceTimeOf)
        .map { screen.main.findViewById<TextView>(it) }.filter { it.visibility == View.VISIBLE }.map { it.text.toString() }

    private fun shownIn(language: String, place: LocationItem, zone: ZoneId): List<String> {
        val before = java.util.Locale.getDefault()
        try {
            Look(language, 1f).set()
            screen.open()
            clock.show(place.name, zone, sunday)
            return shown()
        } finally {
            // One that is left open is built again whenever a later test changes between day and night, and changes it back
            screen.controller.pause().stop().destroy()
            endOfLook(before)
        }
    }

    @Test
    fun itSaysTheTimeAndTheWholeDateAtThePlace() {
        screen.open()
        clock.show("Edmonton", edmontonZone, sunday)
        assertEquals(listOf("14:28", "Sunday, June 6"), shown())
        assertEquals("Current Weather, 14:28, Sunday, June 6", screen.main.binding.layoutPlaceClock.contentDescription)
        assertTrue("Found by headings", screen.main.binding.layoutPlaceClock.run { isAccessibilityHeading && isScreenReaderFocusable })
        ShadowSettings.set24HourTimeFormat(false)
        clock.show("Sydney", sydneyZone, sunday)
        assertEquals(listOf("6:28 AM", "Monday, June 7", "Local time in Sydney"), shown())
    }

    @Test
    fun theDateIsWrittenAsInTheLanguage() {
        assertEquals(listOf("14:28", "Dimanche 6 juin"), shownIn("fr", edmonton, edmontonZone))
        assertEquals(listOf("06:28", "Montag, 7. Juni", "Ortszeit in Sydney"), shownIn("de", sydney, sydneyZone))
        assertEquals(listOf("14:28", "Воскресенье, 6 июня"), shownIn("ru", edmonton, edmontonZone))
        screen.open()
    }

    /** What counts is the time that the two clocks show, not the name of the zone. */
    @Test
    fun whoseTimeItIsStandsThereOnlyWhenThePhoneShowsAnother() {
        screen.phoneIn("America/Denver") // not Edmonton: newer zone data have Alberta at UTC-6 all year
        screen.open()
        val boise = ZoneId.of("America/Boise") // another name, the same time
        clock.show("Boise", boise, sunday)
        assertEquals(2, shown().size)
        // Regina has no summer time: as Denver in summer, an hour ahead in winter
        val regina = ZoneId.of("America/Regina")
        clock.show("Regina", regina, sunday)
        assertEquals(2, shown().size)
        clock.show("Regina", regina, Instant.parse("2027-01-10T20:28:00Z"))
        assertEquals("Local time in Regina", shown().last())
    }

    /** The time that the phone shows would be a wrong one. */
    @Test
    fun withoutAZoneItHasDashes() {
        screen.open()
        screen.selectTab(1)
        screen.awaitFailedLoad()
        assertEquals(listOf("——", ""), shown())
        assertEquals("Current Weather", screen.main.binding.layoutPlaceClock.contentDescription)
    }

    @Test
    fun itGoesWithTheTabAndTheMinute() {
        screen.open()
        assertEquals(2, shown().size)
        screen.selectTab(2)
        assertEquals("Local time in Sydney", shown().last())
        screen.holdTheClock()
        val later = Instant.now().plusSeconds(120)
        screen.main.weatherDisplayManager.followTheClock(later)
        assertEquals(later.atZone(sydneyZone).format(timeFormatter(true)), shown().first())
    }

    /** The clock goes on with the present; the weather says that it is older. */
    @Test
    fun overAnOldForecastItIsNowAndTheWeatherSaysItsAge() {
        val fetched = minutesAgo(180)
        screen.preferences.storeForecast(edmonton, edmontonZone, fetched, 5.5)
        screen.open()
        screen.awaitFailedLoad()
        screen.holdTheClock()
        val now = Instant.now()
        screen.main.weatherDisplayManager.followTheClock(now)
        assertEquals(now.atZone(edmontonZone).format(timeFormatter(true)), shown().first())
        assertEquals("Forecast from " + fetched.atZone(edmontonZone).format(dateAndTimeFormatter(screen.main)), screen.age())
        screen.selectTab(2)
        assertEquals("Another place, with a fresh one", null, screen.age())
    }

    // Always open, and first

    private fun assertInFront(what: String) {
        assertEquals(what, View.VISIBLE, screen.page(InlineSubTab.CURRENT).visibility)
        assertEquals(what, 0, scroll.scrollY)
    }

    @Test
    fun aFreshStartIsAtTheTopAlsoWithASectionThatOpens() {
        for (section in InlineSubTab.entries) {
            screen.preferences.menu.saveDefaultLaunchSubTab(section)
            screen.open()
            repeat(5) {
                // what is worked out off the main thread makes the page longer
                Thread.sleep(40)
                screen.idle()
            }
            assertEquals(listOf(section).filter { it != InlineSubTab.CURRENT }, screen.openPages())
            assertInFront("Start with $section")
            screen.controller.pause().stop().destroy()
        }
        screen.open()
    }

    /** A version that had the row saved this when it was closed. */
    @Test
    fun aPageThatWasClosedInAnOlderVersionIsOpen() {
        screen.open()
        val state = android.os.Bundle()
        screen.controller.pause().stop().saveInstanceState(state).destroy()
        fun close(bundle: android.os.Bundle) {
            for (key in bundle.keySet().toList()) {
                @Suppress("DEPRECATION")
                val value = bundle.get(key)
                if (value is android.os.Bundle) close(value)
            }
            if (bundle.containsKey("is_at_top")) bundle.putBoolean("is_current_closed", true)
        }
        close(state)
        screen.open(state)
        assertInFront("After an update")
    }

    @Test
    fun aTapOnTheWidgetOrANotificationGoesToIt() {
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        scroll.scrollBy(0, 300)
        assertTrue(scroll.scrollY > 0)
        screen.main.handleWidgetIntent(
            Intent().putExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX, 2).putExtra(WeatherWidgetProvider.EXTRA_WIDGET_SUBTAB, "CURRENT")
        )
        screen.idle()
        assertInFront("The widget")
        assertEquals("25.5°C", screen.text(R.id.tvCurrentTemp))

        scroll.scrollBy(0, 300)
        screen.main.handleNotificationIntent(Intent().putExtra("EXTRA_LOCATION_KEY", GlobalAlertCache.cacheKey(edmonton)))
        screen.idle()
        assertInFront("The notification")
        assertEquals("-1.5°C", screen.text(R.id.tvCurrentTemp))
    }

    @Test
    fun nothingClosesItAnyMore() {
        screen.open()
        for (view in listOf(R.id.layoutPlaceClock, R.id.globe)) assertFalse(screen.main.findViewById<View>(view).hasOnClickListeners())
        screen.main.onBackPressedDispatcher.onBackPressed()
        assertEquals(View.VISIBLE, screen.page(InlineSubTab.CURRENT).visibility)
    }
}
