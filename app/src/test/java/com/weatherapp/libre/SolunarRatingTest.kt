// Tests the scale of the solunar rating: a straight line from new and full moon to the quarters, two bonuses and four words.
// Source of the scale: the prompt of gate R5.4 (audit L4). It is for a tradition, not a measurement, so no golden value exists.
package com.weatherapp.libre

import com.weatherapp.libre.lunar.LunarCalculator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

class SolunarRatingTest {

    private companion object {
        const val AT_NEW_AND_FULL_MOON = 80.0
        const val AT_THE_QUARTERS = 35.0

        /** The rating is a whole number. */
        const val ROUNDING = 0.5 + 1e-9
        val BONUSES = listOf(0, 10, 20)
        val WORDS = listOf("Poor", "Fair", "Good", "Excellent")
    }

    private val zone = ZoneId.of("America/Regina")
    private val regina = LocationItem(name = "Regina", latitude = 50.4452, longitude = -104.6189)

    private val year: List<SolunarDaySummary> by lazy {
        val dates = (0 until 365L).map { LocalDate.of(2026, 1, 1).plusDays(it) }
        runBlocking { SolunarManager().calculateSolunarForecast(dates, zone, regina) }
    }

    /** 0 at new and full moon, 1 at the quarters, by the Moon's angle from the Sun at noon. */
    private fun distanceFromNewOrFullMoon(date: LocalDate): Double {
        val angle = LunarCalculator.phaseAt(date.atTime(12, 0).atZone(zone).toInstant()).phaseAngleDegrees
        return listOf(0.0, 180.0, 360.0).minOf { abs(angle - it) } / 90.0
    }

    @Test
    fun regina2026_everyWordOccurs() {
        val days = WORDS.associateWith { word -> year.count { it.ratingLabel == word } }
        println("SOLUNAR | Regina 2026, days of each word | $days | lowest ${year.minOf { it.rating }}, highest ${year.maxOf { it.rating }}")
        assertEquals("days with one of the four words", year.size, days.values.sum())
        assertTrue("$days", days.values.all { it > 0 })
    }

    @Test
    fun regina2026_everyRatingIsThePhasePartAndABonus() {
        val misses = year.mapNotNull { day ->
            val phasePart = AT_NEW_AND_FULL_MOON - (AT_NEW_AND_FULL_MOON - AT_THE_QUARTERS) * distanceFromNewOrFullMoon(day.date)
            val bonus = day.rating - phasePart
            "${day.date} | ${day.rating} | %.2f".format(phasePart).takeIf { BONUSES.none { abs(bonus - it) <= ROUNDING } }
        }
        assertTrue("${misses.size} ratings off the scale:\n" + misses.take(40).joinToString("\n"), misses.isEmpty())
    }

    /** The days whose noon is nearest to a new or full moon rate higher than every day whose noon is nearest to a quarter. */
    @Test
    fun regina2026_newAndFullMoonRateAboveTheQuarters() {
        val days = year.windowed(3).map { days -> days to days.map { distanceFromNewOrFullMoon(it.date) } }
        val newAndFull = days.filter { (_, d) -> d[1] < d[0] && d[1] < d[2] }.map { it.first[1] }
        val quarters = days.filter { (_, d) -> d[1] > d[0] && d[1] > d[2] }.map { it.first[1] }
        for ((name, list) in listOf("new and full moon" to newAndFull, "quarters" to quarters)) {
            println("SOLUNAR | $name | ${list.groupingBy { it.ratingLabel }.eachCount()} | ${list.map { "${it.date} ${it.rating}" }}")
        }
        assertTrue("${newAndFull.size} new and full moons, ${quarters.size} quarters", newAndFull.size >= 24 && quarters.size >= 24)
        assertTrue(newAndFull.minOf { it.rating } > quarters.maxOf { it.rating })
    }

    @Test
    fun theLimitsOfTheWords() {
        for (day in year) {
            val word = WORDS[listOf(40, 60, 80).count { day.rating >= it }]
            assertEquals("${day.date} ${day.rating}", word, day.ratingLabel)
        }
    }
}
