// Tests that a service that does not answer takes only its own values away, that the result says so, and that a later try fills it.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.weatherapp.libre.ForecastModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FailingServicesTest {

    private val services = FakeServices()
    private val charts = services.repository(RuntimeEnvironment.getApplication())
    private val model = ForecastModel.GEM
    private val yesterday = LocalDate.of(2026, 12, 26)

    private fun <T> loaded(part: ChartPart<T>): ChartPart.Loaded<T> = part as? ChartPart.Loaded ?: throw AssertionError("Not loaded: $part")

    /** Of the 24 hours of the 26th the airport read -7 at most and -16 at least, worked out from the recording apart from the app. */
    @Test
    fun withoutTheClimateServiceReginaHasItsAirport() = runBlocking {
        services.broken["climate-"] = 503
        val part = loaded(charts.happened(regina, model))
        assertTrue(part.isIncomplete)
        assertEquals("Regina International Airport", (part.value.source as PastSource.Thermometer).stationName)
        assertEquals(24, part.value.hours.count { it.time.atZone(regina.zone).toLocalDate() == yesterday })
        val day = part.value.days.single { it.date == yesterday }
        assertEquals(listOf(-7.0, -16.0), listOf(day.temperatureMax, day.temperatureMin))
        assertTrue(part.value.daysFromHours)
        // The airport's readings go back 14 days: enough for the week, not for the month
        val scores = loaded(charts.scores(regina))
        assertTrue(scores.isIncomplete && scores.value.week != null && scores.value.month == null)

        services.broken.clear()
        val again = loaded(charts.happened(regina, model))
        assertFalse(again.isIncomplete)
        assertEquals(-6.7, again.value.days.single { it.date == yesterday }.temperatureMax!!, 0.0)
        val whole = loaded(charts.scores(regina))
        assertTrue(!whole.isIncomplete && whole.value.month != null)
    }

    @Test
    fun withoutTheClimateCentersBismarckHasItsAirport() = runBlocking {
        services.broken["rcc-acis"] = 503
        val part = loaded(charts.happened(bismarck, model))
        assertTrue(part.isIncomplete && part.value.daysFromHours)
        assertEquals("Bismarck Airport", (part.value.source as PastSource.Thermometer).stationName)
        assertTrue(part.value.hours.size > 100 && part.value.days.isNotEmpty())
        services.broken.clear()
        val again = loaded(charts.happened(bismarck, model))
        assertFalse(again.isIncomplete || again.value.daysFromHours)
        // 43 degrees Fahrenheit
        assertEquals(6.11, again.value.days.single { it.date == yesterday }.temperatureMax!!, 0.01)
    }

    @Test
    fun withoutTheAirportsReginaHasItsClimateStation() = runBlocking {
        services.broken["aviationweather"] = 503
        val part = loaded(charts.happened(regina, model))
        assertTrue(part.isIncomplete)
        assertEquals("Regina International", (part.value.source as PastSource.Thermometer).stationName)
        assertEquals(-6.7, part.value.days.single { it.date == yesterday }.temperatureMax!!, 0.0)
        assertTrue(part.value.hours.isNotEmpty())
        val scores = loaded(charts.scores(regina))
        assertTrue(scores.value.month != null)
    }

    @Test
    fun withoutTheAirportsBismarckHasTheDaysOfTheClimateCenters() = runBlocking {
        services.broken["aviationweather"] = 503
        val part = loaded(charts.happened(bismarck, model))
        assertTrue(part.isIncomplete && part.value.hours.isEmpty())
        assertEquals(6.11, part.value.days.single { it.date == yesterday }.temperatureMax!!, 0.01)
    }

    /** Not the model in the place of a thermometer: that would look as if there were none. */
    @Test
    fun whenNothingMeasuredComesThePartFails() = runBlocking {
        for (service in listOf("aviationweather", "climate-", "rcc-acis")) services.broken[service] = 503
        for (place in listOf(regina, bismarck, berlin)) {
            assertEquals(ChartPart.Failed, charts.happened(place, model))
            assertEquals(ChartPart.Failed, charts.scores(place))
        }
    }

    /** What a service had sent before stands in for it; when all are silent it is old, and is said to be. */
    @Test
    fun whatWasStoredStandsInForAServiceThatFails() = runBlocking {
        charts.happened(regina, model).value()
        services.now += Duration.ofHours(3)
        services.broken["climate-"] = 503
        val part = loaded(charts.happened(regina, model))
        assertTrue(part.isIncomplete)
        assertEquals(-6.7, part.value.days.single { it.date == yesterday }.temperatureMax!!, 0.0)
        services.now += Duration.ofHours(3)
        services.broken["aviationweather"] = 503
        val old = charts.happened(regina, model) as ChartPart.Stored
        assertEquals(recordedAt, old.asOf)
    }

    /** The row of the main page is not told a result of which a part is missing. */
    @Test
    fun anIncompleteScoreIsNotKeptForTheMainPage() = runBlocking {
        val store = ChartStore(RuntimeEnvironment.getApplication())
        fun closest() = ClosestForecast.ofThisWeek(store, regina.latitude, regina.longitude, LocalDate.of(2026, 12, 27))
        services.broken["climate-"] = 503
        charts.scores(regina)
        assertEquals(emptyList<ForecastModel>(), closest())
        services.broken.clear()
        charts.scores(regina)
        assertEquals(3, closest().size)
    }

    /** The station sends its days of the 21st and later only on January 2: six days late. */
    @Test
    fun aDayThatComesLateIsAskedForOnceADayUntilItIsThere() = runBlocking {
        val december = YearMonth.of(2026, 12)
        var isLate = true
        services.instead = { url -> if ("climate-daily" in url && "skipGeometry" !in url && isLate) reginaDaysBefore("2026-12-21") else null }
        suspend fun days() = charts.month(regina, december, model).value().days.count { it.temperatureMax != null }
        assertEquals(20, days())
        services.now += Duration.ofDays(4)
        assertEquals(20, days())
        val asked = services.askedFor("climate-daily")
        services.now += Duration.ofHours(5)
        days()
        // The youngest days are asked for each hour, and with them no older one
        assertTrue(services.asked.last { "climate-daily" in it }.let { "datetime=2026-12-21" !in it })
        assertTrue(services.askedFor("climate-daily") <= asked + 1)
        services.now += Duration.ofHours(24)
        isLate = false
        assertEquals("The month before is still looked at", 26, days())
    }

    /** After the month that follows, a day that never came is let go. */
    @Test
    fun aDayOfAMonthLongAgoIsNotAskedForAgain() = runBlocking {
        val october = YearMonth.of(2026, 10)
        services.instead = { url -> if ("climate-daily" in url && "skipGeometry" !in url) """{"features":[]}""" else null }
        charts.month(regina, october, model)
        val asked = services.askedFor("climate-daily")
        services.now += Duration.ofDays(3)
        charts.month(regina, october, model)
        assertEquals(asked, services.askedFor("climate-daily"))
    }

    private fun reginaDaysBefore(date: String): String {
        val answer = JsonParser.parseString(fixture("eccc_daily_regina.json")).asJsonObject
        val kept = JsonArray()
        answer.getAsJsonArray("features").filter { it.asJsonObject.getAsJsonObject("properties")["LOCAL_DATE"].asString < date }.forEach(kept::add)
        answer.add("features", kept)
        return answer.toString()
    }
}
