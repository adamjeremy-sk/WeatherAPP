package com.weatherapp.libre.lunar

import kotlin.math.*

object LunarPosition {

    data class LunarCoordinates(
        val apparentLongitudeDeg: Double,
        val latitudeDeg: Double,
        val distanceKm: Double,
        val horizontalParallaxDeg: Double,
        val semidiameterDeg: Double,
        val raDeg: Double,
        val decDeg: Double
    )

    /**
     * Returns LunarGeocentricState for a given Instant UTC.
     */
    fun geocentricState(instantUtc: java.time.Instant): LunarGeocentricState {
        val jdUtc = AstroTime.instantToJdUtc(instantUtc)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val coords = compute(jdeTT)

        return LunarGeocentricState(
            instantUtc = instantUtc,
            apparentGeocentricLongitudeDegrees = coords.apparentLongitudeDeg,
            apparentGeocentricLatitudeDegrees = coords.latitudeDeg,
            distanceKm = coords.distanceKm,
            horizontalParallaxDegrees = coords.horizontalParallaxDeg,
            apparentSemidiameterDegrees = coords.semidiameterDeg,
            rightAscensionDegrees = coords.raDeg,
            declinationDegrees = coords.decDeg
        )
    }

    /**
     * Computes the geocentric apparent coordinates of the Moon according to Meeus Ch. 47.
     */
    fun compute(jdeTT: Double): LunarCoordinates {
        val T = AstroTime.julianCenturiesTT(jdeTT)

        val Ldash = AstronomyMath.normalizeDegrees(218.3164477 + 481267.88123421 * T - 0.0015786 * T * T + T * T * T / 538841.0 - T * T * T * T / 65194000.0)
        val D = AstronomyMath.degToRad(AstronomyMath.normalizeDegrees(297.8501921 + 445267.1114034 * T - 0.0018819 * T * T + T * T * T / 545868.0 - T * T * T * T / 113065000.0))
        val M = AstronomyMath.degToRad(AstronomyMath.normalizeDegrees(357.5291092 + 35999.0502909 * T - 0.0001536 * T * T + T * T * T / 24490000.0))
        val Mdash = AstronomyMath.degToRad(AstronomyMath.normalizeDegrees(134.9633964 + 477198.8675055 * T + 0.0087414 * T * T + T * T * T / 69699.0 - T * T * T * T / 14712000.0))
        val F = AstronomyMath.degToRad(AstronomyMath.normalizeDegrees(93.2720950 + 483202.0175233 * T - 0.0036539 * T * T - T * T * T / 3526000.0 + T * T * T * T / 863310000.0))

        val A1 = AstronomyMath.degToRad(AstronomyMath.normalizeDegrees(119.75 + 131.849 * T))
        val A2 = AstronomyMath.degToRad(AstronomyMath.normalizeDegrees(53.09 + 479264.290 * T))
        val A3 = AstronomyMath.degToRad(AstronomyMath.normalizeDegrees(313.45 + 481266.484 * T))
        val E = 1.0 - 0.002516 * T - 0.0000074 * T * T

        val sums = sumPeriodicTerms(D, M, Mdash, F, E)
        val LdashRad = AstronomyMath.degToRad(Ldash)
        val sumL = sums.longitude + 3958.0 * sin(A1) + 1962.0 * sin(LdashRad - F) + 318.0 * sin(A2)
        val sumB = sums.latitude - 2235.0 * sin(LdashRad) + 382.0 * sin(A3) + 175.0 * sin(A1 - F) + 175.0 * sin(A1 + F) + 127.0 * sin(LdashRad - Mdash) - 115.0 * sin(LdashRad + Mdash)

        val nut = AstronomyMath.nutationAndObliquity(jdeTT)
        val lambdaDeg = AstronomyMath.normalizeDegrees(Ldash + sumL / 1_000_000.0 + nut.nutationInLongitudeDeg)
        val betaDeg = sumB / 1_000_000.0

        val distanceKm = 385000.56 + (sums.distance / 1000.0)

        val sinParallax = 6378.14 / distanceKm
        val parallaxDeg = AstronomyMath.radToDeg(asin(sinParallax.coerceIn(-1.0, 1.0)))

        val semidiameterDeg = AstronomyMath.radToDeg(asin((1737.4 / distanceKm).coerceIn(-1.0, 1.0)))

        val eq = AstronomyMath.eclipticToEquatorial(lambdaDeg, betaDeg, nut.trueObliquityDeg)

        return LunarCoordinates(
            apparentLongitudeDeg = lambdaDeg,
            latitudeDeg = betaDeg,
            distanceKm = distanceKm,
            horizontalParallaxDeg = parallaxDeg,
            semidiameterDeg = semidiameterDeg,
            raDeg = eq.raDeg,
            decDeg = eq.decDeg
        )
    }

    /** Sums in the units of the tables: 0.000001 degree for the longitude and latitude, 0.001 km for the distance. */
    private class PeriodicSums(val longitude: Double, val distance: Double, val latitude: Double)

    /** Sums Tables 47.A and 47.B for the fundamental arguments (radians) and the eccentricity factor E. */
    private fun sumPeriodicTerms(D: Double, M: Double, Mdash: Double, F: Double, E: Double): PeriodicSums {
        var longitude = 0.0
        var distance = 0.0
        for (term in LunarPeriodicTerms.LONGITUDE_AND_DISTANCE) {
            val argument = term[0] * D + term[1] * M + term[2] * Mdash + term[3] * F
            val factor = eccentricityFactor(term[1], E)
            longitude += term[4] * factor * sin(argument)
            distance += term[5] * factor * cos(argument)
        }

        var latitude = 0.0
        for (term in LunarPeriodicTerms.LATITUDE) {
            val argument = term[0] * D + term[1] * M + term[2] * Mdash + term[3] * F
            latitude += term[4] * eccentricityFactor(term[1], E) * sin(argument)
        }
        return PeriodicSums(longitude, distance, latitude)
    }

    /** Meeus Ch. 47: a term with M or -M is multiplied by E, one with 2M or -2M by E squared. */
    private fun eccentricityFactor(multipleOfM: Int, E: Double): Double = when (abs(multipleOfM)) {
        1 -> E
        2 -> E * E
        else -> 1.0
    }
}
