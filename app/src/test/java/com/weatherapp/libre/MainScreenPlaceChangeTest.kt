// Tests that after a change of place nothing of the old place stays on the main screen, whatever the forecast does (audit H1).
package com.weatherapp.libre

import android.content.Intent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class MainScreenPlaceChangeTest {

    private lateinit var screen: MainScreenHarness

    private val valueViews = listOf(
        R.id.tvCurrentTemp, R.id.tvMainCondition, R.id.tvDailyHigh, R.id.tvDailyLow, R.id.tvWindSpeed, R.id.tvAqi,
        R.id.tvHumidity, R.id.tvUvIndex, R.id.tvVisibility, R.id.tvSunrise, R.id.tvSunset, R.id.tvTotalDaylight
    )

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        screen.phoneIn("America/Regina")
        ShadowSettings.set24HourTimeFormat(true)
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.SEVEN_DAY) // a closed page has no list that could keep the old place
    }

    @After
    fun tearDown() = screen.close()

    private fun storeAlert(place: LocationItem, event: String) {
        screen.preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        GlobalAlertCache.writeAlertsForLocation(
            screen.app, place,
            listOf(
                UnifiedAlert(
                    id = "id-$event", source = AlertSource.ECCC, locationLat = place.latitude, locationLon = place.longitude,
                    severity = AlertSeverity.RED, eventNative = event, headline = event, description = null, instruction = null,
                    onset = null, expires = Instant.now().plus(5, ChronoUnit.HOURS).toString(), areaDesc = null, sent = Instant.now().toString()
                )
            )
        )
    }

    private fun assertNothingButDashes() {
        assertEquals(null, screen.age())
        assertEquals("The zone is not known", "——", screen.text(R.id.tvPlaceTime))
        for (id in valueViews) assertEquals(screen.main.resources.getResourceEntryName(id), "——", screen.text(id))
        assertEquals(View.GONE, screen.main.binding.tvFeelsLike.visibility)
        for (list in listOf(R.id.rvForecast, R.id.rvInlineHourly)) assertEquals(0, screen.rowsOf(list).size)
    }

    @Test
    fun theBannerIsTheNewPlacesWithoutANetwork() {
        storeAlert(edmonton, "Frost warning")
        storeAlert(montreal, "Tornado warning")
        screen.open()
        assertEquals("Frost warning", screen.text(R.id.tvAlertHeadline))

        screen.selectTab(1)
        screen.awaitFailedLoad()

        assertEquals("Tornado warning", screen.text(R.id.tvAlertHeadline))
        assertEquals("Montreal, Quebec", screen.text(R.id.tvLocationName))
    }

    @Test
    fun theBannerOfAPlaceWithoutWarningsIsGoneDuringASlowLoad() {
        storeAlert(edmonton, "Frost warning")
        screen.open()
        assertEquals(View.VISIBLE, screen.main.binding.layoutAlertBanner.root.visibility)

        screen.network.gate = CountDownLatch(1)
        screen.selectTab(1)

        assertEquals(View.GONE, screen.main.binding.layoutAlertBanner.root.visibility)
    }

    @Test
    fun withoutAStoredForecastEveryValueIsADash() {
        screen.open()
        assertEquals("5.5°C", screen.text(R.id.tvCurrentTemp))
        assertEquals(8, screen.rowsOf(R.id.rvForecast).size)
        assertTrue(screen.rowsOf(R.id.rvInlineHourly).isNotEmpty())

        screen.network.gate = CountDownLatch(1)
        screen.selectTab(1)
        assertNothingButDashes()

        screen.network.gate!!.countDown()
        screen.awaitFailedLoad()
        assertNothingButDashes()
    }

    @Test
    fun anOldStoredForecastOfTheNewPlaceIsShownWithItsTime() {
        ShadowSettings.set24HourTimeFormat(false)
        val fetched = minutesAgo(5 * 60)
        screen.preferences.storeForecast(montreal, montrealZone, fetched, -7.5)
        screen.open()

        screen.selectTab(1)
        screen.awaitFailedLoad()

        assertEquals("-7.5°C", screen.text(R.id.tvCurrentTemp))
        val time = fetched.atZone(montrealZone).format(DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a", Locale.US))
        assertEquals("Forecast from $time", screen.age())
    }

    @Test
    fun aSlowAnswerForThePlaceLeftIsNotWritten() {
        screen.preferences.storeForecast(sydney, sydneyZone, minutesAgo(0), 25.5)
        screen.open()
        screen.network.gate = CountDownLatch(1)
        screen.selectTab(1)
        screen.selectTab(2)
        screen.network.gate!!.countDown()
        repeat(40) {
            screen.idle()
            Thread.sleep(5)
        }

        assertEquals("25.5°C", screen.text(R.id.tvCurrentTemp))
        assertEquals("The failed load of the place left shows no error", View.GONE, screen.main.binding.layoutError.visibility)
        assertEquals(View.GONE, screen.main.binding.pbLoading.visibility)
    }

    @Test
    fun aWidgetTapShowsThePlaceOfTheWidget() {
        screen.preferences.storeForecast(montreal, montrealZone, minutesAgo(0), -7.5)
        screen.open()

        screen.main.handleWidgetIntent(Intent().putExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX, 1))
        screen.idle()
        assertEquals("-7.5°C", screen.text(R.id.tvCurrentTemp))

        screen.main.handleWidgetIntent(Intent().putExtra(WeatherWidgetProvider.EXTRA_WIDGET_TAB_INDEX, 2))
        screen.awaitFailedLoad()
        assertNothingButDashes()
    }

    // The zone of the astronomy pages. The phone is in Regina, 16 or 17 hours behind Sydney.

    private fun openPage(page: InlineSubTab) {
        val weather = screen.main.weatherDisplayManager
        screen.main.astronomyManager.switchInlineSubTab(page, weather.currentLocation, weather.locationTimezone)
        screen.idle()
    }

    /** Sydney's sun rises between 05:37 and 07:01 local time all year (Geoscience Australia); on Regina's clock that is at midday. */
    private fun assertSydneysSunrise() {
        val row = screen.rowsOf(R.id.rvInlineSolarPhases).single { "Sunrise" in it }
        val time = LocalTime.parse(row.first { Regex("""\d\d:\d\d""").matches(it) })
        assertTrue("Sunrise at $time", time.isAfter(LocalTime.of(5, 30)) && time.isBefore(LocalTime.of(7, 10)))
    }

    @Test
    fun naturalLightUsesTheZoneOfTheStoredForecast() {
        screen.preferences.storeForecast(sydney, sydneyZone, minutesAgo(300), 25.5)
        screen.open()
        screen.selectTab(2)
        screen.awaitFailedLoad()

        openPage(InlineSubTab.NATURAL_LIGHT)

        assertSydneysSunrise()
    }

    @Test
    fun naturalLightKnowsTheZoneAlsoFromAnotherModelsForecast() {
        screen.preferences.storeForecast(sydney, sydneyZone, minutesAgo(300), 25.5, model = ForecastModel.ECMWF)
        screen.open()
        openPage(InlineSubTab.NATURAL_LIGHT)

        screen.selectTab(2)
        screen.awaitFailedLoad()

        assertSydneysSunrise()
    }

    @Test
    fun withoutAKnownZoneTheOpenPageWaits() {
        screen.open()
        for ((page, list) in listOf(
            InlineSubTab.NATURAL_LIGHT to R.id.rvInlineSolarPhases, InlineSubTab.LUNAR_CALENDAR to R.id.rvInlineLunarWeek,
            InlineSubTab.DARK_SKY to R.id.rvDarkSkyWindows, InlineSubTab.NIGHT_VISIBILITY to R.id.rvNightVisPeriods,
            InlineSubTab.SOLUNAR to R.id.rvSolunarDays
        )) {
            screen.selectTab(0)
            openPage(page)
            awaitRows(list)
            screen.selectTab(2)
            // Longer than the pause of the lunar calendar before it draws.
            org.robolectric.Shadows.shadowOf(screen.app.mainLooper).idleFor(java.time.Duration.ofSeconds(1))
            assertFalse("$page shows times of the wrong zone", shows(list))
            // Chosen again from the menu, as in the audit.
            openPage(page)
            org.robolectric.Shadows.shadowOf(screen.app.mainLooper).idleFor(java.time.Duration.ofSeconds(1))
            assertFalse("$page shows times of the wrong zone after it is chosen again", shows(list))
        }
    }

    private fun checkWaitingNote(expected: String) {
        screen.open()
        screen.selectTab(2)
        for (id in listOf(R.id.tvInlineSelectedDate, R.id.tvInlineLunarWeekTitle, R.id.tvDarkSkyEmptyState, R.id.tvNightVisEmptyState, R.id.tvSolunarEmptyState)) {
            assertEquals(expected, screen.text(id))
        }
    }

    @Test
    fun aWaitingPageSaysSo() = checkWaitingNote("These times appear when the forecast has loaded.")

    @Test
    @Config(qualifiers = "fr")
    fun aWaitingPageSaysSoInFrench() = checkWaitingNote("Ces heures s'affichent dès que les prévisions sont chargées.")

    private fun shows(list: Int): Boolean =
        screen.main.findViewById<RecyclerView>(list).visibility == View.VISIBLE && screen.rowsOf(list).isNotEmpty()

    private fun awaitRows(list: Int) {
        org.robolectric.Shadows.shadowOf(screen.app.mainLooper).idleFor(java.time.Duration.ofSeconds(1))
        // Some dates have no dark sky at all: then the page says so.
        screen.await("the page") { shows(list) || list == R.id.rvDarkSkyWindows || list == R.id.rvNightVisPeriods }
    }

    @Test
    fun theErrorOfThePlaceLeftIsGone() {
        screen.preferences.storeForecast(sydney, sydneyZone, minutesAgo(0), 25.5)
        screen.open()
        screen.selectTab(1)
        screen.awaitFailedLoad()

        screen.selectTab(2)

        assertEquals("25.5°C", screen.text(R.id.tvCurrentTemp))
        assertEquals(View.GONE, screen.main.binding.layoutError.visibility)
    }

    /** They draw the calendar for the place that they were set up for. */
    @Test
    fun theLunarButtonsDoNothingWhileThePageWaits() {
        val buttons = listOf(
            R.id.tvInlineLunarWeekTitle, R.id.btnInlineLunarPrevWeek, R.id.btnInlineLunarNextWeek, R.id.btnInlineLunarJumpToToday,
            R.id.btnInlineLunarCache, R.id.btnInlineLunarFilter
        )
        fun listening() = buttons.map { screen.main.findViewById<View>(it).hasOnClickListeners() }
        screen.open()
        openPage(InlineSubTab.LUNAR_CALENDAR)
        assertEquals(buttons.map { true }, listening())

        screen.selectTab(2)

        assertEquals(buttons.map { false }, listening())
    }

    @Test
    fun theCloudsOfThePlaceLeftAreForgotten() {
        screen.open()
        assertTrue(screen.main.astronomyManager.currentHourlyCloudCoverMap!!.isNotEmpty())

        screen.selectTab(1)

        assertEquals(null, screen.main.astronomyManager.currentHourlyCloudCoverMap)
    }
}
