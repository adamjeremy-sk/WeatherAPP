// The requests of the charts to api.weather.gc.ca: a station's hours and days, and the records of an area.
package com.weatherapp.libre.charts

import com.google.gson.JsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import java.time.ZoneOffset

internal object EcccCharts {

    private const val BASE = "https://api.weather.gc.ca/collections"

    // One day more than asked for, so that the last one is whole.
    private fun period(from: LocalDate, to: LocalDate) = "datetime=$from/${to.plusDays(1)}"

    fun hourlyUrl(stationId: String, from: LocalDate, to: LocalDate) =
        "$BASE/climate-hourly/items?f=json&limit=1500&CLIMATE_IDENTIFIER=$stationId&${period(from, to)}"

    fun dailyUrl(stationId: String, from: LocalDate, to: LocalDate) =
        "$BASE/climate-daily/items?f=json&limit=100&CLIMATE_IDENTIFIER=$stationId&${period(from, to)}"

    fun recordsUrl(areaId: String) = "$BASE/ltce-temperature/items?f=json&limit=400&VIRTUAL_CLIMATE_ID=$areaId"

    /** Every day's high and low that the station has, of the newest 27 years: more would not fit one answer. */
    fun historyUrl(stationId: String) =
        "$BASE/climate-daily/items?f=json&limit=10000&CLIMATE_IDENTIFIER=$stationId&datetime=1999-01-01/2025-12-31" +
            "&properties=LOCAL_DATE,MAX_TEMPERATURE,MIN_TEMPERATURE&skipGeometry=true"

    fun history(answer: JsonObject): Map<LocalDate, StationAdjustment.StationDay> = properties(answer).associate { p ->
        localDate(p) to StationAdjustment.StationDay(p.number("MAX_TEMPERATURE"), p.number("MIN_TEMPERATURE"))
    }

    /** The station's days: the date is that of its local standard time, also in summer. */
    fun readings(hourly: JsonObject, daily: JsonObject): Map<LocalDate, DayReadings> {
        val hours = properties(hourly).map { p ->
            localDate(p) to HourValues(
                time = LocalDateTime.parse(p.get("UTC_DATE").asString).toInstant(ZoneOffset.UTC),
                temperature = p.number("TEMP"),
                precipitationMm = p.number("PRECIP_AMOUNT"),
                windKmh = p.number("WIND_SPEED")
            )
        }.filter { (_, h) -> h.temperature != null || h.precipitationMm != null || h.windKmh != null }
            .groupBy({ it.first }, { it.second })
        val days = days(daily)
        return (hours.keys + days.keys).associateWith { DayReadings(hours[it].orEmpty().sortedBy { h -> h.time }, days[it]) }
    }

    fun days(daily: JsonObject): Map<LocalDate, DayValues> =
        properties(daily).map { p ->
            DayValues(
                date = localDate(p),
                temperatureMax = p.number("MAX_TEMPERATURE"),
                temperatureMin = p.number("MIN_TEMPERATURE"),
                precipitationMm = p.number("TOTAL_PRECIPITATION"),
                rainMm = p.number("TOTAL_RAIN"),
                snowCm = p.number("TOTAL_SNOW"),
                gustMaxKmh = p.number("SPEED_MAX_GUST")
            )
        }.filter { it != DayValues(it.date) }.associateBy { it.date }

    fun records(answer: JsonObject): Map<MonthDay, RecordDay> = properties(answer).associate { p ->
        MonthDay.of(p.get("LOCAL_MONTH").asInt, p.get("LOCAL_DAY").asInt) to RecordDay(
            high = p.number("RECORD_HIGH_MAX_TEMP"),
            highYear = p.number("RECORD_HIGH_MAX_TEMP_YR")?.toInt(),
            low = p.number("RECORD_LOW_MIN_TEMP"),
            lowYear = p.number("RECORD_LOW_MIN_TEMP_YR")?.toInt()
        )
    }

    private fun properties(answer: JsonObject) =
        answer.getAsJsonArray("features").map { it.asJsonObject.getAsJsonObject("properties") }

    private fun localDate(p: JsonObject) = LocalDate.parse(p.get("LOCAL_DATE").asString.take(10))

    private fun JsonObject.number(name: String): Double? = get(name)?.takeIf { !it.isJsonNull }?.asDouble
}
