// Golden test: the Moon's position against a worked example.
// Source: Jean Meeus, Astronomical Algorithms, 2nd ed., Example 47.a (pp. 342-343); longitude before nutation,
// latitude, distance and parallax also in docs/sources/r2-reference/astronomia-tests/moonposition.test.js and
// docs/sources/meeus-ch47/README.md. Right ascension and declination are p. 343; the Orchestrator recomputed them
// from the book's longitude, latitude and obliquity (23.440636 deg) and got the same six decimals.
// Tolerances: the app's nutation is the short series, good to 0.5", hence 0.001 deg where nutation takes part.
// The longitude before nutation and the latitude contain no nutation: 0.000001 deg, the last digit the book prints.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.AstronomyMath
import com.weatherapp.libre.lunar.LunarPosition
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MeeusMoonGoldenTest {

    private class Golden(val name: String, val expected: Double, val actual: Double, val tolerance: Double)

    @Test
    fun moonPosition_example47a() {
        val jdeTT = 2448724.5
        val moon = LunarPosition.compute(jdeTT)
        val nutationDeg = AstronomyMath.nutationAndObliquity(jdeTT).nutationInLongitudeDeg

        val goldens = listOf(
            Golden("longitude before nutation (deg)", 133.162655, moon.apparentLongitudeDeg - nutationDeg, 0.000001),
            Golden("apparent longitude (deg)", 133.167265, moon.apparentLongitudeDeg, 0.001),
            Golden("latitude (deg)", -3.229126, moon.latitudeDeg, 0.000001),
            Golden("distance (km)", 368409.7, moon.distanceKm, 0.1),
            Golden("horizontal parallax (deg)", 0.991990, moon.horizontalParallaxDeg, 0.00001),
            Golden("right ascension (deg)", 134.688470, moon.raDeg, 0.001),
            Golden("declination (deg)", 13.768368, moon.decDeg, 0.001)
        )

        val misses = mutableListOf<String>()
        for (golden in goldens) {
            val difference = golden.actual - golden.expected
            val line = "47.a ${golden.name} | ${golden.expected} | ${golden.actual} | $difference | ${golden.tolerance}"
            println("GOLDEN | $line")
            if (!(abs(difference) <= golden.tolerance)) misses.add(line)
        }
        assertTrue("Outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
    }
}
