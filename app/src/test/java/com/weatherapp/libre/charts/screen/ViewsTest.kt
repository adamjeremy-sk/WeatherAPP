// Tests the days, the month and the forecasts of the charts screen with recorded answers: their numbers, what may be called normal, and what is asked when.
package com.weatherapp.libre.charts.screen

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.MainThreadTime
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.bismarck
import com.weatherapp.libre.charts.fixture
import com.weatherapp.libre.charts.lhasa
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.initializeWorkManagerWithoutWidgetSync
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ViewsTest {

    private val services = FakeServices(MainThreadTime())
    private var screen: ChartsScreen? = null

    @Before
    fun setUp() {
        initializeWorkManagerWithoutWidgetSync(RuntimeEnvironment.getApplication())
        ShadowSettings.set24HourTimeFormat(false)
    }

    @After
    fun tearDown() {
        screen?.close()
    }

    private fun open(place: ChartPlace, view: Int, model: ForecastModel = ForecastModel.GEM) =
        ChartsScreen(services, model).also { screen = it }.open(place, "Here").awaitAll().show(view)

    private fun ChartsScreen.pickDay(date: String): List<String> {
        activity.findViewById<DaysChartView>(R.id.chartDays).pick(LocalDate.parse(date))
        return words().map { it.replace('\u00A0', ' ') }
    }

    private fun ChartsScreen.plain(id: Int) = text(id).replace('\u00A0', ' ')

    /** In the recording, in Fahrenheit: 43 and 13, normal 24 and 5, records 54 (2005) and -37 (1990). */
    @Test
    fun aDayIsHeldAgainstTheOfficialNormalsAndRecords() {
        val screen = open(bismarck, R.id.btnViewDays)
        screen.pickDay("2026-12-26")
        val words = screen.about().lines().drop(1).take(6)
        assertEquals(
            listOf("Yesterday, Sat, Dec 26", "Actual: high 6.1°C, low -10.6°C", "7.5° warmer than average", "30-year average: high -4.4°C, low -15.0°C", "Record high 12.2°C (2005)", "Record low -38.3°C (1990)"), words
        )
        assertTrue(screen.about(), "30-year average\nThe official one of Bismarck Airport.\nRecords: Bismarck Airport." in screen.about())
        // The same day again: the key
        screen.activity.findViewById<DaysChartView>(R.id.chartDays).pick(null)
        assertEquals(listOf("High", "Low", "Actual", "Forecast", "30-year average", "Records"), screen.words())
    }

    @Test
    fun aDifferenceInFahrenheitHasNoZeroToMove() {
        val new = ChartsScreen(services).also { screen = it }
        new.preferences.saveUnitSystem(UnitSystem.US_CUSTOMARY)
        new.open(bismarck, "Here").awaitAll().show(R.id.btnViewDays)
        val words = new.pickDay("2026-12-26")
        assertEquals("Actual: high 43.0°F, low 13.0°F", words[1])
        assertEquals("13.5° warmer than average", words[2])
    }

    /** The airport measures no rain and snow; its strongest gust of that day stands in the book of the climate station. */
    @Test
    fun whatTheStationDoesNotMeasureIsNamedAsTheModels() {
        val screen = open(regina, R.id.btnViewDays)
        screen.tap(R.id.btnRain)
        assertEquals(listOf("Mon, Dec 21", "By the model: 14.2 mm", "Snow: 9.9 cm"), screen.pickDay("2026-12-21"))
        assertTrue("What the station doesn't report is by the model GEM" in screen.about())
        assertEquals(listOf("Tomorrow, Mon, Dec 28", "Forecast: 0.0 mm"), screen.pickDay("2026-12-28"))
        screen.tap(R.id.btnWind)
        val wind = screen.pickDay("2026-12-21")
        assertTrue("$wind", wind[1].startsWith("Actual: up to ") && wind[2] == "Gusts: 64 km/h")
        screen.tap(R.id.btnTemperature)
        assertEquals("Actual: high -6.7°C, low -16.8°C", screen.pickDay("2026-12-26")[1])
        // The range was moved to the station, so its extremes were read by no thermometer
        assertTrue("${screen.words()}", "Coldest since 1996: about " in screen.about())
    }

    /** Berlin's highs and lows are from hourly readings, its range is an estimate: nothing there is warmer or colder than normal. */
    @Test
    fun whereTheRangeDoesNotFitNothingIsCalledWarmerOrColder() {
        val screen = open(berlin, R.id.btnViewDays)
        val words = screen.pickDay("2026-12-26")
        assertTrue("$words", "from hourly readings" in words && "30-year average (estimate): " in screen.about())
        val said = mutableListOf<String>()
        said += words
        screen.show(R.id.btnViewMonth)
        said += listOf(screen.text(R.id.tvMonthSum), screen.text(R.id.tvMonthDays)) + screen.words() + screen.about().lines()
        said += rows()
        // The model keeps seven past days: that the average is of these alone stays in sight
        assertEquals("From 7 of 26 days.", screen.text(R.id.tvMonthDays))
        assertTrue("${said.size}", said.size > 40)
        assertEquals(emptyList<String>(), said.filter { "warmer" in it || "colder" in it || "about average" in it })
        assertTrue(screen.about(), "The 30-year average here doesn't match a station" in screen.about())
        // There is an airport near, it only keeps no book of days
        assertTrue("No station near here has daily records: the days are by the model GEM." in screen.about())
        assertEquals(View.GONE, screen.activity.findViewById<View>(R.id.layoutMonthColours).visibility)
    }

    private fun rows(): List<String> {
        val list = screen!!.activity.findViewById<RecyclerView>(R.id.rvChartHours)

        @Suppress("UNCHECKED_CAST")
        val adapter = list.adapter as RecyclerView.Adapter<ChartListAdapter.Row>
        val row = adapter.onCreateViewHolder(list, 0)
        return (0 until adapter.itemCount).map {
            adapter.onBindViewHolder(row, it)
            "${row.binding.tvChartHour.text}: ${row.binding.tvChartHourWords.text}".replace('\u00A0', ' ')
        }
    }

    /** The mean of the 26 days was worked out from the recording apart from the app: 5.096, highs 4.316, lows -8.932. */
    @Test
    fun theMonthSaysHowWarmItWas() {
        val screen = open(bismarck, R.id.btnViewMonth)
        assertEquals("December 2026", screen.text(R.id.tvMonthName))
        assertEquals("So far this month: 5.1° warmer than average", screen.text(R.id.tvMonthSum))
        assertEquals("On average: high 4.3°C, low -8.9°C", screen.plain(R.id.tvMonthDays))
        assertTrue("All days are there: nothing to say of them", "of 26 days" !in screen.about())
        assertEquals("December 2026. So far this month: 5.1° warmer than average", screen.activity.findViewById<View>(R.id.chartMonth).contentDescription)
        assertEquals(31, rows().size)
        val before = screen.activity.findViewById<View>(R.id.btnMonthBefore)
        assertFalse(screen.activity.findViewById<View>(R.id.btnMonthAfter).isEnabled)
        repeat(12) {
            assertTrue(before.isEnabled)
            screen.show(R.id.btnMonthBefore)
        }
        assertEquals("December 2025", screen.text(R.id.tvMonthName))
        assertFalse("Twelve months back is the end", before.isEnabled)
        assertTrue(screen.text(R.id.tvMonthSum), screen.text(R.id.tvMonthSum).startsWith("This month was: "))
    }

    /** The recording has only the last five days of November. */
    @Test
    fun aMonthIsNotJudgedByAFewOfItsDays() {
        val screen = open(regina, R.id.btnViewMonth)
        assertEquals("On average: high -0.4°C, low -13.0°C", screen.plain(R.id.tvMonthDays))
        screen.show(R.id.btnMonthBefore)
        assertTrue(screen.text(R.id.tvMonthSum), screen.text(R.id.tvMonthSum).startsWith("On average: "))
        assertEquals("From 5 of 30 days.", screen.text(R.id.tvMonthDays))
        val about = screen.about()
        for (words in listOf("From 5 of 30 days.", "Too few days are known to compare the month with the 30-year average.")) assertTrue(about, words in about)
    }

    /**
     * 22 minutes after midnight the book of the climate station does not have the 26th yet. The real-time readings have -7.4 at
     * most and -16.3 at least in 23 of its hours, worked out from the recording apart from the app; midnight is the airport service's.
     */
    @Test
    fun aDayThatIsNotInTheBookYetIsMadeOfTheHourlyReadings() {
        services.now = Instant.parse("2026-12-27T06:22:00Z")
        services.instead = { url ->
            when {
                "climate-hourly" in url -> """{"features":[]}"""
                "climate-daily" in url && "skipGeometry" !in url -> withoutDaysFrom("2026-12-26")
                else -> null
            }
        }
        val screen = open(regina, R.id.btnViewMonth)
        val row = rows()[25]
        assertTrue(row, row.startsWith("Yesterday, Sat, Dec 26: Actual: high -7.4°C, low -16.3°C • from hourly readings"))
        val about = screen.about()
        // The day counts like the others: no day is missing
        assertTrue(about, "NOAA Aviation Weather Center" in about && "Environment and Climate Change Canada" in about && "of 26 days" !in about)
        assertTrue(screen.text(R.id.tvMonthDays), "From " !in screen.text(R.id.tvMonthDays))
    }

    /** On the 27th the recording ends at 16:01: 17 readings are too few for a day. The model had 2.5 and -10.4; it does not count for the average. */
    @Test
    fun withoutEnoughReadingsTheDayIsTheModels() {
        services.now = Instant.parse("2026-12-28T06:22:00Z")
        val screen = open(regina, R.id.btnViewMonth)
        val row = rows()[26]
        assertTrue(row, row.startsWith("Yesterday, Sun, Dec 27: By the model: high 2.5°C, low -10.4°C") && "than average" !in row)
        assertTrue(screen.about(), "From 26 of 27 days." in screen.about())
        assertEquals("On average: high -0.4°C, low -13.0°C\nFrom 26 of 27 days.", screen.plain(R.id.tvMonthDays))
    }

    private fun withoutDaysFrom(date: String): String {
        val answer = JsonParser.parseString(fixture("eccc_daily_regina.json")).asJsonObject
        val kept = JsonArray()
        answer.getAsJsonArray("features").filter { it.asJsonObject.getAsJsonObject("properties")["LOCAL_DATE"].asString < date }.forEach(kept::add)
        answer.add("features", kept)
        return answer.toString()
    }

    /** The errors of the gate's order: GEM 2.02 and 1.74, GFS 2.29 and 1.89, ECMWF 2.21 and 1.66, CMA 3.59 and 2.60. */
    @Test
    fun theForecastsAreHeldAgainstTheThermometer() {
        val screen = open(regina, R.id.btnViewForecasts)
        assertEquals(
            listOf(
                "ECMWF: Last 7 days: 2.2° • Last 30 days: 1.7°", "GEM: Last 7 days: 2.0° • Last 30 days: 1.7°",
                "GFS: Last 7 days: 2.3° • Last 30 days: 1.9°", "CMA-GFS: Last 7 days: 3.6° • Last 30 days: 2.6°"
            ), rows()
        )
        assertEquals(listOf("ECMWF, GEM, and GFS were about equally close in the last 30 days.", "The forecast you use"), screen.words())
        assertEquals(View.GONE, screen.activity.findViewById<View>(R.id.groupMeasure).visibility)
    }

    @Test
    fun anEnsembleIsNotAmongTheComparedAndWithoutAThermometerThereIsNoScore() {
        assertTrue("The forecast you use, GEFS, is not compared here." in open(regina, R.id.btnViewForecasts, ForecastModel.GEFS).about())
        screen!!.close()
        val lhasa = open(lhasa, R.id.btnViewForecasts)
        assertEquals("There is no weather station near, so nothing to hold the forecasts against.", lhasa.text(R.id.tvScoresNone))
        assertEquals(View.GONE, lhasa.activity.findViewById<View>(R.id.chartScores).visibility)
        assertEquals(emptyList<String>(), lhasa.words())
    }

    /** The averages take minutes, so they begin with whichever view is open first; the days and the records only with a view that shows them. Each is asked for once. */
    @Test
    fun eachViewAsksOnlyForWhatItShows() {
        val screen = ChartsScreen(services).also { screen = it }.open(regina, "Here").awaitAll()
        assertEquals("The averages begin with the first view, the rest not", listOf(3, 0, 0), listOf("archive-api", "ltce-temperature", "&limit=100&").map(services::askedFor))
        screen.show(R.id.btnViewDays)
        assertEquals(listOf(3, 1), listOf("archive-api", "&limit=100&").map(services::askedFor))
        val asked = services.asked.size
        screen.show(R.id.btnViewHours).show(R.id.btnViewDays)
        assertEquals("Nothing is asked twice", asked, services.asked.size)
    }

    @Test
    fun theNormalValuesSayThatTheyAreOnTheirWayOrRefused() {
        services.broken["archive-api"] = 429
        val screen = open(regina, R.id.btnViewDays)
        assertEquals("Could not be loaded: 30-year average", screen.text(R.id.tvChartTroubles))
        assertTrue("The 30-year average can't be loaded today. The app tries again tomorrow." in screen.about())
        assertTrue("${screen.words()}", "High" in screen.words() && "30-year average" !in screen.words())
        assertEquals("There is nothing to try again today", View.GONE, screen.activity.findViewById<View>(R.id.btnChartTryAgain).visibility)
    }

    /** The normal values take minutes: the month that came meanwhile stays when they arrive. */
    @Test
    fun aSlowPartDoesNotTakeAwayWhatCameBeforeIt() {
        services.takes = { if ("archive-api" in it) 5000 else 0 }
        val screen = ChartsScreen(services).also { screen = it }.open(regina, "Here")
        screen.await("the hours") { "Actual" in screen.words() }
        screen.tap(R.id.btnViewMonth)
        screen.await("the days of the month") { screen.text(R.id.tvMonthSum).startsWith("On average") }
        assertEquals(true, screen.bar().state?.isCountdown)
        assertTrue("The first time this takes a few minutes" in screen.about())
        screen.awaitAll()
        screen.await("the normal values") { "than average" in screen.text(R.id.tvMonthSum) }
        assertTrue(screen.plain(R.id.tvMonthDays), screen.plain(R.id.tvMonthDays) == "On average: high -0.4°C, low -13.0°C")
    }

    @Test
    fun theViewTheMonthAndThePickedDayStayWhenTheScreenIsBuiltAgain() {
        val first = open(bismarck, R.id.btnViewDays)
        val picked = first.pickDay("2026-12-26")
        first.show(R.id.btnViewMonth).show(R.id.btnMonthBefore)
        val state = android.os.Bundle()
        first.controller.pause().stop().saveInstanceState(state).destroy()
        val again = ChartsScreen(services).also { screen = it }.open(bismarck, "Here", state)
        again.await("November") { again.text(R.id.tvMonthName) == "November 2026" }
        again.show(R.id.btnViewDays)
        assertEquals(picked, again.words().map { it.replace('\u00A0', ' ') })
    }

    @Test
    fun theViewSeenLastIsTheFirstOneNextTime() {
        open(bismarck, R.id.btnViewMonth)
        screen!!.close()
        val next = ChartsScreen(services).also { screen = it }.open(bismarck, "Here", isFirst = false)
        next.await("the month") { next.text(R.id.tvMonthName) == "December 2026" }
        assertEquals(View.GONE, next.chart().visibility)
        assertEquals(View.VISIBLE, next.activity.findViewById<View>(R.id.chartMonth).let { (it.parent as View).visibility })
    }
}
