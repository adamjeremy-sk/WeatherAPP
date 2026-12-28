package com.weatherapp.libre

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object HourlyMapper {

    /** The hours of the forecast; its times are local ones, written in [WeatherResponse.zoneOfTimes]. */
    fun mapHourly(response: WeatherResponse): List<HourlyForecast> {
        val zone = response.zoneOfTimes()
        last?.let { if (it.hourly === response.hourly && it.zone == zone) return it.hours }
        return mapRawHourly(response.hourly, zone).also { last = Mapped(response.hourly, zone, it) }
    }

    /** The page asks some times in a row for the hours of one forecast. */
    private class Mapped(val hourly: HourlyData?, val zone: ZoneId, val hours: List<HourlyForecast>)

    @Volatile
    private var last: Mapped? = null

    /** The hour that contains [moment]; null when the forecast does not reach it, also when it lists the hour without values. */
    fun hourAt(response: WeatherResponse, moment: Instant): HourlyForecast? = mapHourly(response).hourAt(moment)

    /** The cloud cover of each hour, from 0 to 1; null when the forecast has none. */
    fun hourlyCloudCover(response: WeatherResponse): Map<Instant, Double>? =
        mapHourly(response).mapNotNull { hour -> hour.cloudCover?.let { hour.time to it / 100.0 } }.toMap().ifEmpty { null }

    fun mapRawHourly(hourlyData: HourlyData?, zoneOfTimes: ZoneId): List<HourlyForecast> {
        val times = hourlyData?.time ?: return emptyList()
        val temps = hourlyData.temperature2m
        val apparentTemps = hourlyData.apparentTemperature
        val precipProbs = hourlyData.precipitationProbability
        val precips = hourlyData.precipitation
        val weatherCodes = hourlyData.weatherCode
        val windSpeeds = hourlyData.windSpeed10m
        val windGusts = hourlyData.windGusts10m
        val windDirs = hourlyData.windDirection10m
        val humidities = hourlyData.relativeHumidity2m
        val dewPoints = hourlyData.dewPoint2m
        val cloudCovers = hourlyData.cloudCover
        val visibilities = hourlyData.visibility
        val uvIndices = hourlyData.uvIndex

        val result = mutableListOf<HourlyForecast>()
        for (i in times.indices) {
            val timeStr = times[i]
            val instant = parseForecastTime(timeStr, zoneOfTimes) ?: continue

            result.add(
                HourlyForecast(
                    time = instant,
                    temperature = temps?.getOrNull(i),
                    apparentTemperature = apparentTemps?.getOrNull(i),
                    precipitationProbability = precipProbs?.getOrNull(i),
                    precipitation = precips?.getOrNull(i),
                    weatherCode = weatherCodes?.getOrNull(i),
                    windSpeed = windSpeeds?.getOrNull(i),
                    windGusts = windGusts?.getOrNull(i),
                    windDirection = windDirs?.getOrNull(i),
                    humidity = humidities?.getOrNull(i),
                    dewPoint = dewPoints?.getOrNull(i),
                    cloudCover = cloudCovers?.getOrNull(i),
                    visibility = visibilities?.getOrNull(i),
                    uvIndex = uvIndices?.getOrNull(i)
                )
            )
        }
        return result
    }

    /**
     * The rows of 36 hours, from the one whose hour contains [now], which need not begin at a full hour of UTC. When there
     * is none, from the next one after it, and no row is "now".
     */
    fun build36HourList(
        forecasts: List<HourlyForecast>,
        now: Instant,
        zoneId: ZoneId
    ): List<HourlyListItem> {
        if (forecasts.isEmpty()) return emptyList()

        val startIndex = forecasts.indexOfFirst { it.time.plus(1, ChronoUnit.HOURS) > now }
        if (startIndex == -1) return emptyList()

        val sliced = forecasts.subList(startIndex, (startIndex + 36).coerceAtMost(forecasts.size))
        if (sliced.isEmpty()) return emptyList()

        val items = mutableListOf<HourlyListItem>()

        items.add(HourlyListItem.DayDivider(sliced[0].time.atZone(zoneId).toLocalDate()))

        for (i in sliced.indices) {
            val item = sliced[i]
            val localZdt = item.time.atZone(zoneId)

            if (i > 0) {
                val prevLocalZdt = sliced[i - 1].time.atZone(zoneId)
                if (localZdt.toLocalDate() != prevLocalZdt.toLocalDate()) {
                    items.add(HourlyListItem.DayDivider(localZdt.toLocalDate()))
                }
            }

            items.add(
                HourlyListItem.HourRow(
                    forecast = item,
                    isCurrentHour = i == 0 && item.time <= now
                )
            )
        }

        if (sliced.size < 36) {
            items.add(HourlyListItem.HorizonFooter)
        }

        return items
    }
}

/** The hour of this forecast that contains [moment]; null when there is none, or one without values. */
fun List<HourlyForecast>.hourAt(moment: Instant): HourlyForecast? =
    find { it.time <= moment && it.time.plus(1, ChronoUnit.HOURS) > moment }?.takeIf { it.temperature != null || it.weatherCode != null }
