// Finds the moments of a date at which the Moon crosses the meridian of a place: its transit (upper) and nadir (lower).
package com.weatherapp.libre.almanac

import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.LunarPosition
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.lunar.TopocentricConverter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The transit (hour angle 0) and the nadir (hour angle 12 h) of one date. The Moon needs about 24 h 50 min from one
 * transit to the next, so about once a month a date has none: then the value is null.
 *
 * The hour angle decides, not the altitude: the Moon also moves north or south, so its highest point can be minutes away
 * from its transit.
 */
data class MoonTransits(val transit: Instant?, val nadir: Instant?) {

    companion object {
        private const val TRANSIT_DEGREES = 0.0
        private const val NADIR_DEGREES = 180.0

        /** The hour angle grows by about 14.5 degrees in it, so no crossing can hide between two samples. */
        private val STEP: Duration = Duration.ofHours(1)

        /** Like a phase, a crossing belongs to the date of the minute it is shown with: one at 23:59:40 is 00:00 of the next. */
        fun ofDate(date: LocalDate, zoneId: ZoneId, observer: Observer): MoonTransits {
            val start = MoonPhaseDisplayTime.firstShownFrom(date.atStartOfDay(zoneId).toInstant())
            val end = MoonPhaseDisplayTime.firstShownFrom(date.plusDays(1).atStartOfDay(zoneId).toInstant())
            return MoonTransits(firstCrossing(start, end, observer, TRANSIT_DEGREES), firstCrossing(start, end, observer, NADIR_DEGREES))
        }

        /** The first moment from [start] on and before [end] at which the hour angle is [target]. */
        private fun firstCrossing(start: Instant, end: Instant, observer: Observer, target: Double): Instant? {
            var before = start
            var pastBefore = degreesPast(target, before, observer)
            while (before.isBefore(end)) {
                val after = minOf(before.plus(STEP), end)
                val pastAfter = degreesPast(target, after, observer)
                // Below zero again after +180 is the opposite side of the sky, not a crossing.
                if (pastBefore <= 0.0 && pastAfter > 0.0) return refine(before, after, observer, target)
                before = after
                pastBefore = pastAfter
            }
            return null
        }

        /** Halves the span around a crossing until it is shorter than a second. */
        private fun refine(from: Instant, to: Instant, observer: Observer, target: Double): Instant {
            var before = from
            var after = to
            while (Duration.between(before, after) > Duration.ofSeconds(1)) {
                val middle = before.plus(Duration.between(before, after).dividedBy(2))
                if (degreesPast(target, middle, observer) <= 0.0) before = middle else after = middle
            }
            return before
        }

        /** How far the Moon's hour angle is past [target], from -180 to 180 degrees; it grows with time. */
        private fun degreesPast(target: Double, instant: Instant, observer: Observer): Double {
            val jdUtc = AstroTime.instantToJdUtc(instant)
            val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
            val hourAngle = TopocentricConverter.computeTopocentric(LunarPosition.compute(jdeTT), observer, jdUtc, jdeTT).hourAngleDeg
            return (hourAngle - target + 540.0) % 360.0 - 180.0
        }
    }
}
