// The requests of the charts to Open-Meteo, and how their answers are read.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.weatherapp.libre.ForecastModel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

internal object OpenMeteoCharts {

    private fun place(latitude: Double, longitude: Double) = "latitude=$latitude&longitude=$longitude&timezone=auto"

    private const val DAILY =
        "&daily=temperature_2m_max,temperature_2m_min,precipitation_sum,snowfall_sum,wind_speed_10m_max,wind_gusts_10m_max"

    /** The model's own days of the past alone, for a month. */
    fun pastDaysUrl(latitude: Double, longitude: Double, model: ForecastModel, pastDays: Long): String =
        "https://api.open-meteo.com/v1/forecast?${place(latitude, longitude)}$DAILY" +
            "&past_days=$pastDays&forecast_days=1&models=${model.openMeteoKey}"

    fun modelUrl(latitude: Double, longitude: Double, model: ForecastModel): String =
        "https://api.open-meteo.com/v1/forecast?${place(latitude, longitude)}" +
            "&hourly=temperature_2m,apparent_temperature,precipitation,precipitation_probability,rain,snowfall," +
            "wind_speed_10m,wind_gusts_10m,wind_direction_10m,weather_code,is_day" +
            DAILY +
            "&past_days=7&forecast_days=16&models=${model.openMeteoKey}"

    fun previousUrl(latitude: Double, longitude: Double, model: ForecastModel, pastDays: Long): String =
        "https://previous-runs-api.open-meteo.com/v1/forecast?${place(latitude, longitude)}" +
            "&hourly=temperature_2m_previous_day1,precipitation_previous_day1,wind_speed_10m_previous_day1" +
            "&models=${model.openMeteoKey}&past_days=$pastDays&forecast_days=1"

    fun archiveUrl(latitude: Double, longitude: Double, firstYear: Int, lastYear: Int): String =
        "https://archive-api.open-meteo.com/v1/archive?${place(latitude, longitude)}" +
            "&start_date=$firstYear-01-01&end_date=$lastYear-12-31" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_sum" +
            // One model for all years: without this the service changes models around 2017.
            "&models=era5_seamless"

    /** The hours and days of an answer of the forecast service, by the date at [zone]. */
    fun model(answer: JsonObject, zone: ZoneId): Map<LocalDate, DayReadings> {
        val hours = hours(answer) { values, i ->
            HourValues(
                time = values.time,
                temperature = values.number("temperature_2m", i),
                precipitationMm = values.number("precipitation", i),
                rainMm = values.number("rain", i),
                snowCm = values.number("snowfall", i),
                precipitationProbability = values.number("precipitation_probability", i),
                windKmh = values.number("wind_speed_10m", i),
                gustKmh = values.number("wind_gusts_10m", i),
                windDirection = values.number("wind_direction_10m", i)
            )
        }.groupBy { it.time.atZone(zone).toLocalDate() }
        val days = days(answer)
        return (hours.keys + days.keys).associateWith { DayReadings(hours[it].orEmpty(), days[it]) }
    }

    fun days(answer: JsonObject): Map<LocalDate, DayValues> {
        val daily = answer.getAsJsonObject("daily")
        return daily.getAsJsonArray("time").mapIndexed { i, time ->
            val date = LocalDate.parse(time.asString)
            fun number(name: String) = daily.getAsJsonArray(name).numberAt(i)
            date to DayValues(
                date = date,
                temperatureMax = number("temperature_2m_max"),
                temperatureMin = number("temperature_2m_min"),
                precipitationMm = number("precipitation_sum"),
                snowCm = number("snowfall_sum"),
                windMaxKmh = number("wind_speed_10m_max"),
                gustMaxKmh = number("wind_gusts_10m_max")
            )
        }.toMap()
    }

    /** What was forecast the day before, by the date at [zone]; hours without a value are left out. */
    fun previous(answer: JsonObject, zone: ZoneId): Map<LocalDate, DayReadings> = hours(answer) { values, i ->
        HourValues(
            time = values.time,
            temperature = values.number("temperature_2m_previous_day1", i),
            precipitationMm = values.number("precipitation_previous_day1", i),
            windKmh = values.number("wind_speed_10m_previous_day1", i)
        )
    }.filter { it.temperature != null || it.precipitationMm != null || it.windKmh != null }
        .groupBy { it.time.atZone(zone).toLocalDate() }
        .mapValues { DayReadings(it.value) }

    private class Hour(val time: java.time.Instant, private val hourly: JsonObject) {
        fun number(name: String, i: Int): Double? = hourly.getAsJsonArray(name)?.numberAt(i)
    }

    /** The times of an answer are local ones, all with the one offset that it names. */
    private fun hours(answer: JsonObject, read: (Hour, Int) -> HourValues): List<HourValues> {
        val offset = ZoneOffset.ofTotalSeconds(answer.get("utc_offset_seconds").asInt)
        val hourly = answer.getAsJsonObject("hourly")
        return hourly.getAsJsonArray("time").mapIndexed { i, time ->
            read(Hour(LocalDateTime.parse(time.asString).toInstant(offset), hourly), i)
        }
    }

    fun JsonArray.numberAt(i: Int): Double? = if (i < size() && !get(i).isJsonNull) get(i).asDouble else null
}
