package com.weatherapp.libre

import android.content.Context
import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import java.time.Instant
import java.time.LocalDate

@Keep
enum class UnitSystem {
    METRIC,
    US_CUSTOMARY
}

@Keep
data class LocationItem(
    val id: Long = 0L,
    val name: String,
    val admin1: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double = 0.0
) {
    val displayName: String
        get() {
            return when {
                !admin1.isNullOrBlank() -> "$name, $admin1"
                !country.isNullOrBlank() -> "$name, $country"
                else -> name
            }
        }

    /** Region and country, or the coordinates when neither is known. */
    fun regionAndCountryText(context: Context): String =
        listOfNotNull(admin1, country).filter { it.isNotBlank() }.joinToString(", ")
            .ifEmpty { context.getString(R.string.place_coordinates, "$latitude", "$longitude") }
}

@Keep
data class GeocodingResponse(
    val results: List<GeocodingResult>?
)

@Keep
data class GeocodingResult(
    val id: Long,
    val name: String,
    val admin1: String? = null,
    /** The number of [admin1], the same in every language. */
    @SerializedName("admin1_id") val admin1Id: Long? = null,
    val country: String? = null,
    @SerializedName("country_code") val countryCode: String? = null,
    val latitude: Double?,
    val longitude: Double?,
    val elevation: Double? = 0.0
)

@Keep
data class AirQualityResponse(
    val current: AirQualityCurrent?
)

@Keep
data class AirQualityCurrent(
    @SerializedName("us_aqi")
    val usAqi: Int?
)

@Keep
data class WeatherResponse(
    @SerializedName("latitude")
    val latitude: Double,
    @SerializedName("longitude")
    val longitude: Double,
    @SerializedName("elevation")
    val elevation: Double? = 0.0,
    @SerializedName("timezone")
    val timezone: String?,
    @SerializedName("current")
    val current: CurrentData?,
    @SerializedName("daily")
    val daily: DailyData?,
    @SerializedName("hourly")
    var hourly: HourlyData? = null,
    @SerializedName("fetched_at_epoch_millis")
    var fetchedAtEpochMillis: Long = 0L,
    @SerializedName("source_model_name")
    var sourceModelName: String = "",
    /** The offset that all times of this answer have; missing in files of versions up to 0.9.0. See [zoneOfTimes]. */
    @SerializedName("utc_offset_seconds")
    val utcOffsetSeconds: Int? = null,
    /** Set by the app when values came from best match; null when none did, and in files of versions up to 0.11.0. */
    @SerializedName("filled_from_best_match")
    var filledFromBestMatch: FilledFromBestMatch? = null
)

@Keep
data class CurrentData(
    @SerializedName("temperature_2m")
    var temperature: Double?,
    @SerializedName("relative_humidity_2m")
    var relativeHumidity: Double?,
    @SerializedName("apparent_temperature")
    var apparentTemperature: Double?,
    @SerializedName("weather_code")
    var weatherCode: Int?,
    @SerializedName("is_day")
    var isDay: Int?,
    @SerializedName("wind_speed_10m")
    var windSpeed: Double?,
    @SerializedName("wind_direction_10m")
    var windDirection: Double?,
    @SerializedName("wind_gusts_10m")
    var windGusts: Double? = null,
    @SerializedName("visibility")
    var visibilityMeters: Double?,
    @SerializedName("uv_index")
    var uvIndex: Double?,
    @SerializedName("cloud_cover")
    var cloudCoverPct: Double?,
    var airQualityIndex: Int? = null
)

@Keep
data class DailyData(
    @SerializedName("time")
    var time: List<String>?,
    @SerializedName("weather_code")
    var weatherCode: List<Int?>?,
    @SerializedName("temperature_2m_max")
    var temperatureMax: List<Double?>?,
    @SerializedName("temperature_2m_min")
    var temperatureMin: List<Double?>?,
    @SerializedName("sunrise")
    var sunrise: List<String?>?,
    @SerializedName("sunset")
    var sunset: List<String?>?,
    @SerializedName("uv_index_max")
    var uvIndexMax: List<Double?>?,
    @SerializedName("wind_speed_10m_max")
    var windSpeedMax: List<Double?>?,
    @SerializedName("wind_gusts_10m_max")
    var windGustsMax: List<Double?>? = null,
    @SerializedName("wind_direction_10m_dominant")
    var windDirectionDominant: List<Double?>? = null,
    @SerializedName("precipitation_sum")
    var precipitationSum: List<Double?>? = null,
    @SerializedName("rain_sum")
    var rainSum: List<Double?>? = null,
    @SerializedName("snowfall_sum")
    var snowfallSum: List<Double?>? = null,
    @SerializedName("precipitation_probability_max")
    var precipitationProbabilityMax: List<Int?>? = null
)

