// Tests how Environment Canada's real-time messages become hours: the three kinds of a message, absent values, and that they equal the climate station's.
package com.weatherapp.libre.charts

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SwobReadingsTest {

    private val end = Instant.parse("2026-12-29T03:30:00Z")
    private val halifax = ZoneId.of("America/Halifax")

    private fun messages(text: String) = SwobReadings.messages(JsonParser.parseString(text).asJsonObject)

    /** Of 20:00 there: the automatic message alone has precipitation, 0.8 mm, and both have 4.0 degrees and gusts of 48.2 km/h. */
    @Test
    fun halifaxTakesEachValueFromTheBestMessageThatHasIt() {
        val hours = SwobReadings.day(messages(fixture("swob_CYHZ.json")), LocalDate.of(2026, 12, 28), halifax, end).hours
        assertEquals("From 0:00 to 23:00", 24, hours.size)
        val evening = hours.first { it.time == Instant.parse("2026-12-29T00:00:00Z") }
        assertEquals(listOf(4.0, 0.8, 30.2, 48.2, 95.0), evening.run { listOf(temperature, precipitationMm, windKmh, gustKmh, windDirection) })
        // Only the machine reported at 06:00 UTC
        assertEquals(0.7, hours.first { it.time == Instant.parse("2026-12-28T06:00:00Z") }.temperature!!, 0.0)
        assertTrue(hours.none { it.isWholeDegrees })
    }

    /** Made up from the kinds in the recording, whose correction repeats the values of the message that it corrects. */
    @Test
    fun aCorrectionCountsBeforeAPersonAndAPersonBeforeTheMachine() {
        fun message(kind: String, time: String, values: String) = """{"properties":{"obs_date_tm":"2026-12-28T$time:00.000Z",$values,"url":"https://x/2026-12-28-1200-CYHZ-$kind-swob.xml"}}"""
        fun hour(vararg of: String) = SwobReadings.day(messages("""{"features":[${of.joinToString(",")}]}"""), LocalDate.of(2026, 12, 28), ZoneId.of("UTC"), end).hours.single()
        val auto = message("AUTO", "12:00", """"air_temp":1.0,"pcpn_amt_pst1hr":0.4,"avg_wnd_spd_10m_pst2mts":10.0""")
        val man = message("MAN", "12:00", """"air_temp":2.0,"avg_wnd_spd_10m_pst2mts":11.0""")
        val corrected = message("MAN-COR1", "12:00", """"air_temp":3.0,"avg_wnd_spd_10m_pst2mts":null""")
        val again = message("MAN-COR2", "12:00", """"air_temp":4.0""")
        assertEquals(listOf(3.0, 0.4, 11.0), hour(auto, corrected, man).run { listOf(temperature, precipitationMm, windKmh) })
        assertEquals(4.0, hour(corrected, again, man).temperature!!, 0.0)
        // The message on the hour before a nearer kind beside it; without one the nearest within 20 minutes
        assertEquals(1.0, hour(auto, message("MAN", "12:05", """"air_temp":9.0""")).temperature!!, 0.0)
        assertEquals(9.0, hour(message("MAN", "12:05", """"air_temp":9.0"""), message("MAN", "11:45", """"air_temp":8.0""")).temperature!!, 0.0)
        assertNull("Missing stays missing", hour(man).precipitationMm)
    }

    /** 160 hours, counted in the two recordings apart from the app. The service gives no precipitation of Regina at all: the property is absent. */
    @Test
    fun reginasHoursAreThoseOfItsClimateStation() {
        val zone = regina.zone
        val messages = messages(fixture("swob_CYQR.json"))
        val realTime = (20..26).flatMap { SwobReadings.day(messages, LocalDate.of(2026, 12, it), zone, recordedAt).hours }.associateBy { it.time }
        val climate = EcccCharts.hours(JsonParser.parseString(fixture("eccc_hourly_regina.json")).asJsonObject).values.flatMap { it.hours }.associateBy { it.time }
        val onTheHour = messages.map { it.time }.toSet()
        val both = realTime.keys.filter { it in onTheHour && climate[it]?.temperature != null }
        assertEquals(160, both.size)
        for (time in both) assertEquals("$time", climate.getValue(time).temperature!!, realTime.getValue(time).temperature!!, 0.0)
        assertTrue(realTime.values.all { it.precipitationMm == null && it.windKmh != null })
    }

    /** CXTO has an empty list: Toronto's hours are those of the island airport. */
    @Test
    fun anAirportWithoutMessagesIsPassedOver() {
        val services = FakeServices()
        services.now = end
        services.realTime["CYTZ"] = "CYTZ"
        val toronto = ChartPlace(43.6535, -79.3839, "CA", 91.0, ZoneId.of("America/Toronto"))
        val hours = services.run { services.repository(RuntimeEnvironment.getApplication()).pastHours(toronto).value() }
        assertEquals("CXTO first", 1, services.asked.count { "icao_stn_id-value=CXTO" in it && "/2026-12-29T" in it })
        assertTrue(hours.source!!.stationName, "Billy Bishop" in hours.source!!.stationName || "Island" in hours.source!!.stationName || "Toronto" in hours.source!!.stationName)
        assertEquals(4.4, hours.hours.first { it.time == Instant.parse("2026-12-28T05:00:00Z") }.temperature!!, 0.0)
        // The recording begins on the 28th: the airport service is asked for the 27th, which it does not have either
        assertEquals(setOf("CXTO", "CYTZ", "CYYZ"), services.asked.filter { "aviationweather" in it }.map { it.substringAfter("ids=").take(4) }.toSet())
    }

    /** A made-up count: the service had more messages than fit, so each day is asked for by itself. */
    @Test
    fun aCutAnswerIsAskedForDayByDay() {
        val services = FakeServices()
        services.instead = { url -> if ("swob" in url && services.askedFor("swob") == 1) """{"numberMatched":2000,"features":[]}""" else null }
        val hours = services.run { services.repository(RuntimeEnvironment.getApplication()).pastHours(regina).value() }
        assertEquals(3, services.askedFor("swob"))
        assertEquals(185, hours.hours.size)
    }
}
