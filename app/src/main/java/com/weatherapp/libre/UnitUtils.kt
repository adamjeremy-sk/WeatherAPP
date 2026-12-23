package com.weatherapp.libre

import android.content.Context
import java.time.ZonedDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object UnitUtils {

    fun formatTemp(celsius: Double?, unitSystem: UnitSystem): String {
        if (celsius == null) return "——"
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val fahrenheit = celsius * 9 / 5 + 32
            "${kotlin.math.round(fahrenheit).toInt()}°F"
        } else {
            "${kotlin.math.round(celsius).toInt()}°C"
        }
    }

    fun formatTempPrecise(celsius: Double, unitSystem: UnitSystem): String {
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val fahrenheit = celsius * 9 / 5 + 32
            String.format(Locale.getDefault(), "%.1f°F", fahrenheit)
        } else {
            String.format(Locale.getDefault(), "%.1f°C", celsius)
        }
    }

    fun shouldShowGusts(windKmh: Double?, gustKmh: Double?): Boolean {
        return gustKmh != null && (windKmh == null || gustKmh > windKmh + 3.0)
    }

    fun formatWindGusts(windKmh: Double?, gustKmh: Double?, unitSystem: UnitSystem): String? {
        if (!shouldShowGusts(windKmh, gustKmh) || gustKmh == null) return null
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val gustMph = kotlin.math.round(gustKmh * 0.621371).toInt()
            "$gustMph mph"
        } else {
            val gustRounded = kotlin.math.round(gustKmh).toInt()
            "$gustRounded km/h"
        }
    }

    /** The wind with the compass letters of the phone's language. */
    fun formatWindSpeed(context: Context, kmh: Double?, unitSystem: UnitSystem, directionDeg: Double? = null): String =
        windText(kmh, unitSystem, directionDeg?.let { getDegreesToCompass(context, it) })

    /** The wind with English compass letters. */
    fun formatWindSpeed(kmh: Double?, unitSystem: UnitSystem, directionDeg: Double? = null): String =
        windText(kmh, unitSystem, directionDeg?.let { getDegreesToCompass(it) })

    private fun windText(kmh: Double?, unitSystem: UnitSystem, letters: String?): String {
        if (kmh == null) return "——"
        val dirText = if (letters != null) " $letters" else ""
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val mph = kotlin.math.round(kmh * 0.621371).toInt()
            "$mph mph$dirText"
        } else {
            val kmhRounded = kotlin.math.round(kmh).toInt()
            "$kmhRounded km/h$dirText"
        }
    }

    fun formatWindSpeedPrimary(kmh: Double?, unitSystem: UnitSystem, directionDeg: Double? = null): String {
        if (kmh == null) return "——"
        val dirText = if (directionDeg != null) " ${getDegreesToCompass(directionDeg)}" else ""
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val mph = kotlin.math.round(kmh * 0.621371).toInt()
            "$mph mph$dirText"
        } else {
            val kmhRounded = kotlin.math.round(kmh).toInt()
            "$kmhRounded km/h$dirText"
        }
    }

    fun formatHumidity(percent: Int?): String = formatProbability(percent)

    fun formatCloudCover(percent: Int?): String = formatProbability(percent)

    /** The UV index with its level in the phone's language. */
    fun formatUvIndex(context: Context, uv: Double?): String {
        if (uv == null) return "——"
        return String.format(Locale.getDefault(), "%.1f • %s", uv, context.getString(uvDescriptionRes(uv)))
    }

    /** The UV index with its level in English. */
    fun formatUvIndex(uv: Double?): String {
        if (uv == null) return "——"
        return String.format(Locale.getDefault(), "%.1f • %s", uv, getUvDescription(uv))
    }

    fun formatVisibility(meters: Double?, unitSystem: UnitSystem): String {
        if (meters == null) return "——"
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val miles = meters * 0.000621371
            String.format(Locale.getDefault(), "%.1f mi", miles)
        } else {
            val km = meters / 1000.0
            String.format(Locale.getDefault(), "%.1f km", km)
        }
    }

    fun formatPrecipitation(mm: Double, unitSystem: UnitSystem): String {
        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val inches = mm / 25.4
            String.format(Locale.getDefault(), "%.2f in", inches)
        } else {
            String.format(Locale.getDefault(), "%.1f mm", mm)
        }
    }

    fun formatPrecipitation(mm: Double?, unitSystem: UnitSystem): String {
        if (mm == null || mm == 0.0) return "——"
        if (mm < 0.1) return "Trace"
        return formatPrecipitation(mm, unitSystem)
    }

    fun formatProbability(prob: Int?): String {
        if (prob == null) return "——"
        return "$prob%"
    }

    fun formatCeiling(cloudCoverPct: Int, humidityPct: Int, unitSystem: UnitSystem): String {
        if (cloudCoverPct < 25) return "Unlimited"
        val estimatedCeilingMeters = (100 - humidityPct) * 125.0
        val boundedMeters = estimatedCeilingMeters.coerceIn(300.0, 12000.0)

        return if (unitSystem == UnitSystem.US_CUSTOMARY) {
            val feet = boundedMeters * 3.28084
            "${(kotlin.math.round(feet / 100.0) * 100).toInt()} ft"
        } else {
            "${(kotlin.math.round(boundedMeters / 100.0) * 100).toInt()} m"
        }
    }

    fun formatAqi(context: Context, aqi: Int?): String {
        return if (aqi != null) "$aqi • ${context.getString(aqiDescriptionRes(aqi))}" else "——"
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

    fun getUvDescription(uv: Double): String {
        return when {
            uv < 3.0 -> "Low"
            uv < 6.0 -> "Moderate"
            uv < 8.0 -> "High"
            uv < 11.0 -> "Very High"
            else -> "Extreme"
        }
    }

    /** The compass letters in the phone's language: west is W in English and O in French. */
    fun getDegreesToCompass(context: Context, degrees: Double): String =
        context.resources.getStringArray(R.array.compass_letters)[compassIndex(degrees)]

    /** The compass letters in English. */
    fun getDegreesToCompass(degrees: Double): String {
        val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return directions[compassIndex(degrees)]
    }

    private fun compassIndex(degrees: Double): Int = (kotlin.math.round((degrees % 360) / 45.0)).toInt() % 8

    fun formatLocationTime(timezoneStr: String?, is24Hour: Boolean = false, nowInstant: java.time.Instant = java.time.Instant.now()): String {
        val zoneId = try {
            if (!timezoneStr.isNullOrEmpty()) java.time.ZoneId.of(timezoneStr) else java.time.ZoneId.systemDefault()
        } catch (e: Exception) {
            java.time.ZoneId.systemDefault()
        }
        val now = java.time.ZonedDateTime.ofInstant(nowInstant, zoneId)
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        val formatter = java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.getDefault())
        return now.format(formatter)
    }
}
