// Tests that the hourly rows stand at the hours of the place, from recorded answers of the service and on the screen (audit M1).
package com.weatherapp.libre

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class HourlyTimesTest {

    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
    }

    @After
    fun tearDown() = TimeZone.setDefault(savedZone)

    private fun recorded(name: String): String =
        javaClass.getResourceAsStream("/openmeteo/$name.json")!!.bufferedReader().use { it.readText() }

    private fun parse(json: String): WeatherResponse = Gson().fromJson(json, WeatherResponse::class.java)

    private fun without(json: String, vararg names: String): String =
        JsonParser.parseString(json).asJsonObject.apply { names.forEach { remove(it) } }.toString()

    private fun rows(response: WeatherResponse, now: Instant): List<HourlyListItem.HourRow> =
        HourlyMapper.build36HourList(HourlyMapper.mapHourly(response), now, ZoneId.of(response.timezone ?: "UTC"))
            .filterIsInstance<HourlyListItem.HourRow>()

    /** docs/sources/open-meteo-2026-12-16: fetched 02:18:43 UTC, 21:18 in Toronto; each file's own value for "2026-12-15T21:00". */
    private val fetched = Instant.parse("2026-12-16T02:18:43Z")

    @Test
    fun nowInTorontoIsTheRowOfNineInTheEvening() {
        val values = mapOf("GEM" to 0.2, "ECMWF" to 1.1, "GEFS" to 0.3, "CMA_GFS" to -3.1)
        for ((name, temperature) in values) {
            val first = rows(parse(recorded(name)), fetched).first()
            assertEquals(name, Instant.parse("2026-12-16T02:00:00Z"), first.forecast.time)
            assertEquals(name, temperature, first.forecast.temperature!!, 0.0001)
            assertTrue(name, first.isCurrentHour)
        }
    }

    /** 14:10 UTC is 19:40 in India: the row of 19:00, which began at 13:30 UTC. */
    @Test
    fun nowInIndiaIsTheRowOfTheRunningHour() {
        val response = parse(forecastJson(ZoneId.of("Asia/Kolkata"), Instant.parse("2026-12-16T02:00:00Z"), 1.0))
        val shown = rows(response, Instant.parse("2026-12-16T14:10:00Z"))
        assertEquals(Instant.parse("2026-12-16T13:30:00Z"), shown.first().forecast.time)
        assertEquals(19.0, shown.first().forecast.temperature!!, 0.0001)
        assertTrue(shown.first().isCurrentHour)
        assertEquals(1, shown.count { it.isCurrentHour })
        assertEquals(36, shown.size)

        // The hour changes at half past in UTC.
        assertEquals(19.0, rows(response, Instant.parse("2026-12-16T14:29:59Z")).first().forecast.temperature!!, 0.0001)
        assertEquals(20.0, rows(response, Instant.parse("2026-12-16T14:30:00Z")).first().forecast.temperature!!, 0.0001)
    }

    /** 03:20 UTC is 23:50 in St. John's (-03:30). */
    @Test
    fun nowInNewfoundlandIsTheRowOfTheRunningHour() {
        val response = parse(forecastJson(ZoneId.of("America/St_Johns"), Instant.parse("2026-12-15T20:00:00Z"), 1.0))
        assertEquals(23.0, rows(response, Instant.parse("2026-12-16T03:20:00Z")).first().forecast.temperature!!, 0.0001)
    }

    @Test
    fun aFileWithoutTheOffsetIsReadByItsZone() {
        val first = rows(parse(without(recorded("GEM"), "utc_offset_seconds")), fetched).first()
        assertEquals(0.2, first.forecast.temperature!!, 0.0001)
    }

    /** The phone is in Tokyo (+09:00): 21:00 there is 12:00 UTC. */
    @Test
    fun aFileWithoutOffsetAndZoneIsReadByThePhonesZone() {
        val response = parse(without(recorded("GEM"), "utc_offset_seconds", "timezone"))
        val first = rows(response, Instant.parse("2026-12-15T12:30:00Z")).first()
        assertEquals(0.2, first.forecast.temperature!!, 0.0001)
    }

    /**
     * One offset, that of the request, holds for the whole answer (Open-Meteo's documentation, `timeformat`), also when
     * the clocks of the place change within it: in Toronto on 2026-11-01 at 06:00 UTC, from 02:00 back to 01:00. The
     * service's hour "2026-11-01T03:00", with -04:00, is 07:00 UTC, which the clocks there then show as 02:00.
     */
    @Test
    fun theOffsetOfTheAnswerHoldsAcrossTheEndOfSummerTime() {
        val toronto = ZoneId.of("America/Toronto")
        val response = parse(forecastJson(toronto, Instant.parse("2026-10-31T16:00:00Z"), 1.0))
        val shown = rows(response, Instant.parse("2026-10-31T16:10:00Z"))
        val times = shown.map { it.forecast.time }
        assertEquals(List(36) { Instant.parse("2026-10-31T16:00:00Z").plus(it.toLong(), ChronoUnit.HOURS) }, times)

        val clocks = shown.associate { it.forecast.time.toString() to it.forecast.time.atZone(toronto).toLocalTime().toString() }
        assertEquals("01:00", clocks["2026-11-01T05:00:00Z"])
        assertEquals("01:00", clocks["2026-11-01T06:00:00Z"])
        assertEquals("02:00", clocks["2026-11-01T07:00:00Z"])
        val afterTheChange = shown.single { it.forecast.time == Instant.parse("2026-11-01T07:00:00Z") }
        assertEquals("The value of the service's hour 03:00", 3.0, afterTheChange.forecast.temperature!!, 0.0001)
    }

    @Test
    fun withoutARowOfTheRunningHourNoRowIsNow() {
        val response = parse(forecastJson(ZoneId.of("America/Toronto"), Instant.parse("2026-12-16T12:00:00Z"), 1.0))
        val early = rows(response, Instant.parse("2026-12-15T12:00:00Z"))
        assertEquals(0.0, early.first().forecast.temperature!!, 0.0001)
        assertEquals(0, early.count { it.isCurrentHour })
        assertEquals(0, rows(response, Instant.parse("2027-01-15T12:00:00Z")).size)
    }

    /** On the real screen; the temperature of a stored hour is that hour of the day. */
    @Test
    fun theHourlyPageBeginsWithTheRunningHourOfThePlace() {
        for ((zone, withOffset) in listOf("Asia/Kolkata" to true, "America/Vancouver" to true, "Asia/Kolkata" to false)) {
            val screen = MainScreenHarness()
            try {
                screen.preferences.storeForecast(edmonton, ZoneId.of(zone), minutesAgo(0), 5.5, withOffset)
                val before = Instant.now().atZone(ZoneId.of(zone)).hour
                screen.open()
                val row = screen.rowsOf(R.id.rvInlineHourly).first { "Now" in it }
                val after = Instant.now().atZone(ZoneId.of(zone)).hour
                assertTrue("$zone at $before h: $row", "$before°C" in row || "$after°C" in row)
            } finally {
                screen.close()
            }
        }
    }
}
