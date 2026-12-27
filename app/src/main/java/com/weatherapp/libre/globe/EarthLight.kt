// How bright the ground is by the altitude of the Sun there, and what the light at a place is called; the limits are the app's own.
package com.weatherapp.libre.globe

import com.weatherapp.libre.solar.LightingDefinitions
import kotlin.math.pow
import kotlin.math.sin

/** The kinds of light that the Sun's path shows, from the highest Sun to the lowest. */
enum class LightAtPlace { DAY, GOLDEN_HOUR, BLUE_HOUR, TWILIGHT, NIGHT }

object EarthLight {

    private val LIMITS = LightingDefinitions.DEFAULT

    /** The city lights come on while the Sun goes down through these altitudes. */
    private const val FIRST_CITY_LIGHT_DEGREES = -4.0
    private const val ALL_CITY_LIGHTS_DEGREES = -10.0

    /** How fast the light goes: more at first and less towards the night, as in the sky, so that the edge of the day is seen. */
    private const val FADING = 2.2

    /** 0 in full day, until the Sun sets, to 1 in full night, from the end of the astronomical twilight on. */
    fun darkness(sunAltitudeDegrees: Double): Double {
        val span = LIMITS.sunriseSunsetAltitudeDegrees - LIMITS.astronomicalTwilightDegrees
        val gone = ((LIMITS.sunriseSunsetAltitudeDegrees - sunAltitudeDegrees) / span).coerceIn(0.0, 1.0)
        return 1 - (1 - gone).pow(FADING)
    }

    /** 0 where no city light is seen to 1 where all are. */
    fun cityLight(sunAltitudeDegrees: Double): Double {
        val on = ((FIRST_CITY_LIGHT_DEGREES - sunAltitudeDegrees) / (FIRST_CITY_LIGHT_DEGREES - ALL_CITY_LIGHTS_DEGREES)).coerceIn(0.0, 1.0)
        return on * on * (3 - 2 * on)
    }

    fun at(sunAltitudeDegrees: Double): LightAtPlace = when {
        sunAltitudeDegrees >= LIMITS.goldenHourUpperBoundDegrees -> LightAtPlace.DAY
        sunAltitudeDegrees >= LIMITS.goldenHourLowerBoundDegrees -> LightAtPlace.GOLDEN_HOUR
        sunAltitudeDegrees >= LIMITS.blueHourLowerBoundDegrees -> LightAtPlace.BLUE_HOUR
        sunAltitudeDegrees >= LIMITS.astronomicalTwilightDegrees -> LightAtPlace.TWILIGHT
        else -> LightAtPlace.NIGHT
    }

    /** The sines of the altitudes at which [at] changes, from the highest to the lowest: entry `i` ends the light `i`. */
    internal val LIMIT_SINES: FloatArray = listOf(
        LIMITS.goldenHourUpperBoundDegrees, LIMITS.goldenHourLowerBoundDegrees, LIMITS.blueHourLowerBoundDegrees, LIMITS.astronomicalTwilightDegrees
    ).map { sin(Math.toRadians(it)).toFloat() }.toFloatArray()
}
