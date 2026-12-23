// Tests that for a year every twilight and golden hour limit at sea level lies at its defined true altitude, and prints the day's times.
package com.weatherapp.libre.solar

import com.weatherapp.libre.lunar.Observer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TwilightYearTest {

    private companion object {
        /** Asked for by the prompt of gate R2.4 for a returned sunrise; the search of the twilights is the same one. */
        const val ALTITUDE_TOLERANCE_DEGREES = 0.001
        const val DAYS_IN_2026 = 365
    }

    @Test
    fun ottawa_everyTwilightLimitIsAtItsTrueAltitude() {
        checkYear("ottawa", Observer(45.4215, -75.6972), ZoneId.of("America/Toronto"))
    }

    @Test
    fun reykjavik_everyTwilightLimitIsAtItsTrueAltitude() {
        checkYear("reykjavik", Observer(64.1466, -21.9426), ZoneId.of("Atlantic/Reykjavik"))
    }

    @Test
    fun ottawa_goldenHourEndsAndStartsAtTrueAltitudeSix() {
        val ottawa = Observer(45.4215, -75.6972)
        for (dayIndex in 0 until DAYS_IN_2026) {
            val date = LocalDate.of(2026, 1, 1).plusDays(dayIndex.toLong())
            val day = SolarRiseSetSolver.solve(date, ZoneId.of("America/Toronto"), ottawa)
            // At Ottawa the Sun climbs past 6 degrees on every day of the year, so a missing golden hour is a failure too.
            val morningEnd = day.morningGoldenHour!!.endInstantUtc
            val eveningStart = day.eveningGoldenHour!!.startInstantUtc
            assertEquals("$date morning end", 6.0, trueAltitude(morningEnd, ottawa), ALTITUDE_TOLERANCE_DEGREES)
            assertEquals("$date evening start", 6.0, trueAltitude(eveningStart, ottawa), ALTITUDE_TOLERANCE_DEGREES)
        }
    }

    private fun checkYear(city: String, observer: Observer, zone: ZoneId) {
        var checked = 0
        val dates = (0 until DAYS_IN_2026).map { LocalDate.of(2026, 1, 1).plusDays(it.toLong()) }
        repeat(3) { round ->
            val startNanos = System.nanoTime()
            dates.forEach { SolarRiseSetSolver.solve(it, zone, observer) }
            println("TIMING | $city year, round ${round + 1} | ${(System.nanoTime() - startNanos) / 1_000_000} ms")
        }
        for (date in dates) {
            val day = SolarRiseSetSolver.solve(date, zone, observer)
            println("SUN | $city $date sunrise | ${day.sunrise?.instantUtc?.toEpochMilli()}")
            println("SUN | $city $date sunset | ${day.sunset?.instantUtc?.toEpochMilli()}")
            println("GOLDENHOUR | $city $date morning end | ${day.morningGoldenHour?.endInstantUtc?.toEpochMilli()}")
            println("GOLDENHOUR | $city $date evening start | ${day.eveningGoldenHour?.startInstantUtc?.toEpochMilli()}")
            // Only the limits that belong to the twilight itself: its other end can be sunrise or sunset.
            val limits = listOf(
                Triple("astronomical dawn", day.morningAstronomicalTwilight?.startInstantUtc, -18.0),
                Triple("nautical dawn", day.morningNauticalTwilight?.startInstantUtc, -12.0),
                Triple("civil dawn", day.morningCivilTwilight?.startInstantUtc, -6.0),
                Triple("civil dusk", day.eveningCivilTwilight?.endInstantUtc, -6.0),
                Triple("nautical dusk", day.eveningNauticalTwilight?.endInstantUtc, -12.0),
                Triple("astronomical dusk", day.eveningAstronomicalTwilight?.endInstantUtc, -18.0)
            )
            for ((name, instant, altitude) in limits) {
                println("TWILIGHT | $city $date $name | ${instant?.toEpochMilli()}")
                if (instant == null) continue
                assertEquals("$city $date $name", altitude, trueAltitude(instant, observer), ALTITUDE_TOLERANCE_DEGREES)
                checked++
            }
        }
        // Both cities have civil twilight on most days of the year; an empty comparison must not pass.
        assertTrue("Only $checked limits checked for $city", checked > DAYS_IN_2026)
    }

    private fun trueAltitude(instant: Instant, observer: Observer): Double =
        SolarPositionEngine.computeTopocentric(instant, observer).trueAltitudeDegrees
}
