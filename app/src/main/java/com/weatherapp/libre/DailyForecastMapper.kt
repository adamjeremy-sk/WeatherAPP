// Turns an Open-Meteo response into the list of days shown.
package com.weatherapp.libre

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The date it is in the response's own time zone (UTC if the zone is missing or unknown). */
private fun localToday(response: WeatherResponse, clock: Clock): LocalDate {
    val localZone = try {
        ZoneId.of(response.timezone ?: "UTC")
    } catch (e: Exception) {
        ZoneId.of("UTC")
    }
    return LocalDate.now(clock.withZone(localZone))
}

/** Position of [day] in `daily.time`, or -1 when the list does not have it. */
private fun indexOfDay(times: List<String>, day: LocalDate): Int =
    times.indexOfFirst { runCatching { LocalDate.parse(it) }.getOrNull() == day }

/** The weekday of [date] in the phone's language; empty when the date could not be parsed. */
private fun weekdayName(date: LocalDate?): String =
    date?.dayOfWeek?.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()).orEmpty()

/** Days from [today] to [date]; null when the date could not be parsed. */
private fun daysAhead(today: LocalDate, date: LocalDate?): Int? =
    date?.let { ChronoUnit.DAYS.between(today, it).toInt() }

/** Today's maximum and minimum; both null when the list does not have today. */
fun todayHighLow(response: WeatherResponse?, clock: Clock = Clock.systemUTC()): Pair<Double?, Double?> {
    val daily = response?.daily ?: return null to null
    val todayIdx = indexOfDay(daily.time.orEmpty(), localToday(response, clock))
    return daily.temperatureMax?.getOrNull(todayIdx) to daily.temperatureMin?.getOrNull(todayIdx)
}

fun WeatherRepository.processTodayForecast(
    response: WeatherResponse,
    latitude: Double,
    longitude: Double,
    datePattern: String,
    clock: Clock = Clock.systemUTC()
): DayForecast? {
    val daily = response.daily ?: return null
    val times = daily.time ?: return null
    if (times.isEmpty()) return null

    val nowLocal = localToday(response, clock)
    val todayIdx = indexOfDay(times, nowLocal).coerceAtLeast(0)

    val dateStr = times[todayIdx]
    val ownDate = try {
        LocalDate.parse(dateStr)
    } catch (e: Exception) {
        null
    }
    val parsedTodayDate = ownDate ?: nowLocal

    val formattedDate = try {
        val formatter = DateTimeFormatter.ofPattern(datePattern, Locale.getDefault())
        parsedTodayDate.format(formatter)
    } catch (e: Exception) {
        dateStr
    }

    val weatherCode = daily.weatherCode?.getOrNull(todayIdx)
    val tempMax = daily.temperatureMax?.getOrNull(todayIdx)
    val tempMin = daily.temperatureMin?.getOrNull(todayIdx)
    val uvIndex = daily.uvIndexMax?.getOrNull(todayIdx)
    val windSpeed = daily.windSpeedMax?.getOrNull(todayIdx)
    val windGusts = daily.windGustsMax?.getOrNull(todayIdx)
    val windDir = daily.windDirectionDominant?.getOrNull(todayIdx)
    val precipSum = daily.precipitationSum?.getOrNull(todayIdx)
    val rainSum = daily.rainSum?.getOrNull(todayIdx)
    val snowfallSum = daily.snowfallSum?.getOrNull(todayIdx)
    val precipProbMax = daily.precipitationProbabilityMax?.getOrNull(todayIdx)

    val weatherDescription = WeatherCodeUtils.getWeatherDescription(weatherCode)
    val current = response.current

    val elevation = response.elevation ?: 0.0
    val solarSummary = calculateSolarSummary(latitude, longitude, elevation, parsedTodayDate, response.timezone)

    return DayForecast(
        dateString = dateStr,
        dayOfWeek = weekdayName(ownDate),
        dayOffset = daysAhead(nowLocal, ownDate),
        index = todayIdx,
        formattedDate = formattedDate,
        weatherCode = weatherCode,
        weatherDescription = weatherDescription,
        iconEmoji = "",
        tempMax = tempMax,
        tempMin = tempMin,
        windSpeedMaxKmH = windSpeed,
        windGustsMaxKmH = windGusts,
        windDirectionDominant = windDir,
        uvIndexMax = uvIndex,
        humidityPct = current?.relativeHumidity?.toInt(),
        visibilityMeters = current?.visibilityMeters,
        cloudCoverPct = current?.cloudCoverPct?.toInt(),
        airQualityIndex = current?.airQualityIndex,
        solarSummary = solarSummary,
        precipitationSumMm = precipSum,
        rainSumMm = rainSum,
        snowfallSumMm = snowfallSum,
        precipitationProbabilityMax = precipProbMax
    )
}

