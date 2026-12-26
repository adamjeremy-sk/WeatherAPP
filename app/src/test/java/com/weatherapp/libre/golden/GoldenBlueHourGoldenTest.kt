// Golden test: golden and blue hour of 77 dates in the far north on which the Sun turns inside the limits of at least one of them.
// Source: an independent model with the formulas of the NOAA Solar Calculator (src/test/resources/golden/golden-blue-hours/README.md).
// Tolerance: 60 s, from the prompt of gate R6.5.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarPhase
import com.weatherapp.libre.solar.SolarRiseSetSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class GoldenBlueHourGoldenTest {

    private companion object {
        const val TOLERANCE_SECONDS = 60.0
        const val DATES_IN_FILE = 77
    }

    private class Day(line: String) {
        private val cells = line.split(" ")
        val name = "${cells[0]} ${cells[4]}"
        val observer = Observer(cells[1].toDouble(), cells[2].toDouble())
        val zone: ZoneId = ZoneId.of(cells[3])
        val date: LocalDate = LocalDate.parse(cells[4])
        val times: List<Instant?> = cells.drop(5).map { cell -> cell.takeIf { it != "-" }?.let { Instant.parse(it) } }
    }

    private val days: List<Day> = javaClass.getResource("/golden/golden-blue-hours/hours.txt")!!.readText().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { Day(it) }

    private fun differs(expected: Instant?, actual: Instant?): Boolean {
        if (expected == null || actual == null) return expected != actual
        return Math.abs(Duration.between(expected, actual).toMillis() / 1000.0) > TOLERANCE_SECONDS
    }

    @Test
    fun goldenAndBlueHour_areThoseOfTheIndependentModel() {
        val names = listOf("golden morning", "golden evening", "blue morning", "blue evening").flatMap { listOf("$it start", "$it end") }
        val misses = mutableListOf<String>()
        assertEquals("Dates in the file", DATES_IN_FILE, days.size)
        for (day in days) {
            val lighting = SolarRiseSetSolver.solve(day.date, day.zone, day.observer)
            val phases: List<SolarPhase?> =
                listOf(lighting.morningGoldenHour, lighting.eveningGoldenHour, lighting.morningBlueHour, lighting.eveningBlueHour)
            val actual = phases.flatMap { listOf(it?.startInstantUtc, it?.endInstantUtc) }
            assertEquals("${day.name}: times in the line", names.size, day.times.size)
            for ((index, name) in names.withIndex()) {
                if (differs(day.times[index], actual[index])) misses.add("${day.name} $name | ${day.times[index]} | ${actual[index]}")
            }
        }
        assertTrue("${misses.size} outside the tolerance:\n" + misses.take(40).joinToString("\n"), misses.isEmpty())
    }
}
