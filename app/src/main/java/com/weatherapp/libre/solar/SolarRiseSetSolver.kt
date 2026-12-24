package com.weatherapp.libre.solar

import com.weatherapp.libre.lunar.AltitudeCrossings
import com.weatherapp.libre.lunar.Observer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToLong

object SolarRiseSetSolver {

    /** Noons are up to 30 s less or more than this apart; no rise or fall can lie that close to a noon it does not belong to. */
    private const val SECONDS_BETWEEN_NOONS = 24 * 3600L
    private const val MILLIS_PER_MEAN_SOLAR_DAY = 86_400_000.0
    private const val NOON_TOLERANCE_MILLIS = 100L
    private const val SAMPLE_STEP_SECONDS = 600L

    data class CrossingEvent(
        val instantUtc: Instant,
        val isRising: Boolean,
        val azimuthDegrees: Double,
        val apparentAltitudeDegrees: Double
    )

    fun solve(
        localDate: LocalDate,
        zoneId: ZoneId,
        observer: Observer,
        definitions: LightingDefinitions = LightingDefinitions.DEFAULT
    ): SolarLightingResult {
        val localStartInstant = localDate.atStartOfDay(zoneId).toInstant()
        val localEndInstant = localDate.plusDays(1).atStartOfDay(zoneId).toInstant()

        // 72-hour search window
        val searchStartInstant = localStartInstant.minusSeconds(24 * 3600)
        val searchEndInstant = localEndInstant.plusSeconds(24 * 3600)

        val altitudeCrossings = AltitudeCrossings(searchStartInstant, searchEndInstant, SAMPLE_STEP_SECONDS) {
            SolarPositionEngine.computeTopocentric(it, observer).trueAltitudeDegrees
        }

        val solarNoon = findSolarNoon(localStartInstant, localEndInstant, observer)

        val crossingCache = mutableMapOf<Double, List<CrossingEvent>>()
        fun getCrossings(target: Double): List<CrossingEvent> =
            crossingCache.getOrPut(target) { findAllCrossings(altitudeCrossings, target, observer) }

        val sunriseSunsetTargetAlt = definitions.sunriseSunsetAltitudeDegrees

        val sunriseEvent = findSingleCrossingForDate(
            ::getCrossings, localStartInstant, localEndInstant, sunriseSunsetTargetAlt, isRisingTarget = true
        )
        val sunsetEvent = findSingleCrossingForDate(
            ::getCrossings, localStartInstant, localEndInstant, sunriseSunsetTargetAlt, isRisingTarget = false
        )

        // Everything below belongs to the date's solar noon, not to its midnights
        val noon = SolarPositionEngine.computeTopocentric(solarNoon.instantUtc, observer)
        val sunriseBeforeNoon = lastRiseBeforeNoon(getCrossings(sunriseSunsetTargetAlt), noon, sunriseSunsetTargetAlt)
        val sunsetAfterNoon = firstFallAfterNoon(getCrossings(sunriseSunsetTargetAlt), noon, sunriseSunsetTargetAlt)

        // Morning & Evening Twilights
        val civilPhase = buildTwilightPhase(::getCrossings, noon, definitions.civilTwilightDegrees, sunriseSunsetTargetAlt)
        val nauticalPhase = buildTwilightPhase(::getCrossings, noon, definitions.nauticalTwilightDegrees, definitions.civilTwilightDegrees)
        val astronomicalPhase = buildTwilightPhase(::getCrossings, noon, definitions.astronomicalTwilightDegrees, definitions.nauticalTwilightDegrees)

        val eveningCivil = buildEveningPhase(::getCrossings, noon, definitions.civilTwilightDegrees, sunriseSunsetTargetAlt)
        val eveningNautical = buildEveningPhase(::getCrossings, noon, definitions.nauticalTwilightDegrees, definitions.civilTwilightDegrees)
        val eveningAstronomical = buildEveningPhase(::getCrossings, noon, definitions.astronomicalTwilightDegrees, definitions.nauticalTwilightDegrees)

        // Golden Hour
        val morningGolden = buildMorningHour(::getCrossings, noon, observer, definitions.goldenHourLowerBoundDegrees, definitions.goldenHourUpperBoundDegrees)
        val eveningGolden = buildEveningHour(::getCrossings, noon, observer, definitions.goldenHourLowerBoundDegrees, definitions.goldenHourUpperBoundDegrees)

        // Blue Hour
        val morningBlue = buildMorningHour(::getCrossings, noon, observer, definitions.blueHourLowerBoundDegrees, definitions.blueHourUpperBoundDegrees)
        val eveningBlue = buildEveningHour(::getCrossings, noon, observer, definitions.blueHourLowerBoundDegrees, definitions.blueHourUpperBoundDegrees)

        return SolarLightingResult(
            solarNoon = solarNoon,
            sunrise = sunriseEvent,
            sunset = sunsetEvent,
            sunriseBeforeNoon = sunriseBeforeNoon?.toSolarEvent(),
            sunsetAfterNoon = sunsetAfterNoon?.toSolarEvent(),
            morningGoldenHour = morningGolden,
            eveningGoldenHour = eveningGolden,
            morningBlueHour = morningBlue,
            eveningBlueHour = eveningBlue,
            morningCivilTwilight = civilPhase,
            morningNauticalTwilight = nauticalPhase,
            morningAstronomicalTwilight = astronomicalPhase,
            eveningCivilTwilight = eveningCivil,
            eveningNauticalTwilight = eveningNautical,
            eveningAstronomicalTwilight = eveningAstronomical
        )
    }

