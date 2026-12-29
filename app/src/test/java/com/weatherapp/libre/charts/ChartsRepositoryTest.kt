// Tests what the charts get for a place, from recorded answers: its parts, their files and what is asked how often.
package com.weatherapp.libre.charts

import android.app.Application
import com.weatherapp.libre.CacheInspector
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.afterTabsChanged
import com.weatherapp.libre.initializeWorkManagerWithoutWidgetSync
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate
import java.time.MonthDay

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChartsRepositoryTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val services = FakeServices()
    private val charts = services.repository(app)

    private fun date(text: String) = LocalDate.parse(text)

    @Test
    fun whatHappenedInReginaIsItsAirportAndOnFinishedDaysItsClimateStation() = services.run {
        val happened = charts.happened(regina, ForecastModel.GEM, services.now).value()
        val source = happened.source as PastSource.Thermometer
        assertEquals("Regina International Airport", source.stationName)
        assertEquals(4.4, source.distanceKm, 0.1)
        // Seven days of 24 hours and today's 17, to 16:00.
        assertEquals(185, happened.hours.size)
        val midnight = setOf(java.time.Instant.parse("2026-12-27T06:00:00Z"))
        assertEquals("All of Environment Canada, in tenths, but for midnight, of which it has no message", midnight, happened.fromAirports)
        assertEquals(midnight, happened.hours.filter { it.isWholeDegrees }.map { it.time }.toSet())
        assertEquals("Regina International", (happened.daysSource as PastSource.Thermometer).stationName)
        assertEquals((20..26).map { date("2026-12-$it") }, happened.days.map { it.date })
        assertTrue(happened.days.all { it.precipitationMm == null })
        // The recording has a gust on four of the days.
        assertEquals(listOf(64.0, 44.0, 32.0, 39.0), happened.days.mapNotNull { it.gustMaxKmh })
        assertEquals(0, services.askedFor("open-meteo") + services.askedFor("api.weather.gov"))
        // The finished days in one request each for hours and days, and in one the two that are not finished there yet; one to the airport service, for midnight
        assertEquals(listOf(1, 1, 1, 1), listOf("climate-hourly", "climate-daily", "swob-realtime", "aviationweather").map(services::askedFor))
    }

    @Test
    fun elsewhereTheDaysAreFromTheHourlyReadings() = services.run {
        val happened = charts.happened(berlin, ForecastModel.ECMWF, services.now).value()
        assertEquals("Berlin/Brandenburg International", (happened.source as PastSource.Thermometer).stationName)
        assertTrue(happened.daysFromHours)
        assertEquals(happened.source, happened.daysSource)
        assertEquals(7, happened.days.size)
        assertEquals(10.0, happened.days.last().temperatureMax!!, 0.0)
        assertEquals(6.0, happened.days.last().temperatureMin!!, 0.0)
        assertTrue(happened.days.all { it.isWholeDegrees && it.precipitationMm == null })
        assertEquals(0, services.askedFor("open-meteo") + services.askedFor("weather.gc.ca") + services.askedFor("rcc-acis"))
    }

    @Test
    fun aUsPlaceHasTheAirportsHoursAndTheClimateCentersDays() = services.run {
        val happened = charts.happened(bismarck, ForecastModel.GEM, services.now).value()
        assertEquals("Bismarck Airport", (happened.source as PastSource.Thermometer).stationName)
        assertEquals("Bismarck Airport", (happened.daysSource as PastSource.Thermometer).stationName)
        assertEquals((20..26).map { date("2026-12-$it") }, happened.days.map { it.date })
        assertEquals(6.111111, happened.days.last().temperatureMax!!, 1e-5)
        assertEquals(-10.555556, happened.days.last().temperatureMin!!, 1e-5)
        assertEquals(0.0, happened.days.last().precipitationMm!!, 0.0)
        assertEquals(1, services.askedFor("rcc-acis"))
        assertEquals(0, services.askedFor("api.weather.gov"))
    }

    @Test
    fun withoutAnAirportItIsTheModelItself() = services.run {
        val happened = charts.happened(lhasa, ForecastModel.ECMWF, services.now).value()
        assertEquals(PastSource.ModelAnalysis(ForecastModel.ECMWF), happened.source)
        assertEquals(happened.source, happened.daysSource)
        assertEquals(7, happened.days.size)
        assertEquals(0, services.askedFor("aviationweather") + services.askedFor("weather.gc.ca"))
        assertEquals(1, services.askedFor("models=ecmwf_ifs025"))
        assertEquals(ChartPart.NotAvailable, charts.scores(lhasa).end())
    }

    @Test
    fun anAirportThatStoppedReportingIsPassedOver() = services.run {
        services.airports.remove("KBIS")
        services.airports["KY19"] = "KBIS"
        val happened = charts.happened(bismarck, ForecastModel.GEM, services.now).value()
        assertEquals("Mandan Municipal", (happened.source as PastSource.Thermometer).stationName)
        // The climate centers' days are still those of the nearest that they know.
        assertEquals("Bismarck Airport", (happened.daysSource as PastSource.Thermometer).stationName)
    }

    @Test
    fun whenNoStationHasReadingsThreeAreAskedAndTheModelServes() = services.run {
        val toronto = ChartPlace(43.6535, -79.3839, "CA", 91.0, regina.zone)
        val happened = charts.happened(toronto, ForecastModel.GEM, services.now).value()
        assertEquals(PastSource.ModelAnalysis(ForecastModel.GEM), happened.source)
        for (airport in listOf("CXTO", "CYTZ", "CYYZ")) assertEquals(airport, 3, services.askedFor("ids=$airport"))
        assertEquals(3, services.askedFor("climate-hourly"))
        // Of each airport first the two youngest days, then those that the climate stations do not have either
        for (airport in listOf("CXTO", "CYTZ", "CYYZ")) assertEquals(airport, 2, services.askedFor("icao_stn_id-value=$airport"))
    }

    /** As tried live: status 204 and an empty body. */
    @Test
    fun anAirportTheServiceDoesNotKnowIsPassedOver() = services.run {
        services.airports.remove("EDDB")
        val happened = charts.happened(berlin, ForecastModel.GEM, services.now).value()
        assertEquals(PastSource.ModelAnalysis(ForecastModel.GEM), happened.source)
        assertTrue(services.askedFor("ids=EDDB") > 0)
    }

    /** As tried live: status 200 and `{"error":"no data available"}`. */
    @Test
    fun aStationTheClimateCentersDoNotKnowIsPassedOver() = services.run {
        val denver = ChartPlace(39.7392, -104.9847, "US", 1609.0, bismarck.zone)
        services.airports["KBKF"] = "KBIS"
        val happened = charts.happened(denver, ForecastModel.GEM, services.now).value()
        assertEquals(3, services.askedFor("rcc-acis"))
        assertEquals(PastSource.ModelAnalysis(ForecastModel.GEM), happened.daysSource)
        assertEquals(ChartPart.NotAvailable, charts.records(denver, listOf(date("2026-12-26"))).end())
    }

    @Test
    fun aCutAnswerIsAskedForDayByDay() = services.run {
        val uncut = FakeServices().let { it.run { it.repository(app).pastHours(berlin).value() } }
        app.cacheDir.deleteRecursively()
        services.reportsEach = 5
        val happened = charts.happened(berlin, ForecastModel.GEM, services.now).value()
        assertEquals(uncut.hours, happened.hours)
        // Three pieces come back full, and each of their eight days is asked for by itself.
        assertEquals(11, services.askedFor("ids=EDDB"))
    }

    @Test
    fun anAnswerThatIsNotOfTheTimeAskedCountsForNothing() = services.run {
        services.ignoresTheEnd = true
        val part = charts.pastHours(berlin).end() as ChartPart.Loaded
        // Only the newest days were asked for without an end
        assertTrue(part.isIncomplete)
        assertEquals(setOf(date("2026-12-26"), date("2026-12-27")), part.value.hours.map { it.time.atZone(berlin.zone).toLocalDate() }.toSet())
        services.ignoresTheEnd = false
        assertEquals(7, charts.happened(berlin, ForecastModel.GEM, services.now).value().days.size)
    }

    @Test
    fun anAirportsScoreIsForAWeekAtOnceAndItsDaysStay() = services.run {
        val scores = charts.scores(berlin).value()
        assertEquals("Berlin/Brandenburg International", scores.station.stationName)
        assertTrue(scores.week != null)
        assertNull(scores.month)
        services.now += Duration.ofDays(20)
        services.airports.clear()
        charts.happened(berlin, ForecastModel.GEM, services.now).value()
        val kept = ChartStore(app).files().first { it.name.endsWith("airport-EDDB") }.readText()
        assertTrue("P\t2026-12-20" in kept)
    }

    /** Errors of the week: GEM 2.02, ECMWF 2.21, GFS 2.29, CMA-GFS 3.59; within 0.3 of the best one they count as equal. */
    @Test
    fun aScoreLeavesTheClosestForecastsForTheMainPage() = services.run {
        val today = LocalDate.of(2026, 12, 27)
        val store = ChartStore(app)
        fun closest(date: LocalDate) = ClosestForecast.ofThisWeek(store, regina.latitude, regina.longitude, date)
        assertEquals(emptyList<ForecastModel>(), closest(today))
        charts.scores(regina).value()
        val best = listOf(ForecastModel.GEM, ForecastModel.ECMWF, ForecastModel.GFS)
        assertEquals(best, closest(today))
        assertEquals(best, closest(today.plusDays(1)))
        assertEquals("Two days later it is another week", emptyList<ForecastModel>(), closest(today.plusDays(2)))
        assertEquals("Another place", emptyList<ForecastModel>(), ClosestForecast.ofThisWeek(store, berlin.latitude, berlin.longitude, today))
    }

    /** What the first drawing shows: also old values, without waiting for a request. */
    @Test
    fun whatIsStoredComesAtOnce() = services.run {
        charts.model(regina, ForecastModel.GEM).value()
        services.now += Duration.ofHours(30)
        services.takes = { 5000 }
        val before = services.now
        val stored = charts.model(regina, ForecastModel.GEM).first() as ChartPart.Stored
        assertTrue(stored.isOnItsWay && stored.asOf == recordedAt && stored.value.hours.isNotEmpty())
        assertEquals("Not after the answer, but at once", before, services.now)
    }

    @Test
    fun aPastDayIsAskedForOnceAndAYoungOneOnceAnHour() = services.run {
        charts.happened(regina, ForecastModel.GEM, services.now).value()
        charts.happened(regina, ForecastModel.GEM, services.now).value()
        assertEquals(1, services.askedFor("climate-hourly"))
        services.now += Duration.ofHours(1)
        charts.happened(regina, ForecastModel.GEM, services.now).value()
        // The days that are not two days over: the station's readings come late.
        // Hours and days.
        assertEquals(2, services.askedFor("datetime=2026-12-25/2026-12-27"))
        assertEquals(2, services.askedFor("climate-hourly"))
        services.now += Duration.ofDays(3)
        charts.happened(regina, ForecastModel.GEM, services.now).value()
        services.now += Duration.ofHours(1)
        val before = services.askedFor("datetime=2026-12-25")
        charts.happened(regina, ForecastModel.GEM, services.now).value()
        assertEquals(before, services.askedFor("datetime=2026-12-25"))
        assertEquals(2, services.askedFor("datetime=2026-12-28/2026-12-30"))
    }

    /** The reference: 7 and 30 days before 2026-12-27 at thermometer 4016566, computed from the recordings. */
    @Test
    fun theScoreOfReginaIsThatOfTheRecordings() = services.run {
        val scores = charts.scores(regina).value()
        fun check(score: Score, hours: Int, possible: Int, vararg expected: Pair<ForecastModel, Pair<Double, Double>>) {
            assertEquals(hours, score.hours)
            assertEquals(possible, score.possibleHours)
            for ((model, values) in expected) {
                val error = score.models.first { it.model == model }
                assertEquals("$model", values.first, error.meanAbsolute, 0.005)
                assertEquals("$model", values.second, error.meanDifference, 0.005)
            }
            assertEquals(setOf(ForecastModel.GEM, ForecastModel.GFS, ForecastModel.ECMWF), score.closest)
        }
        check(
            scores.week!!, 168, 168, ForecastModel.GEM to (2.02 to 0.995), ForecastModel.GFS to (2.29 to 1.492),
            ForecastModel.ECMWF to (2.21 to 1.247), ForecastModel.CMA_GFS to (3.59 to 2.776)
        )
        check(
            scores.month!!, 697, 720, ForecastModel.GEM to (1.74 to 0.388), ForecastModel.GFS to (1.89 to 0.515),
            ForecastModel.ECMWF to (1.66 to 0.557), ForecastModel.CMA_GFS to (2.60 to 0.494)
        )
        assertEquals(4, services.askedFor("previous-runs"))
        assertEquals(4, services.askedFor("past_days=30"))
    }

    @Test
    fun anEnsembleHasNoForecastOfTheDayBefore() = services.run {
        assertEquals(ChartPart.NotAvailable, charts.forecastBefore(regina, ForecastModel.GEFS).end())
        assertEquals(emptyList<String>(), services.asked.toList())
        assertEquals(ForecastModel.GFS, charts.model(regina, ForecastModel.GEFS).value().model)
        assertEquals(0, services.askedFor("ensemble"))
    }

    @Test
    fun theModelGivesSevenDaysBackAndSixteenFromToday() = services.run {
        val series = charts.model(regina, ForecastModel.GEM).value()
        assertEquals(date("2026-12-20"), series.days.first().date)
        assertEquals(date("2027-01-11"), series.days.last().date)
        assertEquals(23, series.days.size)
        assertEquals(-7.1, series.hours.first().temperature!!, 0.0)
        charts.model(regina, ForecastModel.GEM).value()
        assertEquals(1, services.askedFor("forecast_days=16"))
    }

    @Test
    fun aPartThatFailsLeavesTheOthersStanding() = services.run {
        services.broken["climate-"] = 500
        services.broken["previous-runs"] = 0
        // The airport answers without the climate station: FailingServicesTest
        assertTrue((charts.happened(regina, ForecastModel.GEM, services.now) as ChartPart.Loaded).isIncomplete)
        assertEquals(ChartPart.Failed, charts.forecastBefore(regina, ForecastModel.GEM).end())
        assertEquals(23, charts.model(regina, ForecastModel.GEM).value().days.size)
        services.broken.clear()
        assertEquals(185, charts.happened(regina, ForecastModel.GEM, services.now).value().hours.size)
    }

    /** The value, its age, and no request but the one that failed, twice. */
    @Test
    fun withoutANetworkAPartIsWhatWasStored() = services.run {
        val fresh = charts.model(regina, ForecastModel.GEM).value()
        val received = services.now
        services.now += Duration.ofHours(2)
        services.broken["http"] = 0
        assertEquals(ChartPart.Stored(fresh, received), charts.model(regina, ForecastModel.GEM).end())
        assertEquals("One more try", 3, services.askedFor("forecast_days=16"))
        assertEquals("Nothing was stored of it", ChartPart.Failed, charts.happened(regina, ForecastModel.GEM, services.now))
        // The normal range is not kept by days: it is asked for once and has failed
        assertEquals(ChartPart.Failed, charts.normalRange(regina).end())
        services.broken.clear()
        assertTrue(charts.model(regina, ForecastModel.GEM).end() is ChartPart.Loaded)
    }

    @Test
    fun recordsAreThoseOfTheAreaElseOfTheThirtyYears() = services.run {
        val day = date("2026-12-27")
        val official = charts.records(rosetown, listOf(day)).value()
        assertEquals(RecordSource.Area("Rosetown Area", "Rosetown"), official.source)
        assertEquals(RecordDay(7.7, 1999, -38.3, 1925), official.days.getValue(MonthDay.from(day)))
        charts.records(rosetown, listOf(day)).value()
        assertEquals(1, services.askedFor("ltce"))

        assertEquals(ChartPart.NotAvailable, charts.records(berlin, listOf(day)).end())
        charts.normalRange(berlin).value()
        val own = charts.records(berlin, listOf(day)).value()
        assertEquals(RecordSource.ThirtyYears(isMoved = false), own.source)
        val normal = charts.normalRange(berlin).value().days.getValue(MonthDay.from(day))
        assertEquals(RecordDay(normal.warmest, normal.warmestYear, normal.coldest, normal.coldestYear), own.days.getValue(MonthDay.from(day)))
        assertEquals(RangeBasis.Estimate, charts.normalRange(berlin).value().basis)
    }

    @Test
    fun aUsStationHasItsOwnRecords() = services.run {
        val day = date("2026-12-26")
        val records = charts.records(bismarck, listOf(day)).value()
        assertEquals("Bismarck Airport", (records.source as RecordSource.Station).name)
        val record = records.days.getValue(MonthDay.from(day))
        // 54 and -37 degrees Fahrenheit.
        assertEquals(12.222222, record.high!!, 1e-5)
        assertEquals(2005, record.highYear)
        assertEquals(-38.333333, record.low!!, 1e-5)
        assertEquals(1990, record.lowYear)
        charts.records(bismarck, listOf(day)).value()
        assertEquals(1, services.askedFor("smry"))
    }

    @Test
    fun theCacheScreenCountsTheFilesAndARemovedPlaceLosesThem() = services.run {
        initializeWorkManagerWithoutWidgetSync(app)
        val preferences = LocationPreferences(app)
        preferences.saveTabCount(2)
        preferences.saveTabLocation(0, LocationItem(name = "Regina", latitude = regina.latitude, longitude = regina.longitude))
        preferences.saveTabLocation(1, LocationItem(name = "Berlin", latitude = berlin.latitude, longitude = berlin.longitude))
        charts.happened(regina, ForecastModel.GEM, services.now).value()
        charts.happened(berlin, ForecastModel.GEM, services.now).value()
        fun listed() = CacheInspector.inspectAll(app).filter { it.key.startsWith("charts/") }
        // Regina's real-time readings, the hours and the days of its climate station, its airport for midnight, and Berlin's airport.
        assertEquals(5, listed().size)
        assertTrue(listed().all { it.sizeBytes > 0 && CacheInspector.readFullContent(app, it).length.toLong() == it.sizeBytes })
        assertNull(CacheInspector.inspectAll(app).firstOrNull { it.key == "charts" })

        preferences.saveTabLocation(1, LocationItem(name = "Ottawa", latitude = 45.42, longitude = -75.7))
        afterTabsChanged(app)
        assertEquals(4, listed().size)
    }
}
