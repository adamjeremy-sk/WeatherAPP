// Golden test: the Sun's apparent longitude against worked examples.
// Source: Jean Meeus, Astronomical Algorithms, 2nd ed., Example 25.a (p. 165; true longitude, also in
// docs/sources/r2-reference/astronomia-tests/solar.test.js) and Example 25.b (p. 169; accurate apparent longitude).
// The method is that of ch. 25: apparent longitude = true longitude + nutation - 0.00569 deg (aberration).
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.AstronomyMath
import com.weatherapp.libre.lunar.SolarPosition
import org.junit.Assert.assertEquals
import org.junit.Test

class SunLongitudeGoldenTest {

    private companion object {
        /** 1992-10-13 at 0h TD, the date of Examples 25.a and 25.b. */
        const val JDE_1992_OCTOBER_13 = 2448908.5
    }

    private fun assertGolden(name: String, expected: Double, actual: Double, tolerance: Double) {
        println("GOLDEN | $name | $expected | $actual | ${actual - expected} | $tolerance")
        assertEquals(name, expected, actual, tolerance)
    }

    /** Nutation counts once. The tolerance covers the book's rounding to 5 decimals. */
    @Test
    fun apparentLongitude_isTrueLongitudePlusNutationAndAberration_example25a() {
        val nutationDeg = AstronomyMath.nutationAndObliquity(JDE_1992_OCTOBER_13).nutationInLongitudeDeg
        val expected = 199.90987 + nutationDeg - 0.00569
        val actual = SolarPosition.compute(JDE_1992_OCTOBER_13).apparentLongitudeDeg
        assertGolden("25.a apparent longitude (deg)", expected, actual, 0.00002)
    }

    /** 0.01 deg is the accuracy Meeus gives for the low-accuracy method, which the app uses. */
    @Test
    fun apparentLongitude_example25b() {
        val expected = 199 + 54 / 60.0 + 21.8 / 3600.0
        val actual = SolarPosition.compute(JDE_1992_OCTOBER_13).apparentLongitudeDeg
        assertGolden("25.b apparent longitude (deg)", expected, actual, 0.01)
    }
}