    /**
     * The Sun's upper transit (hour angle 0) nearest to the middle of the local day, as almanacs define noon; near the
     * poles the highest altitude can come minutes earlier or later. It is outside the day only when the day has none:
     * in a zone about 12 hours off the place's own time, or on a date that a zone skipped. At the edge of the polar night
     * a Sun that is up for only a minute or two can be down at this noon; the date then has a sunrise and a sunset, but
     * no phases around its noon.
     */
    private fun findSolarNoon(
        localStartInstant: Instant,
        localEndInstant: Instant,
        observer: Observer
    ): SolarEvent {
        val middleMillis = (localStartInstant.toEpochMilli() + localEndInstant.toEpochMilli()) / 2
        return findTransit(Instant.ofEpochMilli(middleMillis), observer) { it.hourAngleDegrees }.toSolarEvent()
    }

    /**
     * The Sun's lower transit (hour angle 180°) nearest to [near]: the first millisecond at which it is reached. So the
     * evening of a date and the morning of the next, which look for it from their own noons, find the same instant.
     */
    private fun findLowerTransit(near: Instant, observer: Observer): SolarPositionEngine.TopocentricSolarPosition {
        fun degreesPast(position: SolarPositionEngine.TopocentricSolarPosition) =
            position.hourAngleDegrees.let { if (it < 0.0) it + 180.0 else it - 180.0 }
        fun moved(position: SolarPositionEngine.TopocentricSolarPosition, millis: Long) =
            SolarPositionEngine.computeTopocentric(position.instantUtc.plusMillis(millis), observer)

        var position = findTransit(near, observer, ::degreesPast)
        while (degreesPast(position) < 0.0) position = moved(position, 1L)
        var before = moved(position, -1L)
        while (degreesPast(before) >= 0.0) {
            position = before
            before = moved(position, -1L)
        }
        return position
    }

    /** The transit nearest to [near], to less than a tenth of a second; [degreesPast] tells how far the hour angle is past it. */
    private fun findTransit(
        near: Instant,
        observer: Observer,
        degreesPast: (SolarPositionEngine.TopocentricSolarPosition) -> Double
    ): SolarPositionEngine.TopocentricSolarPosition {
        var position = SolarPositionEngine.computeTopocentric(near, observer)

        var iter = 0
        do {
            iter++
            val millisPastTransit = (degreesPast(position) / 360.0 * MILLIS_PER_MEAN_SOLAR_DAY).roundToLong()
            position = SolarPositionEngine.computeTopocentric(position.instantUtc.minusMillis(millisPastTransit), observer)
        } while (abs(millisPastTransit) > NOON_TOLERANCE_MILLIS && iter < 10)
        return position
    }

    private fun findSingleCrossingForDate(
        getCrossings: (Double) -> List<CrossingEvent>,
        localStartInstant: Instant,
        localEndInstant: Instant,
        targetAltitude: Double,
        isRisingTarget: Boolean
    ): SolarEvent? {
        val allCrossings = getCrossings(targetAltitude)
        val matches = allCrossings.filter {
            it.isRising == isRisingTarget &&
                    !it.instantUtc.isBefore(localStartInstant) &&
                    it.instantUtc.isBefore(localEndInstant)
        }
        val best = matches.minByOrNull { abs(it.instantUtc.epochSecond - (localStartInstant.epochSecond + 43200)) }
            ?: matches.firstOrNull()

        return best?.toSolarEvent()
    }

