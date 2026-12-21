// Golden test: the Sun's distance against a worked example.
// Source: Jean Meeus, Astronomical Algorithms, 2nd ed., Example 25.a (p. 165),
// as quoted in docs/sources/r2-reference/astronomia-tests/solar.test.js.
// The apparent longitude is not tested here: it has a known defect (ASTRONOMY_AUDIT L2) that gate R2.2 fixes.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.SolarPosition
import org.junit.Assert.assertEquals
import org.junit.Test

class MeeusSunGoldenTest {

    @Test
    fun distance_example25a() {
        val expected = 0.99766
        val tolerance = 0.00001
        val actual = SolarPosition.compute(jdeTT = 2448908.5).distanceAu
        println("GOLDEN | 25.a Sun distance (AU) | $expected | $actual | ${actual - expected} | $tolerance")
        assertEquals(expected, actual, tolerance)
    }
}
