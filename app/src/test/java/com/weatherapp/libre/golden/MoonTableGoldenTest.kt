// Golden test: the periodic terms of the Moon in Kotlin against their source files, number by number.
// Source: docs/sources/meeus-ch47/table_47A_longitude_distance.csv and table_47B_latitude.csv: Tables 47.A and 47.B of
// Jean Meeus, Astronomical Algorithms, 2nd ed., as transcribed in the astronomia package (README.md in that folder).
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.LunarPeriodicTerms
import com.weatherapp.libre.rails.RepoRoot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class MoonTableGoldenTest {

    private companion object {
        const val ROW_COUNT = 60
        /** D, M, M' and F. */
        const val ARGUMENT_COUNT = 4
    }

    private fun assertEqualsCsv(fileName: String, columnCount: Int, table: Array<IntArray>) {
        val csvRows = File(RepoRoot.find(), "docs/sources/meeus-ch47/$fileName").readLines()
            .drop(1) // the column names
            .filter { it.isNotBlank() }
            .map { line -> line.split(",").map { it.trim().toInt() } }
        assertEquals("$fileName: rows in the file", ROW_COUNT, csvRows.size)
        assertEquals("$fileName: rows in Kotlin", ROW_COUNT, table.size)
        assertEquals("$fileName: distinct arguments", ROW_COUNT, table.map { it.take(ARGUMENT_COUNT) }.toSet().size)

        csvRows.forEachIndexed { row, expected ->
            assertEquals("$fileName row ${row + 1}: columns in the file", columnCount, expected.size)
            assertEquals("$fileName row ${row + 1}: columns in Kotlin", columnCount, table[row].size)
            expected.forEachIndexed { column, number ->
                assertEquals("$fileName row ${row + 1}, column ${column + 1}", number, table[row][column])
            }
        }
        println("GOLDEN | $fileName | ${csvRows.size} rows of $columnCount numbers equal")
    }

    @Test
    fun longitudeAndDistance_equalTable47A() {
        assertEqualsCsv("table_47A_longitude_distance.csv", 6, LunarPeriodicTerms.LONGITUDE_AND_DISTANCE)
    }

    @Test
    fun latitude_equalsTable47B() {
        assertEqualsCsv("table_47B_latitude.csv", 5, LunarPeriodicTerms.LATITUDE)
    }
}
