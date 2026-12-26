package com.weatherapp.libre.solar

import java.time.Instant

/**
 * The altitudes that begin and end each phase: true altitudes of the Sun's centre, without refraction, for a sea-level
 * horizon. Sunrise and sunset are the almanac's 90°50' of zenith distance (34' of refraction + 16' of semidiameter).
 */
data class LightingDefinitions(
    val sunriseSunsetAltitudeDegrees: Double = -0.8333,
    val civilTwilightDegrees: Double = -6.0,
    val nauticalTwilightDegrees: Double = -12.0,
    val astronomicalTwilightDegrees: Double = -18.0,
    val goldenHourLowerBoundDegrees: Double = -4.0,
    val goldenHourUpperBoundDegrees: Double = 6.0,
    val blueHourLowerBoundDegrees: Double = -8.0,
    val blueHourUpperBoundDegrees: Double = -4.0,
) {
    companion object {
        val DEFAULT = LightingDefinitions()
    }
}

data class SolarEvent(
    val instantUtc: Instant,
    val azimuthDegrees: Double,
    val apparentAltitudeDegrees: Double,
)

data class SolarPhase(
    val startInstantUtc: Instant,
    val endInstantUtc: Instant,
    val startAzimuthDegrees: Double,
    val endAzimuthDegrees: Double,
    val lowerAltitudeDegrees: Double? = null,
    val upperAltitudeDegrees: Double? = null,
)

/**
 * The sun events of one local date. [sunrise] and [sunset] are the calendar's: the ones between its two midnights.
 * All others belong to the date's solar noon, up to a day before or after it, so they can fall outside those midnights:
 * [sunriseBeforeNoon] begins and [sunsetAfterNoon] ends the daylight around that noon. Either is null when the Sun is
 * below the horizon at noon, or up since the noon before or until the noon after.
 *
 * Golden and blue hour are the time in which the Sun is between their two altitudes. Where it does not pass both, the
 * noon or the lower transit (hour angle 180°) divides the morning's from the evening's: one ends at the instant the other
 * begins, also from one date to the next. They are null only on a side of the noon on which the Sun is never between them.
 */
data class SolarLightingResult(
    val solarNoon: SolarEvent?,
    val sunrise: SolarEvent?,
    val sunset: SolarEvent?,
    val sunriseBeforeNoon: SolarEvent?,
    val sunsetAfterNoon: SolarEvent?,
    val morningGoldenHour: SolarPhase?,
    val eveningGoldenHour: SolarPhase?,
    val morningBlueHour: SolarPhase?,
    val eveningBlueHour: SolarPhase?,
    val morningCivilTwilight: SolarPhase?,
    val morningNauticalTwilight: SolarPhase?,
    val morningAstronomicalTwilight: SolarPhase?,
    val eveningCivilTwilight: SolarPhase? = null,
    val eveningNauticalTwilight: SolarPhase? = null,
    val eveningAstronomicalTwilight: SolarPhase? = null,
)
