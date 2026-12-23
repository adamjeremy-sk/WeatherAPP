// Tests that a forecast whose zone name the phone does not know is shown by its offset everywhere: as with the known name of that zone.
package com.weatherapp.libre

import android.content.Context
import android.view.View
import android.widget.TextView
import com.google.gson.Gson
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class UnknownZoneNameTest {

    private lateinit var context: Context
    private lateinit var preferences: LocationPreferences
    private val zoneBefore: TimeZone = TimeZone.getDefault()

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        initializeWorkManagerWithoutWidgetSync(context)
        preferences = LocationPreferences(context)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, montreal)
        // Fourteen hours ahead of UTC: neither the phone's zone nor UTC can stand in for the place's.
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
    }

    @After
    fun tearDown() = TimeZone.setDefault(zoneBefore)

    private val named = forecastJson(montrealZone, FETCHED, 5.0)
    private val unknown = named.replace("America/Toronto", "America/Nowhere")

    private fun widget(json: String): View {
        preferences.storeForecastFile(montreal, json, FETCHED.toEpochMilli())
        return drawWidgetAt(context, NOW)
    }

    private fun days(json: String): List<DayForecast> = WeatherRepository().processDailyForecast(
        Gson().fromJson(json, WeatherResponse::class.java), montreal.latitude, montreal.longitude, "EEE, MMM d", Clock.fixed(NOW, ZoneOffset.UTC)
    )

    private fun today(json: String): DayForecast? = WeatherRepository().processTodayForecast(
        Gson().fromJson(json, WeatherResponse::class.java), montreal.latitude, montreal.longitude, "EEE, MMM d", Clock.fixed(NOW, ZoneOffset.UTC)
    )

    @Test
    fun theWidgetShowsTheHighAndLowOfTheDateThere() =
        assertEquals("H: 20°C / L: 0°C", widget(unknown).findViewById<TextView>(R.id.tv_widget_high_low).text.toString())

    @Test
    fun theWidgetShowsTheTimesThere() {
        val times = listOf(
            R.id.tv_widget_sunrise, R.id.tv_widget_sunset, R.id.tv_widget_moonrise, R.id.tv_widget_moonset, R.id.tv_widget_lunar_timings
        )
        fun View.shown() = times.map { findViewById<TextView>(it).text.toString() }
        assertEquals(widget(named).shown(), widget(unknown).shown())
    }

    @Test
    fun theListAndTheCardBeginWithTheDateThere() {
        assertEquals("2026-12-23", days(unknown).first().dateString)
        assertEquals(0, days(unknown).first().dayOffset)
        assertEquals("2026-12-23", today(unknown)?.dateString)
    }

    @Test
    fun everyDayHasTheSunOfItsDateThere() {
        fun List<DayForecast>.sun() = associate { it.dateString to it.solarSummary }
        assertEquals(days(named).sun()["2026-12-25"], days(unknown).sun()["2026-12-25"])
        assertEquals(today(named)?.solarSummary, today(unknown)?.solarSummary)
    }

    private companion object {
        /** 20:30 of 2026-12-23 at -05:00, the offset of Montreal in winter; in UTC it is the 24th. */
        val NOW: Instant = Instant.parse("2026-12-24T01:30:00Z")
        val FETCHED: Instant = NOW.minus(Duration.ofHours(3))
    }
}
