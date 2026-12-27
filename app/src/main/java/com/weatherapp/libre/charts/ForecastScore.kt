// How far the forecasts of the day before were from a thermometer.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/** Models that differ by less than this count as equal, in degrees. */
private const val EQUAL_WITHIN = 0.3

/**
 * Compares the hours from [from] to before [until] that the thermometer and every model have, so that all are measured by
 * the same ones. Null when they are less than three quarters of the hours.
 */
fun forecastScore(
    observed: Map<Instant, Double>,
    forecasts: Map<ForecastModel, Map<Instant, Double>>,
    from: Instant,
    until: Instant,
    days: Int
): Score? {
    val possible = Duration.between(from, until).toHours().toInt()
    val hours = observed.keys.filter { hour -> hour >= from && hour < until && forecasts.values.all { hour in it } }
    if (forecasts.isEmpty() || hours.isEmpty() || hours.size * 4 < possible * 3) return null
    val models = forecasts.map { (model, forecast) ->
        val differences = hours.map { forecast.getValue(it) - observed.getValue(it) }
        ModelError(model, differences.sumOf { abs(it) } / hours.size, differences.sum() / hours.size)
    }
    val best = models.minOf { it.meanAbsolute }
    val closest = models.filter { it.meanAbsolute - best < EQUAL_WITHIN }.map { it.model }.toSet()
    return Score(days, hours.size, possible, models, closest)
}
