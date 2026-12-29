// Tests the finished days of a month: whose they are, which months there are, and that a finished one is asked for once.
package com.weatherapp.libre.charts

import android.app.Application
import com.weatherapp.libre.ForecastModel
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
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MonthTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val services = FakeServices()
    private val charts = services.repository(app)

    private val december = YearMonth.of(2026, 12)
    private val november = YearMonth.of(2026, 11)

    private fun date(text: String) = LocalDate.parse(text)

    private suspend fun month(place: ChartPlace, month: YearMonth, model: ForecastModel = ForecastModel.GEM) =
        charts.month(place, month, model).end()

    @Test
    fun aCanadianMonthIsItsClimateStationsFinishedDays() = services.run {
        val values = month(regina, december).value()
        assertEquals("Regina International", (values.source as PastSource.Thermometer).stationName)
        // The 1st to yesterday.
        assertEquals((1..26).map(december::atDay), values.days.map { it.date })
        assertEquals(6.2, values.days.first().temperatureMax!!, 0.0)
        assertEquals(-16.8, values.days.last().temperatureMin!!, 0.0)
        assertEquals(1, services.askedFor("climate-daily"))
        assertEquals(1, services.asked.size)
    }

    @Test
    fun aUsMonthIsTheClimateCentersDays() = services.run {
        val values = month(bismarck, november).value()
        assertEquals("Bismarck Airport", (values.source as PastSource.Thermometer).stationName)
        assertEquals(30, values.days.size)
        // 64 and 51 degrees Fahrenheit.
        assertEquals(17.777778, values.days.first().temperatureMax!!, 1e-5)
        assertEquals(10.555556, values.days.first().temperatureMin!!, 1e-5)
        assertEquals(1, services.asked.size)
    }

    @Test
    fun elsewhereTheMonthIsTheModelsPastDays() = services.run {
        val values = month(berlin, december, ForecastModel.ECMWF).value()
        assertEquals(PastSource.ModelAnalysis(ForecastModel.ECMWF), values.source)
        // The recording starts on the 20th; today is not a finished day.
        assertEquals((20..26).map(december::atDay), values.days.map { it.date })
        assertEquals(1, services.askedFor("past_days=26&forecast_days=1&models=ecmwf_ifs025"))
        assertEquals(1, services.asked.size)
    }

    @Test
    fun aFinishedMonthIsAskedForOnceAlsoMuchLater() = services.run {
        val first = month(bismarck, november).value()
        services.now += Duration.ofDays(120)
        assertEquals(first, month(bismarck, november).value())
        assertEquals(1, services.asked.size)
    }

    @Test
    fun theRunningMonthIsAskedAgainAfterAnHourForItsYoungDaysOnly() = services.run {
        month(regina, december).value()
        month(regina, december).value()
        assertEquals(1, services.askedFor("climate-daily"))
        services.now += Duration.ofHours(1)
        month(regina, december).value()
        // The 25th and 26th were not two days over when asked; a day more for the edge of the last one.
        assertEquals(1, services.askedFor("datetime=2026-12-25/2026-12-27"))
        assertEquals(2, services.askedFor("climate-daily"))
    }

    @Test
    fun onTheFirstOfAMonthThereIsNoDayYetAndNothingIsAsked() = services.run {
        services.now = recordedAt + Duration.ofDays(5)
        val values = month(regina, YearMonth.of(2027, 1)).value()
        assertEquals(emptyList<DayValues>(), values.days)
        assertNull(values.source)
        assertTrue(services.asked.isEmpty())
    }

    @Test
    fun thereAreTheRunningMonthAndTheTwelveBefore() = services.run {
        assertEquals(ChartPart.NotAvailable, month(bismarck, YearMonth.of(2027, 1)))
        assertEquals(ChartPart.NotAvailable, month(bismarck, YearMonth.of(2025, 11)))
        assertEquals(31, month(bismarck, YearMonth.of(2025, 12)).value().days.size)
    }

    @Test
    fun theModelsDaysGoBack92Days() = services.run {
        // 2026-12-27 less 92 days is 2026-09-26.
        assertEquals(ChartPart.NotAvailable, month(berlin, YearMonth.of(2026, 8)))
        assertTrue(services.asked.isEmpty())
        month(berlin, YearMonth.of(2026, 9)).value()
        assertEquals(1, services.askedFor("past_days=92&"))
    }

    @Test
    fun withoutAStationsDaysACanadianMonthIsTheModels() = services.run {
        val toronto = ChartPlace(43.6535, -79.3839, "CA", 91.0, regina.zone)
        val values = month(toronto, december, ForecastModel.GEFS).value()
        assertEquals(PastSource.ModelAnalysis(ForecastModel.GFS), values.source)
        assertEquals(3, services.askedFor("climate-daily"))
    }

    @Test
    fun aFailureLeavesNothingBehindAndTheNextCallAsksAgain() = services.run {
        services.broken["climate-daily"] = 500
        assertEquals(ChartPart.Failed, month(regina, december))
        services.broken.clear()
        assertEquals(date("2026-12-26"), month(regina, december).value().days.last().date)
        // Twice, a second try included, then once
        assertEquals(3, services.askedFor("climate-daily"))
    }
}
