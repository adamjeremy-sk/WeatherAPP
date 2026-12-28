// Tests the way from the main page into the charts: the small chart above the hourly list, its button, and that it asks no service.
package com.weatherapp.libre

import android.view.View
import com.weatherapp.libre.charts.screen.ChartsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
class HourlyChartsEntryTest {

    private val screen = MainScreenHarness()

    @After
    fun tearDown() = screen.close()

    private fun card(): View = screen.main.findViewById(R.id.cardHourlyChart)

    @Test
    fun theSmallChartAndTheButtonOpenTheCharts() {
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.0)
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        assertEquals(View.VISIBLE, card().visibility)
        // The hours of the made-up forecast have 0 to 23 degrees
        assertEquals("Chart of the next 48 hours, from 0°C to 23°C", screen.main.findViewById<View>(R.id.chartHourlySmall).contentDescription)
        val asked = screen.network.hosts.size
        for (id in listOf(R.id.chartHourlySmall, R.id.btnHourlyCharts)) {
            screen.main.findViewById<View>(id).performClick()
            assertEquals(ChartsActivity::class.java.name, shadowOf(screen.main).nextStartedActivity.component!!.className)
        }
        assertEquals("No request for the small chart", asked, screen.network.hosts.size)
    }

    @Test
    fun theSevenDaysHaveTheirOwnSmallChart() {
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.0)
        // This section is open when the app starts
        screen.open()
        val days = screen.main.findViewById<View>(R.id.cardDaysChart)
        assertEquals(View.VISIBLE, days.visibility)
        assertTrue("${days.height}", days.height > 0 && days.isShown)
        // Seven days of the made-up forecast: highs of 20 to 26 degrees, lows of 0 to 6
        assertEquals("Chart of the coming days, from 0°C to 26°C", screen.main.findViewById<View>(R.id.chartDaysSmall).contentDescription)
        val asked = screen.network.hosts.size
        for (id in listOf(R.id.chartDaysSmall, R.id.btnDaysCharts)) {
            screen.main.findViewById<View>(id).performClick()
            val started = shadowOf(screen.main).nextStartedActivity
            assertEquals(ChartsActivity::class.java.name, started.component!!.className)
            assertTrue("It opens the days", started.extras!!.getBoolean("shows_days"))
        }
        assertEquals("No request for the small chart", asked, screen.network.hosts.size)
    }

    @Test
    fun withoutAForecastThereIsNoWayIn() {
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        assertEquals(View.GONE, card().visibility)
        assertTrue(shadowOf(screen.main).nextStartedActivity == null)
    }
}