fun WeatherRepository.processDailyForecast(
    response: WeatherResponse,
    latitude: Double,
    longitude: Double,
    datePattern: String,
    clock: Clock = Clock.systemUTC()
): List<DayForecast> {
    val daily = response.daily ?: return emptyList()
    val times = daily.time ?: return emptyList()
    if (times.isEmpty()) return emptyList()

    val nowLocal = localToday(response, clock)
    val resultList = mutableListOf<DayForecast>()

    for (i in times.indices) {
        val dateStr = times[i]
        val parsedDate = try {
            LocalDate.parse(dateStr)
        } catch (e: Exception) {
            null
        }

        if (parsedDate != null && parsedDate.isBefore(nowLocal)) {
            continue
        }

        val formattedDate = if (parsedDate != null) {
            val formatter = DateTimeFormatter.ofPattern(datePattern, Locale.getDefault())
            parsedDate.format(formatter)
        } else {
            dateStr
        }

        val weatherCode = daily.weatherCode?.getOrNull(i)
        val tempMax = daily.temperatureMax?.getOrNull(i)
        val tempMin = daily.temperatureMin?.getOrNull(i)
        // No code and no temperatures: the model's forecast has ended.
        if (weatherCode == null && tempMax == null && tempMin == null) break
        val uvIndex = daily.uvIndexMax?.getOrNull(i)
        val windSpeed = daily.windSpeedMax?.getOrNull(i)
        val windGusts = daily.windGustsMax?.getOrNull(i)
        val windDir = daily.windDirectionDominant?.getOrNull(i)
        val precipSum = daily.precipitationSum?.getOrNull(i)
        val rainSum = daily.rainSum?.getOrNull(i)
        val snowfallSum = daily.snowfallSum?.getOrNull(i)
        val precipProbMax = daily.precipitationProbabilityMax?.getOrNull(i)

        val weatherDescription = WeatherCodeUtils.getWeatherDescription(weatherCode)

        val dayDate = parsedDate ?: nowLocal
        val elevation = response.elevation ?: 0.0
        val solarSummary = calculateSolarSummary(latitude, longitude, elevation, dayDate, response.timezone)

        resultList.add(
            DayForecast(
                dateString = dateStr,
                dayOfWeek = weekdayName(parsedDate),
                dayOffset = daysAhead(nowLocal, parsedDate),
                index = i,
                formattedDate = formattedDate,
                weatherCode = weatherCode,
                weatherDescription = weatherDescription,
                iconEmoji = "",
                tempMax = tempMax,
                tempMin = tempMin,
                windSpeedMaxKmH = windSpeed,
                windGustsMaxKmH = windGusts,
                windDirectionDominant = windDir,
                uvIndexMax = uvIndex,
                humidityPct = response.current?.relativeHumidity?.toInt(),
                visibilityMeters = response.current?.visibilityMeters,
                cloudCoverPct = response.current?.cloudCoverPct?.toInt(),
                airQualityIndex = response.current?.airQualityIndex,
                solarSummary = solarSummary,
                precipitationSumMm = precipSum,
                rainSumMm = rainSum,
                snowfallSumMm = snowfallSum,
                precipitationProbabilityMax = precipProbMax
            )
        )
    }

    return resultList
}
