// Tests what the charts screen says when one of several services does not answer: in each view only of what it misses.
package com.weatherapp.libre.charts.screen

import android.view.View
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.MainThreadTime
import com.weatherapp.libre.charts.bismarck
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.initializeWorkManagerWithoutWidgetSync
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IncompleteTest {

    private val services = FakeServices(MainThreadTime())
    private lateinit var screen: ChartsScreen

    @Before
    fun setUp() {
        initializeWorkManagerWithoutWidgetSync(RuntimeEnvironment.getApplication())
        ShadowSettings.set24HourTimeFormat(false)
    }

    @After
    fun tearDown() = screen.close()

    private fun open(place: ChartPlace) {
        screen = ChartsScreen(services).open(place, "Here").awaitAll()
    }

    private fun trouble() = screen.activity.findViewById<View>(R.id.tvChartTroubles).let { if (it.visibility == View.VISIBLE) screen.text(R.id.tvChartTroubles) else "" }
    private fun canTryAgain() = screen.activity.findViewById<View>(R.id.btnChartTryAgain).visibility == View.VISIBLE

    private fun day(date: String): List<String> {
        screen.activity.findViewById<DaysChartView>(R.id.chartDays).pick(LocalDate.parse(date))
        return screen.words().map { it.replace('\u00A0', ' ') }
    }

    /** The real-time readings and the airport service have all the hours; the days are made of them, and the book of the station is missing. */
    @Test
    fun withoutTheClimateServiceTheDaysAreMadeOfTheHours() {
        services.broken["climate-"] = 503
        open(regina)
        assertEquals("", trouble())
        assertTrue("${screen.words()}", "Actual" in screen.words())
        screen.show(R.id.btnViewDays)
        assertTrue(trouble(), trouble().startsWith("Incomplete: Past days") && canTryAgain())
        assertEquals(listOf("Actual: high -7.4°C, low -16.3°C", "from hourly readings"), day("2026-12-26").subList(1, 3))
        // Of the month the seven days of the hourly readings
        screen.show(R.id.btnViewMonth)
        assertTrue(trouble(), "Incomplete: Past days" in trouble())
        assertEquals("From 7 of 26 days.", screen.text(R.id.tvMonthDays))
        assertTrue(screen.about(), "Measured at Regina International Airport" in screen.about())

        services.broken.clear()
        screen.tap(R.id.btnChartTryAgain)
        screen.awaitAll()
        assertEquals("", trouble())
        assertTrue(screen.text(R.id.tvMonthDays), screen.text(R.id.tvMonthDays).startsWith("On average: high"))
        screen.show(R.id.btnViewDays)
        assertEquals("", trouble())
        assertEquals("Actual: high -6.7°C, low -16.8°C", day("2026-12-26")[1])
    }

    /** The climate station has the days before today: today's hours are missing. Its book of days is whole. */
    @Test
    fun withoutTheReadingsOfTodayTheHoursAreIncomplete() {
        services.broken["swob-realtime"] = 503
        services.broken["aviationweather"] = 503
        open(regina)
        assertEquals("Incomplete: Actual", trouble())
        assertTrue(canTryAgain())
        screen.show(R.id.btnViewDays)
        assertEquals("", trouble())
    }

    /** Bismarck's climate centers have days and no hours. */
    @Test
    fun withoutAnyHourThePastHoursHaveFailed() {
        services.broken["aviationweather"] = 503
        open(bismarck)
        assertEquals("Could not be loaded: Past hours", trouble())
        assertTrue("${screen.words()}", "Actual" !in screen.words())
        screen.show(R.id.btnViewDays)
        assertEquals("", trouble())
        assertEquals("Actual: high 6.1°C, low -10.6°C", day("2026-12-26")[1])
    }

    @Test
    fun aScoreWithoutItsMonthIsIncomplete() {
        services.broken["climate-"] = 503
        open(regina)
        screen.show(R.id.btnViewForecasts)
        assertEquals("Incomplete: How far off the forecasts were", trouble())
        assertEquals(View.VISIBLE, screen.activity.findViewById<View>(R.id.chartScores).visibility)
    }
}
