package com.weatherapp.libre.lunar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

object MoonRiseSetCalculator {

    /**
     * Finds all Moonrise and Moonset events for a given local date and observer.
     */
    fun moonEventsForLocalDate(
        localDate: LocalDate,
        zoneId: ZoneId,
        observer: Observer,
    ): List<MoonEvent> {
        val localStartInstant = localDate.atStartOfDay(zoneId).toInstant()
        val localEndInstant = localDate.plusDays(1).atStartOfDay(zoneId).toInstant()

        val searchStartInstant = localStartInstant.minusSeconds(36 * 3600)
        val searchEndInstant = localEndInstant.plusSeconds(36 * 3600)

        val events = findRiseSetEventsInInterval(searchStartInstant, searchEndInstant, observer)

        val filtered = events.filter {
            !it.instantUtc.isBefore(localStartInstant) && it.instantUtc.isBefore(localEndInstant)
        }

        return filtered.sortedBy { it.instantUtc }
    }

    /** Refraction at the horizon in the U.S. Naval Observatory's definition of rise and set: always 34', whatever the weather. */
    private const val HORIZON_REFRACTION_DEGREES = 34.0 / 60.0

    /**
     * The Moon rises and sets when its upper limb is on the sea-level horizon, with the almanac's fixed refraction:
     * the true (not refracted) topocentric altitude of its centre is then -(34' + semidiameter). The refracted
     * altitude and the observer's elevation (horizon dip) do not enter.
     */
    private fun computeTargetAltitude(lunar: LunarPosition.LunarCoordinates): Double {
        return -(HORIZON_REFRACTION_DEGREES + lunar.semidiameterDeg)
    }

    /** Degrees of the Moon's true altitude above the rise and set altitude, and the position it comes from. */
    private fun getHeightAboveTargetAt(instant: Instant, observer: Observer): Pair<Double, TopocentricConverter.TopocentricPosition> {
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val lunar = LunarPosition.compute(jdeTT)
        val topo = TopocentricConverter.computeTopocentric(lunar, observer, jdUtc, jdeTT)
        val targetAlt = computeTargetAltitude(lunar)
        val fVal = topo.trueAltitudeDegrees - targetAlt
        return Pair(fVal, topo)
    }

    fun findRiseSetEventsInInterval(
        startInstant: Instant,
        endInstant: Instant,
        observer: Observer,
    ): List<MoonEvent> {
        val stepSeconds = 120L
        val totalSecs = endInstant.epochSecond - searchStartSecs(startInstant)

        val samples = mutableListOf<Triple<Instant, Double, TopocentricConverter.TopocentricPosition>>()

        var curSec = 0L
        while (curSec <= totalSecs) {
            val inst = startInstant.plusSeconds(curSec)
            val (fVal, topo) = getHeightAboveTargetAt(inst, observer)
            samples.add(Triple(inst, fVal, topo))
            curSec += stepSeconds
        }

        val foundEvents = mutableListOf<MoonEvent>()

        for (i in 0 until (samples.size - 1)) {
            val (t1, f1, _) = samples[i]
            val (t2, f2, _) = samples[i + 1]

            if (f1 * f2 <= 0.0) {
                val eventType = if (f1 < f2) MoonEventType.MOONRISE else MoonEventType.MOONSET
                val rootInstant = solveRootBrent(t1, t2, f1, f2, observer)
                val (_, topoRoot) = getHeightAboveTargetAt(rootInstant, observer)

                foundEvents.add(
                    MoonEvent(
                        type = eventType,
                        instantUtc = rootInstant,
                        azimuthDegrees = topoRoot.azimuthDegrees,
                        altitudeDegrees = topoRoot.apparentAltitudeDegrees,
                    )
                )
            }
        }

        val deduplicated = mutableListOf<MoonEvent>()
        for (event in foundEvents) {
            if (deduplicated.none { abs(it.instantUtc.epochSecond - event.instantUtc.epochSecond) < 30 && it.type == event.type }) {
                deduplicated.add(event)
            }
        }

        return deduplicated
    }

    private fun searchStartSecs(startInstant: Instant): Long = startInstant.epochSecond

    private fun solveRootBrent(
        t1: Instant,
        t2: Instant,
        f1In: Double,
        f2In: Double,
        observer: Observer,
        toleranceSeconds: Double = 0.5,
    ): Instant {
        var a = t1.epochSecond.toDouble() + t1.nano / 1e9
        var b = t2.epochSecond.toDouble() + t2.nano / 1e9
        var fa = f1In
        var fb = f2In

        if (abs(fa) < abs(fb)) {
            var tmp = a; a = b; b = tmp
            tmp = fa; fa = fb; fb = tmp
        }

        var c = a
        var fc = fa
        var mflag = true
        var d = 0.0

        var iter = 0
        while (abs(b - a) > toleranceSeconds && iter < 50) {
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
            val cond4 = mflag && abs(b - c) < toleranceSeconds
            val cond5 = !mflag && abs(c - d) < toleranceSeconds

            if (cond1 || cond2 || cond3 || cond4 || cond5) {
                s = (a + b) / 2.0
                mflag = true
            } else {
                mflag = false
            }

            val secs = floor(s).toLong()
            val nanos = ((s - secs) * 1e9).roundToLong()
            val instS = Instant.ofEpochSecond(secs, nanos)
            val fs = getHeightAboveTargetAt(instS, observer).first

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

        val secs = floor(b).toLong()
        val nanos = ((b - secs) * 1e9).roundToLong()
        return Instant.ofEpochSecond(secs, nanos)
    }
}
