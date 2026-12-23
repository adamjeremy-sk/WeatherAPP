package com.weatherapp.libre.lunar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
    private const val SAMPLE_STEP_SECONDS = 120L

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
        val crossings = AltitudeCrossings(startInstant, endInstant, SAMPLE_STEP_SECONDS) { getHeightAboveTargetAt(it, observer).first }

        return crossings.of(0.0).map {
            val (_, topoRoot) = getHeightAboveTargetAt(it.instantUtc, observer)
            MoonEvent(
                type = if (it.isRising) MoonEventType.MOONRISE else MoonEventType.MOONSET,
                instantUtc = it.instantUtc,
                azimuthDegrees = topoRoot.azimuthDegrees,
                altitudeDegrees = topoRoot.apparentAltitudeDegrees,
            )
        }
    }
}
