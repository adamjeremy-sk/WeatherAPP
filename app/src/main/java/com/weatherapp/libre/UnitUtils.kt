package com.weatherapp.libre

import android.content.Context
import java.time.ZonedDateTime
import java.time.ZoneId
import java.util.Locale

object UnitUtils {

    fun formatTemp(context: Context, celsius: Double?, unitSystem: UnitSystem): String {
        if (celsius == null) return "——"
        return temperatureText(context, unitSystem, "${kotlin.math.round(inUnit(celsius, unitSystem)).toInt()}")
    }

    fun formatTempPrecise(context: Context, celsius: Double, unitSystem: UnitSystem): String =
        temperatureText(context, unitSystem, String.format(Locale.getDefault(), "%.1f", inUnit(celsius, unitSystem)))

    private fun inUnit(celsius: Double, unitSystem: UnitSystem): Double =
        if (unitSystem == UnitSystem.US_CUSTOMARY) celsius * 9 / 5 + 32 else celsius

    private fun temperatureText(context: Context, unitSystem: UnitSystem, degrees: String): String =
        context.getString(if (unitSystem == UnitSystem.US_CUSTOMARY) R.string.temperature_fahrenheit else R.string.temperature_celsius, degrees)

    fun shouldShowGusts(windKmh: Double?, gustKmh: Double?): Boolean {
        return gustKmh != null && (windKmh == null || gustKmh > windKmh + 3.0)
    }

    fun formatWindGusts(context: Context, windKmh: Double?, gustKmh: Double?, unitSystem: UnitSystem): String? {
        if (!shouldShowGusts(windKmh, gustKmh) || gustKmh == null) return null
        return speedText(context, gustKmh, unitSystem)
    }

    /** The wind with the compass letters of the phone's language. */
    fun formatWindSpeed(context: Context, kmh: Double?, unitSystem: UnitSystem, directionDeg: Double? = null): String {
        if (kmh == null) return "——"
        val speed = speedText(context, kmh, unitSystem)
        return if (directionDeg == null) speed else context.getString(R.string.wind_with_direction, speed, getDegreesToCompass(context, directionDeg))
    }

    private fun speedText(context: Context, kmh: Double, unitSystem: UnitSystem): String =
        if (unitSystem == UnitSystem.US_CUSTOMARY) {
            context.getString(R.string.speed_mph, "${kotlin.math.round(kmh * 0.621371).toInt()}")
        } else {
            context.getString(R.string.speed_kmh, "${kotlin.math.round(kmh).toInt()}")
        }

    fun formatHumidity(context: Context, percent: Int?): String = formatProbability(context, percent)

    fun formatCloudCover(context: Context, percent: Int?): String = formatProbability(context, percent)

    /** The UV index with its level in the phone's language. */
    fun formatUvIndex(context: Context, uv: Double?): String {
        if (uv == null) return "——"
        return context.getString(R.string.value_and_level, String.format(Locale.getDefault(), "%.1f", uv), context.getString(uvDescriptionRes(uv)))
    }

    fun formatVisibility(context: Context, meters: Double?, unitSystem: UnitSystem): String {
        if (meters == null) return "——"
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val miles = meters * 0.000621371
            context.getString(R.string.distance_mi, String.format(Locale.getDefault(), "%.1f", miles))
        } else {
            val km = meters / 1000.0
            context.getString(R.string.distance_km, String.format(Locale.getDefault(), "%.1f", km))
        }
    }

    fun formatPrecipitation(context: Context, mm: Double, unitSystem: UnitSystem): String {
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val inches = mm / 25.4
            context.getString(R.string.precipitation_in, String.format(Locale.getDefault(), "%.2f", inches))
        } else {
            context.getString(R.string.precipitation_mm, String.format(Locale.getDefault(), "%.1f", mm))
        }
    }

    fun formatPrecipitation(context: Context, mm: Double?, unitSystem: UnitSystem): String {
        if (mm == null || mm == 0.0) return "——"
        if (mm < 0.1) return context.getString(R.string.precipitation_trace)
        return formatPrecipitation(context, mm, unitSystem)
    }

    fun formatProbability(context: Context, prob: Int?): String {
        if (prob == null) return "——"
        return context.getString(R.string.value_percent, prob)
    }

    fun formatAqi(context: Context, aqi: Int?): String {
        return if (aqi != null) context.getString(R.string.value_and_level, "$aqi", context.getString(aqiDescriptionRes(aqi))) else "——"
    }

    private fun aqiDescriptionRes(aqi: Int): Int {
        return when (aqi) {
            in 0..50 -> R.string.aqi_good
            in 51..100 -> R.string.aqi_moderate
            in 101..150 -> R.string.aqi_sensitive
            in 151..200 -> R.string.aqi_unhealthy
            in 201..300 -> R.string.aqi_very_unhealthy
            else -> R.string.aqi_hazardous
        }
    }

    private fun uvDescriptionRes(uv: Double): Int {
        return when {
            uv < 3.0 -> R.string.uv_low
            uv < 6.0 -> R.string.uv_moderate
            uv < 8.0 -> R.string.uv_high
            uv < 11.0 -> R.string.uv_very_high
            else -> R.string.uv_extreme
        }
    }

    /** The compass letters in the phone's language: west is W in English and O in French. */
    fun getDegreesToCompass(context: Context, degrees: Double): String =
        context.resources.getStringArray(R.array.compass_letters)[compassIndex(degrees)]

    private fun compassIndex(degrees: Double): Int = (kotlin.math.round((degrees % 360) / 45.0)).toInt() % 8

    fun formatLocationTime(timezoneStr: String?, is24Hour: Boolean = false, nowInstant: java.time.Instant = java.time.Instant.now()): String {
        val zoneId = try {
            if (!timezoneStr.isNullOrEmpty()) java.time.ZoneId.of(timezoneStr) else java.time.ZoneId.systemDefault()
        } catch (e: Exception) {
            java.time.ZoneId.systemDefault()
        }
        val now = java.time.ZonedDateTime.ofInstant(nowInstant, zoneId)
        return now.format(timeFormatter(is24Hour))
    }
}
