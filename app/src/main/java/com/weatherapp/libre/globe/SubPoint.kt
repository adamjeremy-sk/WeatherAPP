// The point of the Earth over which the Sun or the Moon stands, and the distance between two points of the Earth.
package com.weatherapp.libre.globe

import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.AstronomyMath
import com.weatherapp.libre.lunar.LunarPosition
import com.weatherapp.libre.lunar.SolarPosition
import java.time.Instant
import kotlin.math.IEEErem
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Latitude north and longitude east, from -180 to 180, in degrees. */
data class EarthPoint(val latitudeDegrees: Double, val longitudeDegrees: Double)

/** Where the Sun is in the zenith. Its altitude anywhere is 90° less the distance to this point (and its parallax, 0.0024°). */
fun pointUnderSun(instant: Instant): EarthPoint = pointUnder(instant) { jdeTT ->
    SolarPosition.compute(jdeTT).let { it.raDeg to it.decDeg }
}

/** Where the Moon is in the zenith, seen from the middle of the Earth: from the ground it stands up to 1° lower. */
fun pointUnderMoon(instant: Instant): EarthPoint = pointUnder(instant) { jdeTT ->
    LunarPosition.compute(jdeTT).let { it.raDeg to it.decDeg }
}

/** The latitude is the declination, the longitude the right ascension less Greenwich apparent sidereal time. */
private inline fun pointUnder(instant: Instant, rightAscensionAndDeclination: (Double) -> Pair<Double, Double>): EarthPoint {
    val jdUtc = AstroTime.instantToJdUtc(instant)
    val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
    val (rightAscension, declination) = rightAscensionAndDeclination(jdeTT)
    return EarthPoint(declination, (rightAscension - AstronomyMath.gastDegrees(jdUtc, jdeTT)).IEEErem(360.0))
}

/** The angle between two points as the middle of the Earth sees it, 0° to 180°; exact for near and for opposite points too. */
fun distanceDegrees(a: EarthPoint, b: EarthPoint): Double {
    val latitudeA = Math.toRadians(a.latitudeDegrees)
    val latitudeB = Math.toRadians(b.latitudeDegrees)
    val turn = Math.toRadians(b.longitudeDegrees - a.longitudeDegrees)
    val across = cos(latitudeB) * sin(turn)
    val up = cos(latitudeA) * sin(latitudeB) - sin(latitudeA) * cos(latitudeB) * cos(turn)
    val along = sin(latitudeA) * sin(latitudeB) + cos(latitudeA) * cos(latitudeB) * cos(turn)
    return Math.toDegrees(atan2(sqrt(across * across + up * up), along))
}
