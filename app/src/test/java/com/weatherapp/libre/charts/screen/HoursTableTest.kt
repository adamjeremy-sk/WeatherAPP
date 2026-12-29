// Tests that the hours of the chart are joined by time, what stands for an hour that nobody measured, and where the forecast begins.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.PastHours
import com.weatherapp.libre.charts.end
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.libre.charts.ModelSeries
import com.weatherapp.libre.charts.PastSource
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.lhasa
import com.weatherapp.libre.charts.recordedAt
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.charts.value
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HoursTableTest {

    private fun recorded(place: ChartPlace): HoursTable = FakeServices().let { services ->
        services.run {
            val charts = services.repository(RuntimeEnvironment.getApplication())
            val model = ForecastModel.GEM
            HoursTable.of(place, recordedAt, charts.pastHours(place).end(), charts.forecastBefore(place, model).value(), charts.model(place, model).value())
        }
    }

    private fun HoursTable.at(time: String): ChartHour = LocalDateTime.parse(time).atZone(place.zone).toInstant().let { moment -> hours.first { it.time == moment } }

    /** The values are those of the sketch that Adam saw (docs/milestones/R7.9-sketch.html), which were read from the same recordings. */
    @Test
    fun yesterdayInReginaIsThatOfTheSketch() {
        val table = recorded(regina)
        val lowest = table.at("2026-12-26T09:00")
        assertEquals(-16.3, lowest.happened!!.temperature!!, 0.0)
        assertEquals(-12.2, lowest.before!!.temperature!!, 0.0)
        val highest = table.at("2026-12-26T15:00")
        assertEquals(-7.4, highest.happened!!.temperature!!, 0.0)
        assertEquals(-2.4, highest.before!!.temperature!!, 0.0)
        assertEquals(5.0, highest.happened!!.windKmh!!, 0.0)
        assertEquals(11.2, highest.before!!.windKmh!!, 0.0)
        assertNull(highest.forecast)
        val tomorrow = table.at("2026-12-28T15:00")
        assertEquals(-5.0, tomorrow.forecast!!.temperature!!, 0.0)
        assertNull(tomorrow.happened)
        assertNull(tomorrow.before)
    }

    @Test
    fun itBeginsTwoDaysBackAndEndsWithTheForecast() {
        val table = recorded(regina)
        assertEquals(LocalDateTime.parse("2026-12-25T00:00").atZone(regina.zone).toInstant(), table.start)
        // The recording ends with January 11: 18 days in all
        assertEquals(18 * 24, table.hours.size)
        assertEquals(19, table.dayStarts.size)
        assertEquals(48f + 16 + 1 / 60f, table.positionOf(table.now), 1e-3f)
        // The last reading is that of 16:00
        assertEquals(16, table.hours.last { it.happened != null }.time.atZone(regina.zone).hour)
        assertEquals(17, table.hours.first { it.forecast != null }.time.atZone(regina.zone).hour)
    }

    @Test
    fun rainThatTheStationDoesNotMeasureIsTheModels() {
        val hour = recorded(regina).at("2026-12-26T15:00")
        assertNull(hour.measuredPrecipitation)
        assertEquals(0.0, hour.modelPrecipitation!!, 0.0)
        val toCome = recorded(regina).at("2026-12-28T15:00")
        assertNull("What is to come is the forecast", toCome.modelPrecipitation)
    }

    @Test
    fun withoutAThermometerNothingCountsAsMeasured() {
        val hour = recorded(lhasa).hours.last { it.happened != null }
        assertEquals(false, hour.isMeasured)
        assertNull(hour.measuredPrecipitation)
        assertTrue(hour.modelPrecipitation != null)
    }

    /** October 25 has 25 hours in Berlin, and March 29 has 23. */
    @Test
    fun aDayOfTheClockChangeIsAsLongAsItIs() {
        fun lengths(now: String) = HoursTable.of(berlin, Instant.parse(now), null, null, null).dayStarts.zipWithNext { a, b -> b.second - a.second }
        assertEquals(listOf(24f, 24f, 25f), lengths("2026-10-25T12:00:00Z"))
        assertEquals(listOf(24f, 24f, 23f), lengths("2026-03-29T12:00:00Z"))
        assertEquals(listOf(24f, 25f, 24f), lengths("2026-10-26T12:00:00Z"))
    }

    /** An airport that fell silent yesterday: the hours since then are not known, and not the model's. */
    @Test
    fun hoursWithoutReadingsStayAGap() {
        val now = recordedAt.truncatedTo(ChronoUnit.HOURS)
        fun hours(from: Long, to: Long) = (from..to).map { HourValues(now.plus(it, ChronoUnit.HOURS), temperature = 1.0) }
        val happened = ChartPart.Loaded(PastHours(PastSource.Thermometer("X", 1.0), hours(-40, -20)))
        val table = HoursTable.of(regina, now, happened, null, ModelSeries(ForecastModel.GEM, hours(-60, 40), emptyList()))
        fun value(hour: Long) = table.hours.first { it.time == now.plus(hour, ChronoUnit.HOURS) }.value(Measure.TEMPERATURE)
        assertEquals(1.0, value(-20)!!, 0.0)
        assertNull(value(-19))
        assertNull(value(-3))
        assertEquals("Readings are up to three hours late", 1.0, value(-2)!!, 0.0)
        assertEquals(1.0, value(1)!!, 0.0)
    }
}