@Keep
data class HourlyData(
    @SerializedName("time")
    var time: List<String>? = null,
    @SerializedName("temperature_2m")
    var temperature2m: List<Double?>? = null,
    @SerializedName("apparent_temperature")
    var apparentTemperature: List<Double?>? = null,
    @SerializedName("precipitation_probability")
    var precipitationProbability: List<Int?>? = null,
    @SerializedName("precipitation")
    var precipitation: List<Double?>? = null,
    @SerializedName("weather_code")
    var weatherCode: List<Int?>? = null,
    @SerializedName("wind_speed_10m")
    var windSpeed10m: List<Double?>? = null,
    @SerializedName("wind_gusts_10m")
    var windGusts10m: List<Double?>? = null,
    @SerializedName("wind_direction_10m")
    var windDirection10m: List<Double?>? = null,
    @SerializedName("relative_humidity_2m")
    var relativeHumidity2m: List<Int?>? = null,
    @SerializedName("dew_point_2m")
    var dewPoint2m: List<Double?>? = null,
    @SerializedName("cloud_cover")
    var cloudCover: List<Int?>? = null,
    @SerializedName("visibility")
    var visibility: List<Double?>? = null,
    @SerializedName("uv_index")
    var uvIndex: List<Double?>? = null
)

data class HourlyForecast(
    val time: Instant,
    val temperature: Double? = null,
    val apparentTemperature: Double? = null,
    val precipitationProbability: Int? = null,
    val precipitation: Double? = null,
    val weatherCode: Int? = null,
    val windSpeed: Double? = null,
    val windGusts: Double? = null,
    val windDirection: Double? = null,
    val humidity: Int? = null,
    val dewPoint: Double? = null,
    val cloudCover: Int? = null,
    val visibility: Double? = null,
    val uvIndex: Double? = null,
    var isExpanded: Boolean = false
)

sealed class HourlyListItem {
    data class HourRow(
        val forecast: HourlyForecast,
        val isCurrentHour: Boolean = false,
        val isNight: Boolean = false
    ) : HourlyListItem()

    data class DayDivider(
        val date: LocalDate
    ) : HourlyListItem()

    /** The model's hourly data ends before the list does. */
    data object HorizonFooter : HourlyListItem()
}

data class SolarDaySummary(
    val sunrise: Instant? = null,
    val sunset: Instant? = null,
    val sunriseAzimuthDegrees: Int? = null,
    val sunsetAzimuthDegrees: Int? = null,
    val morningGoldenHourStart: Instant? = null,
    val morningGoldenHourEnd: Instant? = null,
    val eveningGoldenHourStart: Instant? = null,
    val eveningGoldenHourEnd: Instant? = null,
    val morningBlueHourStart: Instant? = null,
    val morningBlueHourEnd: Instant? = null,
    val eveningBlueHourStart: Instant? = null,
    val eveningBlueHourEnd: Instant? = null,
    val solarNoonElevationDegrees: Int? = null,
    val daylightDurationMinutes: Long? = null
)

data class DayForecast(
    val dateString: String,
    val dayOfWeek: String,
    val formattedDate: String,
    val weatherCode: Int?,
    /** Not filled: `WeatherCodeUtils.getWeatherDescription` has the words for [weatherCode]. */
    val weatherDescription: String = "",
    val iconEmoji: String,
    val tempMax: Double?,
    val tempMin: Double?,
    val windSpeedMaxKmH: Double?,
    val windGustsMaxKmH: Double? = null,
    val windDirectionDominant: Double? = null,
    val uvIndexMax: Double?,
    val humidityPct: Int?,
    val visibilityMeters: Double?,
    val cloudCoverPct: Int?,
    val airQualityIndex: Int?,
    val solarSummary: SolarDaySummary? = null,
    val precipitationSumMm: Double? = null,
    val rainSumMm: Double? = null,
    val snowfallSumMm: Double? = null,
    val precipitationProbabilityMax: Int? = null,
    var isExpanded: Boolean = false,
    /** 0 today, 1 tomorrow, n days ahead; null when the date could not be parsed. */
    val dayOffset: Int? = null,
    /** Position in the model's list, for "Day N". */
    val index: Int = 0
) {
    val isToday: Boolean
        get() = dayOffset == 0

    val date: LocalDate
        get() = try {
            LocalDate.parse(dateString)
        } catch (e: Exception) {
            LocalDate.now()
        }
}
