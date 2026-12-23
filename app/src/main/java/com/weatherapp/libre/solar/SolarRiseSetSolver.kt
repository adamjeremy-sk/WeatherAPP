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
        val morningGolden = buildMorningPhase(::getCrossings, noon, definitions.goldenHourLowerBoundDegrees, definitions.goldenHourUpperBoundDegrees)
        val eveningGolden = buildEveningPhase(::getCrossings, noon, definitions.goldenHourLowerBoundDegrees, definitions.goldenHourUpperBoundDegrees)

        // Blue Hour
        val morningBlue = buildMorningPhase(::getCrossings, noon, definitions.blueHourLowerBoundDegrees, definitions.blueHourUpperBoundDegrees)
        val eveningBlue = buildEveningPhase(::getCrossings, noon, definitions.blueHourLowerBoundDegrees, definitions.blueHourUpperBoundDegrees)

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
        var position = SolarPositionEngine.computeTopocentric(Instant.ofEpochMilli(middleMillis), observer)

        var iter = 0
        do {
            iter++
            val millisPastTransit = (position.hourAngleDegrees / 360.0 * MILLIS_PER_MEAN_SOLAR_DAY).roundToLong()
            position = SolarPositionEngine.computeTopocentric(position.instantUtc.minusMillis(millisPastTransit), observer)
        } while (abs(millisPastTransit) > NOON_TOLERANCE_MILLIS && iter < 10)

        return SolarEvent(
            instantUtc = position.instantUtc,
            azimuthDegrees = position.azimuthDegrees,
            apparentAltitudeDegrees = position.apparentAltitudeDegrees
        )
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
