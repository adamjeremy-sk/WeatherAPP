// Golden test: the periodic terms of the Moon's phase times in Kotlin against their source file, row by row.
// Source: Jean Meeus, Astronomical Algorithms, 2nd ed., ch. 49, as transcribed in the astronomia package (copyright 2013
// Sonia Keys, 2016 commenthol; MIT licence); src/test/resources/golden/moonphase.src.js is a byte-for-byte copy of
// docs/sources/r2-reference/astronomia-tests/moonphase.src.js.
// One number differs on purpose: the constant of the first additional term is 299.77 in the book; the file has 299.7.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.MoonPhaseTerms
import org.junit.Assert.assertEquals
import org.junit.Test

class MoonPhaseTableGoldenTest {

    private companion object {
        const val PERIODIC_ROWS = 25
        const val ADDITIONAL_ROWS = 14
        const val FIRST_CONSTANT_IN_FILE = 299.7
        const val FIRST_CONSTANT_IN_BOOK = 299.77

        val PERIODIC_ROW = Regex("""(\S+) \* sin\((.*)\)((?: \* E)*)(?: \+)?""")
        val COEFFICIENT_INDEX = Regex("""c\[(\d+)]""")
        val ADDITIONAL_ROW =
            Regex("""this\.A\[(\d+)] = ([\d.]+) \* D2R \+ ([\d.]+) \* D2R \* k(?: - [\d.]+ \* T \* T)?""")
        val FACTOR_BEFORE_BRACKETS = Regex("""(\d+) \* \((.*)\)""")
        val ANGLE = Regex("""([+-]?) ?(?:(\d+) \* )?(M_|M|F|Ω) ?""")
    }

    /** [coefficient] is a number, or c[i] where the new and the full moon share the row. */
    private class SourceRow(val coefficient: String, val multiples: List<Int>, val ePower: Int)

    private val source: String by lazy {
        val path = "/golden/moonphase.src.js"
        checkNotNull(javaClass.getResourceAsStream(path)) { "Missing resource $path" }
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun textBetween(start: String, end: String): String {
        check(source.split(start).size == 2) { "Not exactly once in the file: $start" }
        return source.substringAfter(start).substringBefore(end)
    }

    private fun coefficients(name: String): List<Double> =
        textBetween("const $name = [", "]").split(",").map { it.trim().toDouble() }

    /** The multiples of M', M, F and Omega in an argument such as "2 * (M_ - F)" or "M_ + M - 2 * F". */
    private fun multiples(argument: String): List<Int> {
        val bracketed = FACTOR_BEFORE_BRACKETS.matchEntire(argument)
        val factor = bracketed?.groupValues?.get(1)?.toInt() ?: 1
        val sum = bracketed?.groupValues?.get(2) ?: argument
        val angles = ANGLE.findAll(sum).toList()
        check(angles.joinToString("") { it.value } == sum) { "Not understood: $argument" }
        return listOf("M_", "M", "F", "Ω").map { name ->
            angles.filter { it.groupValues[3] == name }.sumOf {
                val multiple = it.groupValues[2].ifEmpty { "1" }.toInt()
                factor * if (it.groupValues[1] == "-") -multiple else multiple
            }
        }
    }

    private fun periodicRows(function: String): List<SourceRow> =
        textBetween("\n  $function {", "\n  }").substringAfter("return (\n").substringBefore("\n    )").lines().map { line ->
            val match = checkNotNull(PERIODIC_ROW.matchEntire(line.trim())) { "Not understood: $line" }
            val (coefficient, argument, eFactors) = match.destructured
            SourceRow(coefficient, multiples(argument), eFactors.count { it == 'E' })
        }

    private fun assertEqualsSource(label: String, rows: List<SourceRow>, days: List<Double>, terms: List<MoonPhaseTerms.PhaseTerm>) {
        assertEquals("$label: rows in the file", PERIODIC_ROWS, rows.size)
        assertEquals("$label: coefficients in the file", PERIODIC_ROWS, days.size)
        assertEquals("$label: rows in Kotlin", PERIODIC_ROWS, terms.size)
        terms.forEachIndexed { i, term ->
            val row = "$label row ${i + 1}"
            assertEquals("$row: multiples of M', M, F, Omega", rows[i].multiples, listOf(term.mDash, term.m, term.f, term.omega))
            assertEquals("$row: power of E", rows[i].ePower, term.ePower)
            assertEquals("$row: coefficient", days[i], term.days, 0.0)
        }
        println("GOLDEN | $label | ${terms.size} rows equal")
    }

    @Test
    fun newAndFullMoon_equalTheSource() {
        val rows = periodicRows("nfc(c)")
        val indices = rows.map { COEFFICIENT_INDEX.matchEntire(it.coefficient)?.groupValues?.get(1)?.toInt() }
        assertEquals("Order of the coefficients in the file", (0 until PERIODIC_ROWS).toList(), indices)

        assertEqualsSource("New moon", rows, coefficients("nc"), MoonPhaseTerms.NEW_MOON)
        assertEqualsSource("Full moon", rows, coefficients("fc"), MoonPhaseTerms.FULL_MOON)
    }

    @Test
    fun quarters_equalTheSource() {
        val rows = periodicRows("flc()")
        assertEqualsSource("Quarters", rows, rows.map { it.coefficient.toDouble() }, MoonPhaseTerms.QUARTER)
    }

    @Test
    fun additionalTerms_equalTheSource() {
        val rows = source.lines().map { it.trim() }.filter { it.startsWith("this.A[") }.map { line ->
            checkNotNull(ADDITIONAL_ROW.matchEntire(line)) { "Not understood: $line" }.destructured.toList()
        }
        val days = coefficients("ac")
        assertEquals("Order in the file", (0 until ADDITIONAL_ROWS).toList(), rows.map { it[0].toInt() })
        assertEquals("Coefficients in the file", ADDITIONAL_ROWS, days.size)
        assertEquals("Rows in Kotlin", ADDITIONAL_ROWS, MoonPhaseTerms.ADDITIONAL.size)
        assertEquals("First constant in the file", FIRST_CONSTANT_IN_FILE, rows[0][1].toDouble(), 0.0)

        MoonPhaseTerms.ADDITIONAL.forEachIndexed { i, term ->
            val constant = if (i == 0) FIRST_CONSTANT_IN_BOOK else rows[i][1].toDouble()
            assertEquals("Additional row ${i + 1}: constant", constant, term.constantDeg, 0.0)
            assertEquals("Additional row ${i + 1}: rate", rows[i][2].toDouble(), term.degPerLunation, 0.0)
            assertEquals("Additional row ${i + 1}: coefficient", days[i], term.days, 0.0)
        }
        println("GOLDEN | Additional terms | ${MoonPhaseTerms.ADDITIONAL.size} rows equal")
    }
}
