// Tests that the icon and the words of the main card belong to the temperature beside them: those of now, or those of the day (N-62).
package com.weatherapp.libre

import android.view.View
import android.widget.ImageView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class TodayCardConditionTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        screen = MainScreenHarness()
    }

    @After
    fun tearDown() = screen.close()

    /**
     * Measured: -13.8°C and [currentCode]. The first day has slight snow (71) as its worst weather, the seven after it
     * slight rain (61); the maximum of day n is 20 + n.
     */
    private fun openWithForecastOf(fetched: Instant, currentCode: Int? = MAINLY_CLEAR, temperature: String = "-13.8") {
        val json = forecastJson(edmontonZone, fetched, -13.8)
            .replace(""""weather_code":3,""", """"weather_code":$currentCode,""")
            .replace(""""current":{"temperature_2m":-13.8,""", """"current":{"temperature_2m":$temperature,""")
            .replace(Regex(""""weather_code":\[[^]]*]"""), """"weather_code":[71,61,61,61,61,61,61,61]""")
        screen.preferences.storeForecastFile(edmonton, json, fetched.toEpochMilli())
        screen.open()

        val stored = screen.main.weatherDisplayManager.currentResponse!!
        assertEquals("Sanity", currentCode, stored.current!!.weatherCode)
        assertEquals("Sanity", listOf(71, 61), stored.daily!!.weatherCode!!.take(2))
    }

    private fun assertCardShows(temperature: String, words: String, icon: Int) {
        val drawable = screen.main.findViewById<ImageView>(R.id.ivMainConditionIcon).drawable
        val shownIcon = screen.app.resources.getResourceEntryName(shadowOf(drawable).createdFromResId)
        assertEquals(
            listOf(temperature, words, screen.app.resources.getResourceEntryName(icon)),
            listOf(screen.text(R.id.tvCurrentTemp), screen.text(R.id.tvMainCondition), shownIcon)
        )
    }

    /** The screen goes by the real hour: a moon once the Sun is down in Edmonton (`NightAtPlaceTest` holds that rule). */
    private fun mainlyClearNow(): Int =
        if (isNightAt(edmonton, Instant.now())) R.drawable.ic_condition_mainly_clear_night else R.drawable.ic_condition_mainly_clear

    @Test
    fun besideTheTemperatureOfNowIsTheWeatherOfNow() {
        openWithForecastOf(minutesAgo(0))
        assertCardShows("-13.8°C", "Mainly Clear", mainlyClearNow())
    }

    @Test
    fun withoutACodeOfNowItIsTheOneOfTheDay() {
        openWithForecastOf(minutesAgo(0), currentCode = null)
        assertCardShows("-13.8°C", "Slight Snow", R.drawable.ic_condition_snow_slight)
    }

    /** The card then shows the maximum of the day, and the weather of the day belongs to that. */
    @Test
    fun withoutATemperatureOfNowTheWeatherIsTheOneOfTheDay() {
        openWithForecastOf(minutesAgo(0), temperature = "null")
        assertCardShows("20°C", "Slight Snow", R.drawable.ic_condition_snow_slight)
    }

    @Test
    fun anotherDayKeepsTheWeatherOfThatDay() {
        openWithForecastOf(minutesAgo(0))
        val manager = screen.main.weatherDisplayManager
        val days = screen.main.repository.processDailyForecast(manager.currentResponse!!, edmonton.latitude, edmonton.longitude, "EEE, MMM d")

        manager.updateDetailCard(days.first { it.dayOffset == 2 })

        assertCardShows("22°C", "Slight Rain", R.drawable.ic_condition_rain_slight)
    }

    /** Yesterday's forecast without a network: temperature, words and icon are all of the moment that the header names. */
    @Test
    fun anOldForecastShowsTheWeatherOfWhenItWasFetched() {
        openWithForecastOf(minutesAgo(24 * 60))
        screen.awaitFailedLoad()
        assertTrue(screen.line(InlineSubTab.CURRENT), screen.line(InlineSubTab.CURRENT).startsWith("Forecast from "))
        assertEquals(View.VISIBLE, screen.main.binding.layoutError.visibility)
        assertCardShows("-13.8°C", "Mainly Clear", mainlyClearNow())
    }

    private companion object {
        const val MAINLY_CLEAR = 1
    }
}
