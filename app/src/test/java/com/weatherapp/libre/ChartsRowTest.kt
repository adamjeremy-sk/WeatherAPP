// Tests the row of the main page that opens the charts: its place among the sections, its fact, and that it asks no service for it.
package com.weatherapp.libre

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.weatherapp.libre.charts.ChartStore
import com.weatherapp.libre.charts.screen.ChartsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
class ChartsRowTest {

    private val screen = MainScreenHarness()

    @After
    fun tearDown() = screen.close()

    private fun names(): List<String> = screen.main.findViewById<ViewGroup>(R.id.layoutSections).let { list ->
        (0 until list.childCount).map(list::getChildAt).filter { it.id == R.id.cardSection && it.visibility == View.VISIBLE }
            .map { it.findViewById<TextView>(R.id.tvSectionName).text.toString() }
    }

    private fun row(): View? = screen.main.findViewById<ViewGroup>(R.id.layoutSections).let { list ->
        (0 until list.childCount).map(list::getChildAt).find { it.findViewById<TextView>(R.id.tvSectionName)?.text == "Charts" }
    }

    private fun fact() = row()!!.findViewById<TextView>(R.id.tvSectionFact).text.toString()

    private fun open(vararg hidden: InlineSubTab) {
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.0)
        screen.preferences.menu.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { it !in hidden })
        screen.open()
    }

    private fun keep(text: String) = ChartStore(screen.app).run { write(nameFor(edmonton.latitude, edmonton.longitude, "closest"), text) }

    @Test
    fun itStandsAfterTheSevenDaysWhereverTheyAre() {
        screen.preferences.menu.saveMenuOrder(
            listOf("CURRENT", "SEVEN_DAY", "SEPARATOR", "SOLUNAR", "HOURLY", "NATURAL_LIGHT", "SEPARATOR", "DARK_SKY", "NIGHT_VISIBILITY", "LUNAR_CALENDAR")
        )
        open()
        assertEquals(listOf("7-Day Forecast", "Charts"), names().take(2))
        // Also when the page of the seven days is open between them
        screen.tap(InlineSubTab.SEVEN_DAY)
        assertEquals(listOf(InlineSubTab.SEVEN_DAY), screen.openPages())
        assertEquals(listOf("7-Day Forecast", "Charts"), names().take(2))
        val list = screen.main.findViewById<ViewGroup>(R.id.layoutSections)
        assertTrue(list.indexOfChild(row()) > list.indexOfChild(screen.page(InlineSubTab.SEVEN_DAY)))
    }

    @Test
    fun withoutTheSevenDaysItStandsAfterTheHours() {
        open(InlineSubTab.SEVEN_DAY)
        assertEquals(names().indexOf("Hourly Forecast") + 1, names().indexOf("Charts"))
    }

    @Test
    fun withoutBothItIsTheFirst() {
        open(InlineSubTab.SEVEN_DAY, InlineSubTab.HOURLY)
        assertEquals("Charts", names().first())
    }

    @Test
    fun withoutAForecastThereIsNoRow() {
        screen.open()
        assertEquals(View.GONE, row()!!.visibility)
    }

    /** The privacy policy says it: no request for the charts before they are opened. */
    @Test
    fun itOpensTheChartsAndAsksNothing() {
        open()
        screen.await("the fact") { fact() == "How good was the forecast?" }
        val asked = screen.network.hosts.toList()
        assertTrue("$asked", asked.none { "previous" in it || "aviationweather" in it || "weather.gc.ca" in it || "rcc-acis" in it || "archive" in it })
        val button = row()!!.findViewById<View>(R.id.layoutSectionButton)
        assertEquals("Charts, How good was the forecast?", button.contentDescription)
        button.performClick()
        assertEquals(ChartsActivity::class.java.name, shadowOf(screen.main).nextStartedActivity.component!!.className)
        assertEquals(asked, screen.network.hosts.toList())
    }

    @Test
    fun itSaysWhichForecastWasTheClosestThisWeek() {
        val today = LocalDate.now(edmontonZone)
        keep("$today\tGEM")
        open()
        screen.await("one") { fact() == "GEM was the closest forecast this week" }
        keep("${today.minusDays(1)}\tECMWF,GEM,GFS")
        screen.toTheBackAndToTheFront()
        screen.await("several") { fact() == "About equally close: ECMWF, GEM, GFS" }
        // Two days old: no longer this week; and a file that is no such file
        for (text in listOf("${today.minusDays(2)}\tGEM", "nothing", "x\ty")) {
            keep(text)
            screen.toTheBackAndToTheFront()
            screen.await("the question") { fact() == "How good was the forecast?" }
        }
    }

    /** As the facts of the other rows, on a phone of 360 dp with the usual letters. */
    @Test
    fun itsFactFitsOnOneLine() {
        open()
        for ((models, text) in mapOf(
            "GEM" to "GEM was the closest forecast this week", "ECMWF,GEM,GFS" to "About equally close: ECMWF, GEM, GFS", "" to "How good was the forecast?"
        )) {
            keep("${LocalDate.now(edmontonZone)}\t$models")
            screen.toTheBackAndToTheFront()
            screen.await(text) { fact() == text }
            assertEquals(text, 1, row()!!.findViewById<TextView>(R.id.tvSectionFact).lineCount)
        }
    }
}
