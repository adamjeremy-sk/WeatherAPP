// Tests that the 4x2 widget names of Night Visibility the category that the key fact of the main page names at the same moment.
package com.weatherapp.libre

import android.content.Context
import android.widget.TextView
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetNightVisibilityTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val preferences by lazy { LocationPreferences(context) }

    @Before
    fun setUp() {
        ShadowSettings.set24HourTimeFormat(true)
        initializeWorkManagerWithoutWidgetSync(context)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, edmonton)
    }

    /** The page shows the hours and the category; the widget has room for the category alone. */
    private fun categoryOf(fact: String?): String = fact!!.substringAfterLast("• ")

    private fun at(time: String, zone: ZoneId = edmontonZone): Instant = LocalDateTime.parse(time).atZone(zone).toInstant()

    /** The widget's line and the key fact of the main page, both at [now] from the same stored forecast with these clouds. */
    private fun lineAndFact(now: Instant, clouds: Int, place: LocationItem = edmonton, zone: ZoneId = edmontonZone): Pair<String?, String?> {
        preferences.saveTabLocation(0, place)
        val json = forecastJson(zone, now, 5.0)
            .replace("\"temperature_2m\":[", "\"cloud_cover\":[${List(192) { clouds }.joinToString(",")}],\"temperature_2m\":[")
            .replace("\"cloud_cover\":[${List(192) { 50 }.joinToString(",")}],", "")
        preferences.storeForecastFile(place, json, now.toEpochMilli())
        val forecast = WeatherRepository().getCachedForecast(place.latitude, place.longitude, ForecastModel.GEM, preferences)!!
        val source = SectionFactSource(context, WeatherRepository(), DarkSkyManager(), NightVisibilityManager(), SolunarManager())
        val inputs = FactInputs(place, zone, forecast, preferences.getUnitSystem(), true, now)
        val fact = runBlocking { source.factOf(InlineSubTab.NIGHT_VISIBILITY, inputs) }?.text
        val line = drawWidgetAt(context, now).findViewById<TextView>(R.id.tv_widget_night_vis)
        return line.takeIf { it.visibility == android.view.View.VISIBLE }?.text?.toString() to fact
    }

    @Test
    fun atNoonTheDarkestHoursOfTheComingNightAreNamed() {
        val (line, fact) = lineAndFact(at("2026-01-15T12:00"), clouds = 0)

        assertEquals("Night Visibility: ${categoryOf(fact)}", line)
        assertEquals("Not the bright dusk that the night begins with", "Night Visibility: No Natural Light", line)
    }

    @Test
    fun theCloudsOfTheForecastCount() {
        val (line, fact) = lineAndFact(at("2026-01-15T12:00"), clouds = 100)

        assertEquals("Night Visibility: ${categoryOf(fact)}", line)
    }

    @Test
    fun afterMidnightTheRunningNightIsMeant() {
        val (line, fact) = lineAndFact(at("2026-01-15T02:00"), clouds = 0)

        assertEquals("Night Visibility: ${categoryOf(fact)}", line)
    }

    @Test
    fun underTheMidnightSunItSaysSo() {
        val svalbard = LocationItem(id = 3L, name = "Longyearbyen", latitude = 78.22, longitude = 15.65)
        val oslo = ZoneId.of("Europe/Oslo")

        val (line, fact) = lineAndFact(at("2026-06-21T12:00", oslo), clouds = 0, place = svalbard, zone = oslo)

        assertEquals("Midnight Sun", fact)
        assertEquals("Night Visibility: Midnight Sun", line)
    }
}
