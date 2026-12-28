// Tests the rules of the score: the same hours for all, three quarters of them, and no winner by noise.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ForecastScoreTest {

    private val from = Instant.parse("2026-01-01T00:00:00Z")
    private val until = from.plusSeconds(100 * 3600)
    private fun hours(count: Int, value: Double) = (0 until count).associate { from.plusSeconds(it * 3600L) to value }

    private fun score(observed: Int, vararg forecasts: Pair<ForecastModel, Map<Instant, Double>>) =
        forecastScore(hours(observed, 0.0), mapOf(*forecasts), from, until, 7)

    @Test
    fun threeQuartersOfTheHoursAreEnoughAndOneLessIsNot() {
        assertEquals(75, score(75, ForecastModel.GEM to hours(100, 1.0))!!.hours)
        assertNull(score(74, ForecastModel.GEM to hours(100, 1.0)))
    }

    @Test
    fun anHourThatOneModelLacksCountsForNone() {
        val result = score(100, ForecastModel.GEM to hours(100, 1.0), ForecastModel.CMA_GFS to hours(77, 2.0))!!
        assertEquals(77, result.hours)
        assertEquals(100, result.possibleHours)
        assertNull(score(100, ForecastModel.GEM to hours(100, 1.0), ForecastModel.CMA_GFS to hours(74, 2.0)))
    }

    @Test
    fun warmerAndColderCancelInTheMeanDifferenceOnly() {
        val forecast = hours(100, 2.0).mapValues { if (it.key.epochSecond % 7200 == 0L) 2.0 else -2.0 }
        val error = score(100, ForecastModel.GEM to forecast)!!.models.single()
        assertEquals(2.0, error.meanAbsolute, 1e-9)
        assertEquals(0.0, error.meanDifference, 1e-9)
    }

    @Test
    fun modelsNearerThanThreeTenthsOfADegreeAreEqual() {
        val result = score(
            100, ForecastModel.GEM to hours(100, 1.0), ForecastModel.GFS to hours(100, -1.29), ForecastModel.ECMWF to hours(100, 1.31)
        )!!
        assertEquals(setOf(ForecastModel.GEM, ForecastModel.GFS), result.closest)
    }
}
