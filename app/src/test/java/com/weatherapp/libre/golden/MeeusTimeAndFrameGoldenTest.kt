// Golden tests: sidereal time, nutation, obliquity, coordinate conversion and parallax against worked examples.
// Source: Jean Meeus, Astronomical Algorithms, 2nd ed.: Examples 12.a (p. 88), 12.b (p. 89), 13.a and 13.b (p. 95),
// 22.a (p. 148) and 40.a (p. 280), as quoted in docs/sources/r2-reference/astronomia-tests/
// (sidereal.test.js, coord.test.js, nutation.test.js, parallax.test.js).
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.AstronomyMath
import com.weatherapp.libre.lunar.LunarPosition
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.lunar.TopocentricConverter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class MeeusTimeAndFrameGoldenTest {

    private companion object {
        /** 1987-04-10 at 0h, the date of Examples 12.a and 22.a. */
        const val JD_1987_APRIL_10 = 2446895.5
        const val ARCSECONDS_PER_DEGREE = 3600.0
    }

    private fun hms(hours: Int, minutes: Int, seconds: Double): Double = 15.0 * dms(hours, minutes, seconds)

    private fun dms(degrees: Int, minutes: Int, seconds: Double): Double = degrees + minutes / 60.0 + seconds / 3600.0

    private fun assertGolden(name: String, expected: Double, actual: Double, tolerance: Double) {
        println("GOLDEN | $name | $expected | $actual | ${actual - expected} | $tolerance")
        assertEquals(name, expected, actual, tolerance)
    }

    private fun topocentric(
        raDeg: Double,
        decDeg: Double,
        parallaxDeg: Double,
        observer: Observer,
        instant: Instant
    ): TopocentricConverter.TopocentricPosition {
        // NaN: the conversion must not depend on the fields that the examples do not give.
        val body = LunarPosition.LunarCoordinates(
            apparentLongitudeDeg = Double.NaN,
            latitudeDeg = Double.NaN,
            distanceKm = Double.NaN,
            horizontalParallaxDeg = parallaxDeg,
            semidiameterDeg = Double.NaN,
            raDeg = raDeg,
            decDeg = decDeg
        )
        val jdUtc = AstroTime.instantToJdUtc(instant)
        return TopocentricConverter.computeTopocentric(body, observer, jdUtc, AstroTime.jdUtcToJdeTT(jdUtc))
    }

    @Test
    fun gmst_example12a() {
        val actual = AstronomyMath.gmstDegrees(JD_1987_APRIL_10)
        assertGolden("12.a GMST (deg)", hms(13, 10, 46.3668), actual, 0.00001)
    }

    @Test
    fun gmst_example12b() {
        val jdUtc = AstroTime.instantToJdUtc(Instant.parse("1987-04-10T19:21:00Z"))
        assertGolden("12.b GMST (deg)", hms(8, 34, 57.0896), AstronomyMath.gmstDegrees(jdUtc), 0.00001)
    }

    /** The limits 0.5" and 0.1" are the accuracy Meeus gives for the short series (ch. 22), which the app uses. */
    @Test
    fun nutationAndObliquity_example22a() {
        val actual = AstronomyMath.nutationAndObliquity(JD_1987_APRIL_10)
        assertGolden("22.a nutation in longitude (arcsec)", -3.788, actual.nutationInLongitudeDeg * ARCSECONDS_PER_DEGREE, 0.5)
        assertGolden("22.a nutation in obliquity (arcsec)", 9.443, actual.nutationInObliquityDeg * ARCSECONDS_PER_DEGREE, 0.1)
        assertGolden(
            "22.a mean obliquity (arcsec)",
            dms(23, 26, 27.407) * ARCSECONDS_PER_DEGREE,
            actual.meanObliquityDeg * ARCSECONDS_PER_DEGREE,
            0.01
        )
    }

    /** The tolerance is that of the short nutation series: 0.5″ × cos ε, rounded up to 0.00015°. */
    @Test
    fun gast_example12a() {
        val actual = AstronomyMath.gastDegrees(JD_1987_APRIL_10, AstroTime.jdUtcToJdeTT(JD_1987_APRIL_10))
        assertGolden("12.a GAST (deg)", hms(13, 10, 46.1351), actual, 0.00015)
    }

    /** Example 13.a in reverse; its ecliptic coordinates are printed with 5 decimals. */
    @Test
    fun eclipticToEquatorial_example13a() {
        val actual = AstronomyMath.eclipticToEquatorial(lambdaDeg = 113.21563, betaDeg = 6.68417, epsDeg = 23.4392911)
        assertGolden("13.a right ascension (deg)", hms(7, 45, 18.946), actual.raDeg, 0.00003)
        assertGolden("13.a declination (deg)", dms(28, 1, 34.26), actual.decDeg, 0.00003)
    }

    /** Meeus counts the azimuth from the south (68.034 deg), the app from the north. */
    @Test
    fun horizontalCoordinates_example13b() {
        val actual = topocentric(
            raDeg = hms(23, 9, 16.641),
            decDeg = -dms(6, 43, 11.61),
            parallaxDeg = 0.0,
            observer = Observer(latitudeDegrees = dms(38, 55, 17.0), longitudeDegrees = -dms(77, 3, 56.0)),
            instant = Instant.parse("1987-04-10T19:21:00Z")
        )
        assertGolden("13.b azimuth from north (deg)", 68.034 + 180.0, actual.azimuthDegrees, 0.001)
        assertGolden("13.b true altitude (deg)", 15.125, actual.trueAltitudeDegrees, 0.001)
    }

    @Test
    fun topocentricParallax_example40a() {
        val actual = topocentric(
            raDeg = 339.530208,
            decDeg = -15.771083,
            parallaxDeg = 23.592 / ARCSECONDS_PER_DEGREE,
            observer = Observer(
                latitudeDegrees = dms(33, 21, 22.0),
                longitudeDegrees = -hms(7, 47, 27.0),
                elevationMeters = 1706.0
            ),
            instant = Instant.parse("2003-08-28T03:17:00Z")
        )
        assertGolden(
            "40.a topocentric right ascension (arcsec)",
            hms(22, 38, 8.54) * ARCSECONDS_PER_DEGREE,
            actual.topocentricRaDeg * ARCSECONDS_PER_DEGREE,
            0.2
        )
        assertGolden(
            "40.a topocentric declination (arcsec)",
            -dms(15, 46, 30.0) * ARCSECONDS_PER_DEGREE,
            actual.topocentricDecDeg * ARCSECONDS_PER_DEGREE,
            0.2
        )
    }
}
