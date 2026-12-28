// Tests the normal range: its values, and that its heavy requests are slow, resumed, stopped by a refusal and never early.
package com.weatherapp.libre.charts

import android.app.Application
import com.google.gson.JsonParser
import com.weatherapp.libre.net.OpenMeteoTraffic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.MonthDay
import java.util.Locale
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NormalRangeTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val services = FakeServices()
    private val charts = services.repository(app)

    private fun files() = ChartStore(app).files().map { it.name.substringAfter('.') }.sorted()

    private fun check(
        range: NormalRange,
        day: MonthDay,
        max: Double,
        min: Double,
        warmest: Double,
        warmYear: Int,
        coldest: Double,
        coldYear: Int
    ) {
        val normal = range.days.getValue(day)
        assertEquals("$day", max, normal.meanMax, 1e-5)
        assertEquals("$day", min, normal.meanMin, 1e-5)
        assertEquals("$day", warmest, normal.warmest, 1e-5)
        assertEquals("$day", warmYear, normal.warmestYear)
        assertEquals("$day", coldest, normal.coldest, 1e-5)
        assertEquals("$day", coldYear, normal.coldestYear)
    }

    /**
     * Expected values computed from the recordings apart from the app: the mean of the 15 days around and the extremes of
     * the day itself from the archive, then the station's difference of the month, on a line from mid-month to mid-month.
     */
    @Test
    fun reginasRangeIsTheThirtyYearsMovedToItsAirport() = runBlocking {
        val range = charts.normalRange(regina).value()
        assertEquals(366, range.days.size)
        assertEquals("REGINA INTL", (range.basis as RangeBasis.Adjusted).stationName)
        check(range, MonthDay.of(12, 27), -9.391464, -19.053713, 4.657647, 1999, -35.474602, 2021)
        check(range, MonthDay.of(2, 29), -6.426631, -16.405569, 9.482014, 2020, -20.721691, 1996)
        check(range, MonthDay.of(1, 1), -9.663734, -19.600135, 4.341822, 1997, -36.324579, 2022)
        check(range, MonthDay.of(7, 15), 25.837377, 11.705707, 33.882710, 2021, 6.580374, 2009)
        assertTrue(range.days.values.all { it.meanPrecipitationMm == null })

        assertEquals(listOf(Duration.ofSeconds(70), Duration.ofSeconds(70)), services.pauses.toList())
        for (years in listOf("1996-01-01&end_date=2005", "2006-01-01&end_date=2015", "2016-01-01&end_date=2025")) {
            assertEquals(years, 1, services.askedFor(years))
        }
        assertEquals(1, services.askedFor("skipGeometry=true"))
        assertEquals(listOf("normals"), files().filter { it.startsWith("normals") && "-" !in it })
        // Read back from the file.
        assertEquals(range, charts.normalRange(regina).value())
        assertEquals(3, services.askedFor("archive-api"))
    }

    /** The prompt's check: the official averages of 1981 to 2010, within 1.5 degrees in every month. */
    @Test
    fun reginasRangeIsNearItsOfficialAverages() = runBlocking {
        val range = charts.normalRange(regina).value()
        val official = JsonParser.parseString(fixture("eccc_normals_4016560.json")).asJsonObject.getAsJsonArray("features")
            .map { it.asJsonObject.getAsJsonObject("properties") }
        val outside = mutableListOf<String>()
        val table = StringBuilder("month official-high adjusted-high official-low adjusted-low\n")
        for (month in 1..12) {
            fun official(id: Int) = official.first { it.get("NORMAL_ID").asInt == id && it.get("MONTH").asInt == month }.get("VALUE").asDouble
            val days = range.days.filterKeys { it.monthValue == month }.values
            val high = days.map { it.meanMax }.average()
            val low = days.map { it.meanMin }.average()
            table.appendLine("%d %.2f %.2f %.2f %.2f".format(Locale.US, month, official(5), high, official(8), low))
            if (abs(high - official(5)) > 1.5) outside.add("month $month high %.2f".format(Locale.US, high - official(5)))
            if (abs(low - official(8)) > 1.5) outside.add("month $month low %.2f".format(Locale.US, low - official(8)))
        }
        println(table)
        assertEquals(emptyList<String>(), outside)
    }

    @Test
    fun berlinsRangeIsAnEstimateWithItsPrecipitation() = runBlocking {
        val range = charts.normalRange(berlin).value()
        assertEquals(RangeBasis.Estimate, range.basis)
        assertEquals(1.619333, range.days.getValue(MonthDay.of(12, 27)).meanPrecipitationMm!!, 1e-6)
        assertEquals(1.336215, range.days.getValue(MonthDay.of(2, 29)).meanPrecipitationMm!!, 1e-6)
    }

    @Test
    fun aCanadianPlaceWithoutAStationsHistoryIsNotAdjusted() = runBlocking {
        // The stations around Toronto answer with no days.
        val toronto = ChartPlace(43.6535, -79.3839, "CA", 91.0, regina.zone)
        assertEquals(RangeBasis.NotAdjusted, charts.normalRange(toronto).value().basis)
        assertEquals(3, services.askedFor("skipGeometry"))
    }

    @Test
    fun aFailedStationHistoryDoesNotAskTheArchiveAgain() = runBlocking {
        services.broken["skipGeometry"] = 500
        assertEquals(ChartPart.Failed, charts.normalRange(regina))
        services.broken.clear()
        assertTrue(charts.normalRange(regina).value().basis is RangeBasis.Adjusted)
        assertEquals(3, services.askedFor("archive-api"))
    }

    /** Expected values computed from the recording: Fahrenheit of the official normals and of the extremes of 1996 to 2025. */
    @Test
    fun aUsStationsRangeIsItsOfficialNormalsAndNoArchiveIsAsked() = runBlocking {
        val range = charts.normalRange(bismarck).value()
        assertEquals("Bismarck Arpt", (range.basis as RangeBasis.Official).stationName)
        assertEquals(366, range.days.size)
        check(range, MonthDay.of(12, 27), -4.444444, -15.0, 8.333333, 1999, -31.666667, 2017)
        check(range, MonthDay.of(2, 29), 0.555556, -11.111111, 8.888889, 2020, -21.111111, 1996)
        check(range, MonthDay.of(7, 15), 29.444444, 14.444444, 41.111111, 2002, 7.777778, 2014)
        assertEquals(0.633871, range.days.getValue(MonthDay.of(12, 27)).meanPrecipitationMm!!, 1e-6)
        assertEquals(0, services.askedFor("open-meteo"))
    }

    @Test
    fun aUsPlaceWhoseStationsTheClimateCentersDoNotKnowGetsTheArchive() = runBlocking {
        val denver = ChartPlace(39.7392, -104.9847, "US", 1609.0, bismarck.zone)
        assertEquals(RangeBasis.NotAdjusted, charts.normalRange(denver).value().basis)
        assertEquals(3, services.askedFor("rcc-acis"))
        assertEquals(3, services.askedFor("archive-api"))
    }

    @Test
    fun brokenOffItGoesOnWhereItStopped() = runBlocking {
        val waiting = CompletableDeferred<Unit>()
        val broken = ChartsRepository(app, services.client, { services.now }) {
            waiting.complete(Unit)
            awaitCancellation()
        }
        val first = launch { broken.normalRange(regina) }
        waiting.await()
        first.cancelAndJoin()
        assertEquals(1, services.askedFor("archive-api"))

        services.now += Duration.ofSeconds(30)
        charts.normalRange(regina).value()
        assertEquals(3, services.askedFor("archive-api"))
        assertEquals(1, services.askedFor("start_date=1996"))
        // 30 of the 70 seconds had passed.
        assertEquals(listOf(Duration.ofSeconds(40), Duration.ofSeconds(70)), services.pauses.toList())
    }

    @Test
    fun aRefusalEndsItForThatDayForEveryPlace() = runBlocking {
        services.broken["start_date=2006"] = 429
        assertEquals(ChartPart.NotAvailable, charts.normalRange(regina))
        services.broken.clear()
        services.now += Duration.ofMinutes(10)
        assertEquals(ChartPart.NotAvailable, charts.normalRange(regina))
        assertEquals(ChartPart.NotAvailable, charts.normalRange(berlin))
        assertEquals(2, services.askedFor("archive-api"))
        services.now += Duration.ofDays(1)
        charts.normalRange(regina).value()
        assertEquals(1, services.askedFor("start_date=1996"))
    }

    @Test
    fun aPieceThatFailsGivesNoRangeFromTheOthers() = runBlocking {
        services.broken["start_date=2016"] = 500
        assertEquals(ChartPart.Failed, charts.normalRange(regina))
        assertEquals(ChartPart.NotAvailable, charts.records(berlin, listOf(java.time.LocalDate.parse("2026-12-27"))))
        services.broken.clear()
        charts.normalRange(regina).value()
        assertEquals(4, services.askedFor("archive-api"))
    }

    @Test
    fun itWaitsForAForecastRequestToEnd() = runBlocking {
        val forecast = CompletableDeferred<Unit>()
        val request = launch { OpenMeteoTraffic.counted { forecast.await() } }
        delay(50)
        val range = async { charts.normalRange(regina) }
        delay(300)
        assertTrue(services.asked.toString(), services.asked.isEmpty())
        forecast.complete(Unit)
        range.await().value()
        request.join()
        assertEquals(3, services.askedFor("archive-api"))
    }
}
