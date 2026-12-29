// Tests how the answers of the weather services become hours and days, days of 23 and 25 hours included.
package com.weatherapp.libre.charts

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ChartsReadingsTest {

    private fun json(text: String) = JsonParser.parseString(text).asJsonObject
    private val chicago = ZoneId.of("America/Chicago")

    private fun readings(airport: String) =
        AirportReadings.readings(JsonParser.parseString(fixture("metar_$airport.json.gz")).asJsonArray)

    private fun day(airport: String, date: String, zone: String) =
        AirportReadings.day(readings(airport), LocalDate.parse(date), ZoneId.of(zone), recordedAt)

    @Test
    fun eachHourTakesTheNearestReading() {
        val hours = day("KBIS", "2026-12-26", "America/Chicago").hours
        assertEquals(24, hours.size)
        assertEquals(Instant.parse("2026-12-26T06:00:00Z"), hours.first().time)
        assertEquals(-9.4, hours.first().temperature!!, 0.0)
        assertEquals(160.0, hours.first().windDirection!!, 0.0)
        // 3 knots.
        assertEquals(5.556, hours.first().windKmh!!, 1e-9)
        assertEquals(6.1, hours.maxOf { it.temperature!! }, 0.0)
        // Tenths in the United States, whole degrees elsewhere.
        assertTrue(hours.none { it.isWholeDegrees })
        assertTrue(day("CYQR", "2026-12-26", "America/Regina").hours.all { it.isWholeDegrees })
    }

    @Test
    fun todayReachesToTheLastFullHour() {
        val hours = day("CYQR", "2026-12-27", "America/Regina").hours
        assertEquals(17, hours.size)
        assertEquals(Instant.parse("2026-12-27T22:00:00Z"), hours.last().time)
        assertEquals(-1.0, hours.last().temperature!!, 0.0)
    }

    @Test
    fun aVariableWindHasNoDirectionAndAVisibilityOfTenPlusDoesNoHarm() {
        val variable = readings("EDDB").first { it.time == Instant.parse("2026-12-25T06:20:00Z") }
        assertNull(variable.windDirection)
        assertEquals(2 * 1.852, variable.wind!!, 1e-9)
        assertNull(variable.gust)
        // Every report of Bismarck's newest hour says "10+".
        assertEquals(1.1, readings("KBIS").first().temperature!!, 0.0)
    }

    @Test
    fun rainIsKnownOnlyWhereItIsReportedAndATraceIsNone() {
        val newest = readings("KBIS").first { it.time == Instant.parse("2026-12-27T22:52:00Z") }
        assertEquals(0.0, newest.precipitation!!, 0.0)
        assertTrue(readings("EDDB").all { it.precipitation == null })
    }

    /** Sydney's answer was cut at 400 readings: eight days were asked for and five came. */
    @Test
    fun aCutAnswerHasNothingOfTheOldestDays() {
        assertEquals(AirportReadings.MOST_IN_AN_ANSWER, readings("YSSY").size)
        assertEquals(0, day("YSSY", "2026-12-20", "Australia/Sydney").hours.size)
        assertEquals(24, day("YSSY", "2026-12-26", "Australia/Sydney").hours.size)
    }

    @Test
    fun ofTwoReadingsAsNearTheRoutineOneCounts() {
        fun report(type: String, time: String, value: Int) =
            """{"obsTime":${Instant.parse(time).epochSecond},"metarType":"$type","temp":$value}"""
        val answer = "[${report("SPECI", "2026-01-01T11:50:00Z", 1)},${report("METAR", "2026-01-01T12:10:00Z", 2)}]"
        val hours = AirportReadings.day(
            AirportReadings.readings(JsonParser.parseString(answer).asJsonArray),
            LocalDate.parse("2026-01-01"), ZoneId.of("UTC"), recordedAt
        ).hours
        assertEquals(2.0, hours.single().temperature!!, 0.0)
    }

    @Test
    fun aDayFromHoursNeeds20OfThem() {
        val date = LocalDate.parse("2026-12-26")
        val hours = day("EDDB", "2026-12-26", "Europe/Berlin").hours
        assertNull(AirportReadings.fromHours(date, hours.take(19)))
        assertEquals(hours.take(20).maxOf { it.temperature!! }, AirportReadings.fromHours(date, hours.take(20))!!.temperatureMax!!, 0.0)
        val whole = AirportReadings.fromHours(date, hours)!!
        assertEquals(10.0, whole.temperatureMax!!, 0.0)
        assertEquals(6.0, whole.temperatureMin!!, 0.0)
        assertTrue(whole.isWholeDegrees)
    }

    /** Made up, because the recordings are of December: a reading at every full hour from a day before to a day after. */
    private fun everyHour(date: LocalDate): String {
        val start = date.minusDays(1).atStartOfDay(chicago).toInstant()
        return (0 until 72).joinToString(",", "[", "]") {
            "{\"obsTime\":${(start + Duration.ofHours(it.toLong())).epochSecond},\"temp\":$it}"
        }
    }

    @Test
    fun theDaysOfTheClockChangeHave23And25Hours() {
        for ((date, hours) in listOf("2026-03-08" to 23, "2026-11-01" to 25, "2026-12-25" to 24)) {
            val answer = JsonParser.parseString(everyHour(LocalDate.parse(date))).asJsonArray
            val day = AirportReadings.day(AirportReadings.readings(answer), LocalDate.parse(date), chicago, recordedAt)
            assertEquals(date, hours, day.hours.size)
            assertEquals(date, hours, day.hours.map { it.time }.toSet().size)
            assertEquals(date, 24.0 + hours - 1, day.hours.last().temperature!!, 0.0)
        }
    }

    @Test
    fun theHoursOfAModelAreJoinedByTheDateAtThePlace() {
        // The service writes all times of an answer with one offset, also across the clock change.
        val start = Instant.parse("2026-03-07T06:00:00Z")
        val times = (0 until 72).map { (start + Duration.ofHours(it.toLong())).minus(Duration.ofHours(6)).toString().take(16) }
        val answer = """{"utc_offset_seconds":-21600,"hourly":{"time":[${times.joinToString(",") { "\"$it\"" }}],
            "temperature_2m_previous_day1":[${times.indices.joinToString(",")}]}}"""
        val days = OpenMeteoCharts.previous(json(answer), chicago)
        assertEquals(23, days.getValue(LocalDate.parse("2026-03-08")).hours.size)
    }

    @Test
    fun whatTheStationDidNotMeasureStaysUnknown() {
        val hours = EcccCharts.hours(json(fixture("eccc_hourly_regina.json")))
        val book = EcccCharts.days(json(fixture("eccc_daily_regina.json")))
        val days = (hours.keys + book.keys).associateWith { DayReadings(hours[it]?.hours.orEmpty(), book[it]) }
        val day = days.getValue(LocalDate.parse("2026-12-20"))
        assertEquals(24, day.hours.size)
        assertEquals(Instant.parse("2026-12-20T06:00:00Z"), day.hours.first().time)
        assertEquals(-9.1, day.hours.first().temperature!!, 0.0)
        assertEquals(14.0, day.hours.first().windKmh!!, 0.0)
        assertEquals(-1.8, day.day!!.temperatureMax!!, 0.0)
        assertEquals(-14.9, day.day!!.temperatureMin!!, 0.0)
        for (each in days.values) {
            assertEquals(emptyList<Double>(), each.hours.mapNotNull { it.precipitationMm })
            assertNull(each.day?.precipitationMm)
        }
        // A row without any value is no day.
        assertNull(days[LocalDate.parse("2026-12-27")])
    }
}
