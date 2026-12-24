// Tests that a widget never shows values measured over an hour ago as the present weather when the forecast says something about this hour.
package com.weatherapp.libre

import android.content.Context
import android.view.View
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetOldForecastTest {

    private lateinit var context: Context
    private lateinit var preferences: LocationPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        initializeWorkManagerWithoutWidgetSync(context)
        preferences = LocationPreferences(context)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, edmonton)
    }

    /**
     * Measured: 5°C and overcast. Every hour: slight rain, and the hour of the day as the temperature, for the first
     * [hoursWithValues] hours of the eight days. Day n has a maximum of 20 + n and a minimum of n.
     */
    private fun widgetWithForecastOf(age: Duration, hoursWithValues: Int = HOURS): View {
        val fetched = NOW.minus(age)
        val codes = (0 until HOURS).joinToString(",") { if (it < hoursWithValues) "61" else "null" }
        val temperatures = (0 until HOURS).joinToString(",") { if (it < hoursWithValues) "${it % 24}.0" else "null" }
        val json = forecastJson(edmontonZone, fetched, 5.0)
            .replace(""""hourly":{""", """"hourly":{"weather_code":[$codes],""")
            .replace(Regex(""""temperature_2m":\[[^]]*]"""), """"temperature_2m":[$temperatures]""")
        preferences.storeForecastFile(edmonton, json, fetched.toEpochMilli())
        return drawWidgetAt(context, NOW)
    }

    private fun assertShows(widget: View, temperature: String, condition: String, highLow: String) {
        fun textOf(id: Int) = widget.findViewById<TextView>(id).text.toString()
        assertEquals(
            listOf(temperature, condition, highLow),
            listOf(textOf(R.id.tv_widget_temp), textOf(R.id.tv_widget_condition), textOf(R.id.tv_widget_high_low))
        )
    }

    @Test
    fun aForecastOfThisMorningShowsItsRowOfThisHour() =
        assertShows(widgetWithForecastOf(Duration.ofHours(6)), "12°C", "Slight Rain", "H: 20°C / L: 0°C")

    @Test
    fun aForecastOfYesterdayShowsItsRowOfThisHour() =
        assertShows(widgetWithForecastOf(Duration.ofDays(1)), "12°C", "Slight Rain", "H: 21°C / L: 1°C")

    /** Thirteen hours old, less than a day, but from before midnight there. */
    @Test
    fun aForecastOfLastNightShowsItsRowOfThisHour() =
        assertShows(widgetWithForecastOf(Duration.ofHours(13)), "12°C", "Slight Rain", "H: 21°C / L: 1°C")

    @Test
    fun aForecastOfFiveDaysAgoShowsItsRowOfThisHour() =
        assertShows(widgetWithForecastOf(Duration.ofDays(5)), "12°C", "Slight Rain", "H: 25°C / L: 5°C")

    @Test
    fun aForecastOfThreeWeeksAgoCountsAsNone() {
        val widget = widgetWithForecastOf(Duration.ofDays(21))
        assertShows(widget, "--", "No cached weather data", "--")
        assertEquals(View.GONE, widget.findViewById<View>(R.id.tv_widget_sunrise).visibility)
    }

    /** The service lists all the hours that were asked for, with null where the model has ended. */
    @Test
    fun hoursWithoutValuesDoNotReachThisHour() =
        assertShows(widgetWithForecastOf(Duration.ofDays(5), hoursWithValues = 72), "--", "No cached weather data", "--")

    private companion object {
        const val HOURS = 8 * 24

        /**
         * 12:30 of 2026-01-14 in Edmonton. In the past on purpose: every version of the time zone data has UTC-7 on that date,
         * but from 2026c on Alberta stays at UTC-6 in the winters after it, older versions go back to UTC-7.
         */
        val NOW: Instant = Instant.parse("2026-01-14T19:30:00Z")
    }
}
