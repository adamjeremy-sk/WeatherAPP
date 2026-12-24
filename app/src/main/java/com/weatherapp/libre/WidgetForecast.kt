// Says which stored forecast a widget draws, and which temperature and weather code of it stand for the present.
package com.weatherapp.libre

import java.time.Duration
import java.time.Instant

/** How long after the fetch the measured values stand for the present. */
private val MEASURED_COUNTS_FOR = Duration.ofHours(1)

/** How long after its fetch the forecast of the chosen model goes before a newer one of another model. */
private val CHOSEN_COUNTS_FOR = Duration.ofHours(24)

/**
 * The forecast of the chosen [model] when it was fetched in the last 24 hours and reaches the hour of [now]; else the
 * newest of any model that reaches it; else as the app's screens do, which name the model that they show and so keep
 * [WeatherRepository.getLastForecast].
 */
fun WeatherRepository.getWidgetForecast(
    place: LocationItem,
    model: ForecastModel,
    preferences: LocationPreferences,
    now: Instant
): WeatherResponse? {
    fun stored(ofModel: ForecastModel) = getCachedForecast(place.latitude, place.longitude, ofModel, preferences)
    fun reachesNow(response: WeatherResponse) = HourlyMapper.hourAt(response, now) != null

    val chosen = stored(model)
    if (chosen != null && Duration.between(chosen.fetchedAt, now) < CHOSEN_COUNTS_FOR && reachesNow(chosen)) return chosen
    return ForecastModel.entries.mapNotNull(::stored).filter(::reachesNow).maxByOrNull { it.fetchedAtEpochMillis }
        ?: getLastForecast(place, model, preferences)
}

/**
 * Temperature and weather code for [now]: those measured when the forecast was fetched, for an hour; then, and when no
 * temperature was measured, what it says about this hour, when that has a temperature; else the measured ones, within that
 * hour or on the date of the fetch at the place. A measured temperature without a code takes that of this hour. Null when
 * there is none of these.
 */
fun presentWeather(response: WeatherResponse, now: Instant): Pair<Double?, Int?>? {
    val hour = HourlyMapper.hourAt(response, now)
    val temperature = response.current?.temperature
    val code = response.current?.weatherCode
    val measured = temperature to (code ?: hour?.weatherCode?.takeIf { temperature != null })
    val isWithinTheHour = Duration.between(response.fetchedAt, now) < MEASURED_COUNTS_FOR
    if (isWithinTheHour && temperature != null) return measured
    if (hour?.temperature != null) return hour.temperature to hour.weatherCode
    return measured.takeIf { isWithinTheHour || response.dateAtPlace(response.fetchedAt) == response.dateAtPlace(now) }
}