    private fun CrossingEvent.toSolarEvent() = SolarEvent(
        instantUtc = instantUtc,
        azimuthDegrees = azimuthDegrees,
        apparentAltitudeDegrees = apparentAltitudeDegrees
    )

    private fun SolarPositionEngine.TopocentricSolarPosition.toSolarEvent() = SolarEvent(
        instantUtc = instantUtc,
        azimuthDegrees = azimuthDegrees,
        apparentAltitudeDegrees = apparentAltitudeDegrees
    )

    /** The rise that began the Sun's stay above the target at [noon]; null when it is below it then, or was above it all night. */
    private fun lastRiseBeforeNoon(
        crossings: List<CrossingEvent>,
        noon: SolarPositionEngine.TopocentricSolarPosition,
        targetAltitude: Double
    ): CrossingEvent? {
        if (noon.trueAltitudeDegrees <= targetAltitude) return null
        val earliest = noon.instantUtc.minusSeconds(SECONDS_BETWEEN_NOONS)
        return crossings.lastOrNull { it.isRising && it.instantUtc.isBefore(noon.instantUtc) && it.instantUtc.isAfter(earliest) }
    }

    /** The fall that ends the Sun's stay above the target at [noon]; null when it is below it then, or stays above it all night. */
    private fun firstFallAfterNoon(
        crossings: List<CrossingEvent>,
        noon: SolarPositionEngine.TopocentricSolarPosition,
        targetAltitude: Double
    ): CrossingEvent? {
        if (noon.trueAltitudeDegrees <= targetAltitude) return null
        val latest = noon.instantUtc.plusSeconds(SECONDS_BETWEEN_NOONS)
        return crossings.firstOrNull { !it.isRising && it.instantUtc.isAfter(noon.instantUtc) && it.instantUtc.isBefore(latest) }
    }

    private fun buildMorningPhase(
        getCrossings: (Double) -> List<CrossingEvent>,
        noon: SolarPositionEngine.TopocentricSolarPosition,
        lowerTarget: Double,
        upperTarget: Double
    ): SolarPhase? {
        val end = lastRiseBeforeNoon(getCrossings(upperTarget), noon, upperTarget) ?: return null
        val start = lastRiseBeforeNoon(getCrossings(lowerTarget), noon, lowerTarget) ?: return null

        return SolarPhase(
            startInstantUtc = start.instantUtc,
            endInstantUtc = end.instantUtc,
            startAzimuthDegrees = start.azimuthDegrees,
            endAzimuthDegrees = end.azimuthDegrees,
            lowerAltitudeDegrees = lowerTarget,
            upperAltitudeDegrees = upperTarget
        )
    }

    private fun buildEveningPhase(
        getCrossings: (Double) -> List<CrossingEvent>,
        noon: SolarPositionEngine.TopocentricSolarPosition,
        lowerTarget: Double,
        upperTarget: Double
    ): SolarPhase? {
        val start = firstFallAfterNoon(getCrossings(upperTarget), noon, upperTarget) ?: return null
        val end = firstFallAfterNoon(getCrossings(lowerTarget), noon, lowerTarget) ?: return null

        return SolarPhase(
            startInstantUtc = start.instantUtc,
            endInstantUtc = end.instantUtc,
            startAzimuthDegrees = start.azimuthDegrees,
            endAzimuthDegrees = end.azimuthDegrees,
            lowerAltitudeDegrees = lowerTarget,
            upperAltitudeDegrees = upperTarget
        )
    }

    /** The golden or blue hour before [noon]; when the Sun does not pass both limits, its time between them since the lower transit. */
    private fun buildMorningHour(
        getCrossings: (Double) -> List<CrossingEvent>,
        noon: SolarPositionEngine.TopocentricSolarPosition,
        observer: Observer,
        lowerTarget: Double,
        upperTarget: Double
    ): SolarPhase? = buildMorningPhase(getCrossings, noon, lowerTarget, upperTarget) ?: buildPhaseBetweenTransits(
        getCrossings, findLowerTransit(noon.instantUtc.minusSeconds(SECONDS_BETWEEN_NOONS / 2), observer), noon, lowerTarget, upperTarget
    )

