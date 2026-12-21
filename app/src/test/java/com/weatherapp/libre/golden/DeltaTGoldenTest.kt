// Golden test: Delta T against observed values.
// Source: Table 2 of https://eclipse.gsfc.nasa.gov/SEcat5/deltat.html (Astronomical Almanac 2006, p. K9),
// saved in docs/sources/r2-reference/nasa_deltat.html.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.DeltaT
import org.junit.Assert.assertEquals
import org.junit.Test

class DeltaTGoldenTest {

    @Test
    fun deltaT_matchesObservedValues_1955to2005() {
        val tolerance = 0.5
        val observedSeconds = listOf(
            1955.0 to 31.1,
            1960.0 to 33.2,
            1965.0 to 35.7,
            1970.0 to 40.2,
            1975.0 to 45.5,
            1980.0 to 50.5,
            1985.0 to 54.3,
            1990.0 to 56.9,
            1995.0 to 60.8,
            2000.0 to 63.8,
            2005.0 to 64.7
        )
        for ((year, expected) in observedSeconds) {
            val actual = DeltaT.estimateSeconds(year)
            println("GOLDEN | Delta T $year (s) | $expected | $actual | ${actual - expected} | $tolerance")
            assertEquals("Delta T $year", expected, actual, tolerance)
        }
    }
}
