// Golden test: the Moon's and the Sun's geocentric position against the NASA/JPL ephemeris at 15 instants, 2000 to 2036.
// Source: NASA/JPL Horizons API (DE441), run 2026-12-21; src/test/resources/golden/horizons_moon.txt and horizons_sun.txt
// are byte-for-byte copies of the files of the same name in docs/sources/r2-reference/.
// Tolerances: Jean Meeus, Astronomical Algorithms, 2nd ed.: ch. 47 gives 10" in the Moon's longitude and 4" in its
// latitude; ch. 25 gives 0.01 deg for the low-accuracy Sun.
// Distances, 60 km and 0.0001 au: set above the measured maxima, 42.3 km and 5.1e-5 au, because the series are truncated.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.LunarPosition
import com.weatherapp.libre.lunar.SolarPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.IEEErem
import kotlin.math.abs

class JplHorizonsGoldenTest {

    private companion object {
        const val ROW_COUNT = 15
        const val KM_PER_AU = 149597870.7
        const val ARCSECONDS_PER_DEGREE = 3600.0
        const val MOON_LONGITUDE_TOLERANCE_ARCSEC = 10.0
        const val MOON_LATITUDE_TOLERANCE_ARCSEC = 4.0
        const val MOON_DISTANCE_TOLERANCE_KM = 60.0
        const val SUN_LONGITUDE_TOLERANCE_DEG = 0.01
        const val SUN_DISTANCE_TOLERANCE_AU = 0.0001
    }

    private class Row(val jdeTT: Double, val distanceAu: Double, val longitudeDeg: Double, val latitudeDeg: Double)

    /** Prints every difference, keeps the largest of each quantity and collects those outside the tolerance. */
    private class Comparison(private val body: String) {
        val misses = mutableListOf<String>()
        private val largest = linkedMapOf<String, Double>()

        fun check(row: Row, quantity: String, difference: Double, tolerance: Double) {
            val line = "$body ${row.jdeTT} $quantity | $difference | $tolerance"
            println("GOLDEN | $line")
            largest[quantity] = maxOf(largest[quantity] ?: 0.0, abs(difference))
            if (!(abs(difference) <= tolerance)) misses.add(line)
        }

        fun assertNoMisses() {
            largest.forEach { (quantity, difference) -> println("GOLDEN | $body largest $quantity | $difference") }
            assertTrue("Outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
        }
    }

    /** Columns: JDTT, two empty ones, distance (au), range rate (km/s), ObsEcLon and ObsEcLat (deg, of date). */
    private fun load(fileName: String, target: String): List<Row> {
        val path = "/golden/$fileName"
        val stream = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing resource $path" }
        val lines = stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
        check(lines.any { it.startsWith("Target body name: $target ") }) { "$path is not for the $target" }
        val rows = lines.subList(lines.indexOf("\$\$SOE") + 1, lines.indexOf("\$\$EOE")).map { line ->
            val columns = line.split(",").map { it.trim() }
            Row(columns[0].toDouble(), columns[3].toDouble(), columns[5].toDouble(), columns[6].toDouble())
        }
        assertEquals("$path: rows", ROW_COUNT, rows.size)
        return rows
    }

    private fun longitudeDifferenceDeg(actual: Double, expected: Double): Double = (actual - expected).IEEErem(360.0)

    @Test
    fun moon_matchesHorizons() {
        val comparison = Comparison("Moon")
        for (row in load("horizons_moon.txt", "Moon")) {
            val moon = LunarPosition.compute(row.jdeTT)
            val longitude = longitudeDifferenceDeg(moon.apparentLongitudeDeg, row.longitudeDeg) * ARCSECONDS_PER_DEGREE
            val latitude = (moon.latitudeDeg - row.latitudeDeg) * ARCSECONDS_PER_DEGREE
            comparison.check(row, "longitude (arcsec)", longitude, MOON_LONGITUDE_TOLERANCE_ARCSEC)
            comparison.check(row, "latitude (arcsec)", latitude, MOON_LATITUDE_TOLERANCE_ARCSEC)
            comparison.check(row, "distance (km)", moon.distanceKm - row.distanceAu * KM_PER_AU, MOON_DISTANCE_TOLERANCE_KM)
        }
        comparison.assertNoMisses()
    }

    @Test
    fun sun_matchesHorizons() {
        val comparison = Comparison("Sun")
        for (row in load("horizons_sun.txt", "Sun")) {
            val sun = SolarPosition.compute(row.jdeTT)
            val longitude = longitudeDifferenceDeg(sun.apparentLongitudeDeg, row.longitudeDeg)
            comparison.check(row, "longitude (deg)", longitude, SUN_LONGITUDE_TOLERANCE_DEG)
            comparison.check(row, "distance (au)", sun.distanceAu - row.distanceAu, SUN_DISTANCE_TOLERANCE_AU)
        }
        comparison.assertNoMisses()
    }
}