    /** The golden or blue hour after [noon]; when the Sun does not pass both limits, its time between them until the lower transit. */
    private fun buildEveningHour(
        getCrossings: (Double) -> List<CrossingEvent>,
        noon: SolarPositionEngine.TopocentricSolarPosition,
        observer: Observer,
        lowerTarget: Double,
        upperTarget: Double
    ): SolarPhase? = buildEveningPhase(getCrossings, noon, lowerTarget, upperTarget) ?: buildPhaseBetweenTransits(
        getCrossings, noon, findLowerTransit(noon.instantUtc.plusSeconds(SECONDS_BETWEEN_NOONS / 2), observer), lowerTarget, upperTarget
    )

    /**
     * The time between two successive transits in which the Sun is between the two targets, null when there is none. A
     * transit at which it is between them divides the evening from the morning: one ends at the instant the other begins.
     *
     * Near the poles the Sun turns some time before or after its transit, so on a date when it grazes a target it can pass
     * it and come back; that time is not cut out. Measured for the golden and blue hours of 2026 at 720 longitudes each: at
     * 85° 4 times, 5 minutes at most, at 87° 7 times, 9 minutes at most, at 89.9° 290 times, 347 minutes at most; the Sun
     * was never more than 0.0201° outside. Near 85° and 88° two periods can also overlap, by 44 seconds at most (3 cases in
     * 131,000 pairs of a place and a date, found by the gate's second reader).
     */
    private fun buildPhaseBetweenTransits(
        getCrossings: (Double) -> List<CrossingEvent>,
        first: SolarPositionEngine.TopocentricSolarPosition,
        second: SolarPositionEngine.TopocentricSolarPosition,
        lowerTarget: Double,
        upperTarget: Double
    ): SolarPhase? {
        fun isBetweenTargets(transit: SolarPositionEngine.TopocentricSolarPosition) =
            transit.trueAltitudeDegrees > lowerTarget && transit.trueAltitudeDegrees <= upperTarget

        val crossings = (getCrossings(lowerTarget) + getCrossings(upperTarget))
            .filter { it.instantUtc.isAfter(first.instantUtc) && it.instantUtc.isBefore(second.instantUtc) }
            .sortedBy { it.instantUtc }
        val start = if (isBetweenTargets(first)) first.toSolarEvent() else crossings.firstOrNull()?.toSolarEvent()
        val end = if (isBetweenTargets(second)) second.toSolarEvent() else crossings.lastOrNull()?.toSolarEvent()
        if (start == null || end == null || !start.instantUtc.isBefore(end.instantUtc)) return null

        return SolarPhase(
            startInstantUtc = start.instantUtc,
            endInstantUtc = end.instantUtc,
            startAzimuthDegrees = start.azimuthDegrees,
            endAzimuthDegrees = end.azimuthDegrees,
            lowerAltitudeDegrees = lowerTarget,
            upperAltitudeDegrees = upperTarget
        )
    }

    private fun buildTwilightPhase(
        getCrossings: (Double) -> List<CrossingEvent>,
        noon: SolarPositionEngine.TopocentricSolarPosition,
        lowerTarget: Double,
        upperTarget: Double
    ): SolarPhase? {
        return buildMorningPhase(getCrossings, noon, lowerTarget, upperTarget)
    }

    /**
     * Every target is a true altitude of the Sun's centre, as in the U.S. Naval Observatory's definitions: sunrise and
     * sunset at -0.8333° already contain 34' of refraction and 16' of semidiameter. So neither the refracted altitude
     * nor the observer's elevation (horizon dip) enters here; the apparent altitude in the events is for display.
     */
    private fun findAllCrossings(
        altitudeCrossings: AltitudeCrossings,
        targetAltitude: Double,
        observer: Observer
    ): List<CrossingEvent> = altitudeCrossings.of(targetAltitude).map {
        val pos = SolarPositionEngine.computeTopocentric(it.instantUtc, observer)
        CrossingEvent(
            instantUtc = it.instantUtc,
            isRising = it.isRising,
            azimuthDegrees = pos.azimuthDegrees,
            apparentAltitudeDegrees = pos.apparentAltitudeDegrees
        )
    }
}
