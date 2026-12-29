// Draws the charts screen while it loads, to look at. Runs only where ChartsPictures has its folder.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.NEVER
import com.weatherapp.libre.charts.regina
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LoadingPictureTest {

    private lateinit var pictures: ChartsPictures
    private val screen get() = pictures.screen!!

    @Before
    fun setUp() {
        pictures = ChartsPictures()
    }

    @After
    fun tearDown() {
        if (::pictures.isInitialized) pictures.close()
    }

    private fun drawnAfter(millis: Long) {
        screen.settle()
        screen.pass(millis)
        screen.settle()
        screen.pass(300)
        screen.settle()
    }

    @Test
    fun hoursAtTheStart() {
        pictures.services.takes = { 5000 }
        pictures.open(regina, "Regina")
        drawnAfter(100)
        pictures.save("hours-start-dark")
    }

    /** Yesterday has come from the climate station; the readings of today do not come in time. */
    @Test
    fun hoursHalfWay() {
        pictures.services.takes = { url -> if ("swob" in url || "aviationweather" in url) 9000 else if ("previous" in url) 5000 else 500 }
        pictures.open(regina, "Regina", LocationPreferences.THEME_LIGHT)
        drawnAfter(3400)
        pictures.save("hours-half-way-light")
    }

    private fun daysWithCountdown(name: String, theme: Int) {
        pictures.services.jumpsOverPauses = false
        pictures.services.takes = { 1000 }
        pictures.open(regina, "Regina", theme)
        drawnAfter(100)
        screen.tap(R.id.btnViewDays)
        drawnAfter(40_000)
        pictures.save(name)
    }

    @Test
    fun daysWithTheCountdown() = daysWithCountdown("days-countdown-dark", LocationPreferences.THEME_DARK)

    @Test
    @Config(qualifiers = "ru-w891dp-h411dp-land-xhdpi", fontScale = 2f)
    fun daysInRussianWithLargeLetters() = daysWithCountdown("days-countdown-ru-x2", LocationPreferences.THEME_LIGHT)

    /** The 30 days of the climate station do not come in time; the airport service has two weeks. */
    @Test
    fun forecastsOfAWeekAlone() {
        pictures.services.takes = { url -> if ("climate-hourly" in url) 12_000 else 300 }
        pictures.open(regina, "Regina", LocationPreferences.THEME_LIGHT)
        screen.tap(R.id.btnViewForecasts)
        drawnAfter(5000)
        pictures.save("forecasts-week-light")
    }

    @Test
    fun failedInTheEnd() {
        pictures.services.takes = { NEVER }
        pictures.open(regina, "Regina")
        drawnAfter(100)
        drawnAfter(140_000)
        pictures.save("hours-failed-dark")
    }
}
