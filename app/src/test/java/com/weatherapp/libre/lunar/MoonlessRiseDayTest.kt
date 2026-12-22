// Tests that every moonrise and moonset of a month is found once, and that a day without a moonrise stays without one.
package com.weatherapp.libre.lunar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MoonlessRiseDayTest {

    private companion object {
        /** Refraction at the horizon in the almanac definition of moonrise, 34' (U.S. Naval Observatory). */
        const val HORIZON_REFRACTION_DEGREES = 34.0 / 60.0
        const val ALTITUDE_TOLERANCE_DEGREES = 0.001
        const val SAMPLE_SECONDS = 60L
    }

    private val ottawa = Observer(45.4215, -75.6972, elevationMeters = 70.0)
    private val zone = ZoneId.of("America/Toronto")
    private val firstDate = LocalDate.of(2026, 1, 1)
    private val days = 31

    @Test
    fun ottawa_aDayWithoutMoonrise_liesBetweenTwoMoonrisesADayApart() {
        val risesByDate = (0 until days).associate { index ->
            val date = firstDate.plusDays(index.toLong())
            date to events(date).filter { it.type == MoonEventType.MOONRISE }
        }
        val moonless = risesByDate.filterValues { it.isEmpty() }.keys
        println("MOONRISE | Ottawa days without a moonrise in January 2026: $moonless")

        // The Moon rises about 50 minutes later every day, so each month has a day that it skips.
        assertTrue("A day without a moonrise", moonless.isNotEmpty())
        for (date in moonless) {
            val before = events(date.minusDays(1)).single { it.type == MoonEventType.MOONRISE }.instantUtc
            val after = events(date.plusDays(1)).single { it.type == MoonEventType.MOONRISE }.instantUtc
            assertTrue("$date: $before to $after", Duration.between(before, after).toMinutes() in 24 * 60L..26 * 60L)
            assertTrue("$date still has a moonset", events(date).any { it.type == MoonEventType.MOONSET })
        }
    }

    @Test
    fun ottawa_everyCrossingOfAMonthIsFound_atTheAlmanacAltitude() {
        for (index in 0 until days) {
            val date = firstDate.plusDays(index.toLong())
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant()
            val heights = generateSequence(start) { it.plusSeconds(SAMPLE_SECONDS) }
                .takeWhile { !it.isAfter(end) }
                .map { heightAboveThreshold(it) }
                .toList()
            val rises = heights.zipWithNext().count { (a, b) -> a < 0.0 && b >= 0.0 }
            val sets = heights.zipWithNext().count { (a, b) -> a >= 0.0 && b < 0.0 }

            val found = events(date)
            assertEquals("$date moonrises", rises, found.count { it.type == MoonEventType.MOONRISE })
            assertEquals("$date moonsets", sets, found.count { it.type == MoonEventType.MOONSET })
            for (event in found) {
                assertEquals("$date ${event.type}", 0.0, heightAboveThreshold(event.instantUtc), ALTITUDE_TOLERANCE_DEGREES)
            }
        }
    }

    private fun events(date: LocalDate) = MoonRiseSetCalculator.moonEventsForLocalDate(date, zone, ottawa)

    /** Degrees of the Moon's centre above the rise and set altitude, -(34' + semidiameter), without refraction. */
    private fun heightAboveThreshold(instant: Instant): Double {
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val moon = LunarPosition.compute(jdeTT)
        val altitude = TopocentricConverter.computeTopocentric(moon, ottawa, jdUtc, jdeTT).trueAltitudeDegrees
        return altitude + HORIZON_REFRACTION_DEGREES + moon.semidiameterDeg
    }
}
