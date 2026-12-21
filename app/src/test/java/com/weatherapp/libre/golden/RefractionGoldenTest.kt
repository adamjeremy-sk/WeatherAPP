// Golden test: atmospheric refraction from the true altitude against a worked example.
// Source: Jean Meeus, Astronomical Algorithms, 2nd ed., Example 16.a (p. 107),
// as quoted in docs/sources/r2-reference/astronomia-tests/refraction.test.js.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.AtmosphericRefraction
import org.junit.Assert.assertEquals
import org.junit.Test

class RefractionGoldenTest {

    /** The tolerance allows for the temperature: the app divides by 283.15 K where the book uses 283. */
    @Test
    fun refraction_example16a() {
        val expected = 24.618
        val tolerance = 0.02
        val actual = 60.0 * AtmosphericRefraction.calculateRefractionDegrees(
            trueAltitudeDeg = 33.246 / 60.0,
            pressureHpa = 1010.0,
            temperatureCelsius = 10.0
        )
        println("GOLDEN | 16.a refraction (arcmin) | $expected | $actual | ${actual - expected} | $tolerance")
        assertEquals(expected, actual, tolerance)
    }
}
