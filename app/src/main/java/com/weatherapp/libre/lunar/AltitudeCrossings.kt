// Finds when an altitude that changes with time crosses a target altitude, for the Sun and the Moon alike.
package com.weatherapp.libre.lunar

import java.time.Instant
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Samples [altitudeAt] from [start] to [end], once for all targets; [of] then finds the crossings of one target. Between
 * two samples the altitude may turn once at most. A crossing at the very first or last sample is not found, because only
 * one side of it is seen: search a little more than the time you need. Two crossings inside the first or last interval
 * can be missed too, because a turning point is looked for only around a sample that has a neighbour on each side.
 */
class AltitudeCrossings(
    start: Instant,
    end: Instant,
    stepSeconds: Long,
    private val altitudeAt: (Instant) -> Double,
) {
    data class Crossing(val instantUtc: Instant, val isRising: Boolean)

    /** A time in seconds since 1970 and an altitude in degrees; in [of], degrees above the target. */
    private class Point(val seconds: Double, val altitude: Double)

    private companion object {
        const val TOLERANCE_SECONDS = 0.5
        const val GOLDEN_RATIO = 0.6180339887498949
    }

    private val samples: List<Point> = (0L..(end.epochSecond - start.epochSecond) step stepSeconds).map {
        val instant = start.plusSeconds(it)
        Point(instant.epochSecond + instant.nano / 1e9, altitudeAt(instant))
    }

    /** The crossings in order of time. An altitude that only touches the target does not cross it. */
    fun of(targetAltitude: Double): List<Crossing> {
        val points = samples.map { Point(it.seconds, it.altitude - targetAltitude) }
        val turningPoints = turningPointsAcross(points, targetAltitude)
        val allPoints = if (turningPoints.isEmpty()) points else (points + turningPoints).sortedBy { it.seconds }

        // A point exactly on the target is on neither side; its neighbours tell whether the altitude crosses there
        return allPoints.filter { it.altitude != 0.0 }.zipWithNext()
            .filter { (before, after) -> (before.altitude < 0.0) != (after.altitude < 0.0) }
            .map { (before, after) -> Crossing(refineCrossing(before, after, targetAltitude), isRising = before.altitude < 0.0) }
    }

    /**
     * Near the polar night and the midnight sun the altitude can cross the target and come back between two samples, and
     * both crossings would be lost. So where the middle one of three samples is nearest to the target, the turning point
     * beside it is refined, and returned when it lies on the other side.
     */
    private fun turningPointsAcross(points: List<Point>, targetAltitude: Double): List<Point> =
        (1 until points.size - 1).mapNotNull { index ->
            val before = points[index - 1]
            val middle = points[index]
            val after = points[index + 1]
            val isHillBelow = middle.altitude <= 0.0 && middle.altitude >= before.altitude && middle.altitude > after.altitude
            val isValleyAbove = middle.altitude >= 0.0 && middle.altitude <= before.altitude && middle.altitude < after.altitude
            if (!isHillBelow && !isValleyAbove) return@mapNotNull null

            // A smooth turning point is no further from the middle sample than the lower (or higher) of its neighbours is
            val reach = max(abs(middle.altitude - before.altitude), abs(middle.altitude - after.altitude))
            if (abs(middle.altitude) > reach) return@mapNotNull null

            val turningPoint = refineTurningPoint(before, after, targetAltitude, isHill = isHillBelow)
            turningPoint.takeIf { if (isHillBelow) it.altitude > 0.0 else it.altitude < 0.0 }
        }

    private fun instantAt(seconds: Double): Instant {
        val wholeSeconds = floor(seconds).toLong()
        return Instant.ofEpochSecond(wholeSeconds, ((seconds - wholeSeconds) * 1e9).roundToLong())
    }

    private fun pointAt(seconds: Double, targetAltitude: Double) = Point(seconds, altitudeAt(instantAt(seconds)) - targetAltitude)

    /** The highest point of a hill, or the lowest one of a valley, by golden section search. */
    private fun refineTurningPoint(before: Point, after: Point, targetAltitude: Double, isHill: Boolean): Point {
        var a = before.seconds
        var b = after.seconds
        var left = pointAt(b - GOLDEN_RATIO * (b - a), targetAltitude)
        var right = pointAt(a + GOLDEN_RATIO * (b - a), targetAltitude)

        while (b - a > TOLERANCE_SECONDS) {
            if ((left.altitude > right.altitude) == isHill) {
                b = right.seconds
                right = left
                left = pointAt(b - GOLDEN_RATIO * (b - a), targetAltitude)
            } else {
                a = left.seconds
                left = right
                right = pointAt(a + GOLDEN_RATIO * (b - a), targetAltitude)
            }
        }
        return if ((left.altitude > right.altitude) == isHill) left else right
    }

    /** The time of the crossing between two points on different sides of the target, by Brent's method. */
    private fun refineCrossing(before: Point, after: Point, targetAltitude: Double): Instant {
        var a = before.seconds
        var b = after.seconds
        var fa = before.altitude
        var fb = after.altitude

        if (abs(fa) < abs(fb)) {
            var tmp = a; a = b; b = tmp
            tmp = fa; fa = fb; fb = tmp
        }

        var c = a
        var fc = fa
        var mflag = true
        var d = 0.0

        var iter = 0
        while (abs(b - a) > TOLERANCE_SECONDS && iter < 50) {
            iter++

            var s: Double
            if (fa != fc && fb != fc) {
                s = (a * fb * fc) / ((fa - fb) * (fa - fc)) +
                    (b * fa * fc) / ((fb - fa) * (fb - fc)) +
                    (c * fa * fb) / ((fc - fa) * (fc - fb))
            } else {
                s = b - fb * (b - a) / (fb - fa)
            }

            val cond1 = (s < (3 * a + b) / 4 || s > b) && (s < b || s > (3 * a + b) / 4)
            val cond2 = mflag && abs(s - b) >= abs(b - c) / 2
            val cond3 = !mflag && abs(s - b) >= abs(c - d) / 2
            val cond4 = mflag && abs(b - c) < TOLERANCE_SECONDS
            val cond5 = !mflag && abs(c - d) < TOLERANCE_SECONDS

            if (cond1 || cond2 || cond3 || cond4 || cond5) {
                s = (a + b) / 2.0
                mflag = true
            } else {
                mflag = false
            }

            val fs = pointAt(s, targetAltitude).altitude

            d = c
            c = b
            fc = fb

            if (fa * fs < 0) {
                b = s
                fb = fs
            } else {
                a = s
                fa = fs
            }

            if (abs(fa) < abs(fb)) {
                val tmpA = a; a = b; b = tmpA
                val tmpF = fa; fa = fb; fb = tmpF
            }
        }

        return instantAt(b)
    }
}
