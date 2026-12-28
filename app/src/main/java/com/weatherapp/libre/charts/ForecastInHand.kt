// The forecast of the main page as the charts have it, so that they have something to draw before any service answers.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.HourlyMapper
import com.weatherapp.libre.WeatherResponse
import java.time.LocalDate
import java.time.format.DateTimeParseException

fun WeatherResponse.asSeries(model: ForecastModel): ModelSeries = ModelSeries(
    model,
    HourlyMapper.mapHourly(this).map { hour ->
        HourValues(
            time = hour.time, temperature = hour.temperature, precipitationMm = hour.precipitation,
            precipitationProbability = hour.precipitationProbability?.toDouble(),
            windKmh = hour.windSpeed, gustKmh = hour.windGusts, windDirection = hour.windDirection
        )
    },
    daysInHand()
)

private fun WeatherResponse.daysInHand(): List<DayValues> {
    val daily = daily ?: return emptyList()
    return daily.time.orEmpty().mapIndexedNotNull { i, time ->
        val date = try {
            LocalDate.parse(time)
        } catch (e: DateTimeParseException) {
            return@mapIndexedNotNull null
        }
        DayValues(
            date = date, temperatureMax = daily.temperatureMax?.getOrNull(i), temperatureMin = daily.temperatureMin?.getOrNull(i),
            precipitationMm = daily.precipitationSum?.getOrNull(i), snowCm = daily.snowfallSum?.getOrNull(i),
            windMaxKmh = daily.windSpeedMax?.getOrNull(i), gustMaxKmh = daily.windGustsMax?.getOrNull(i)
        )
    }
}
