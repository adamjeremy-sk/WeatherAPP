// The readings of an airport from aviationweather.gov (METAR and SPECI), and how they become the hours of a day.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal object AirportReadings {

    /** How far from an hour the reading for it may be. */
    val NEAR: Duration = Duration.ofMinutes(20)

    /** An answer holds no more readings than this, the newest ones: with this many, older ones may be missing. */
    const val MOST_IN_AN_ANSWER = 400

    private const val KMH_PER_KNOT = 1.852
    private const val MM_PER_INCH = 25.4

    /** How the service writes rain too little to measure, in inches. */
    private const val TRACE = 0.005

    /** The group of a U.S. report's remarks that gives the temperature in tenths. */
    private val TENTHS = Regex("""\sRMK\s.*\bT[01]\d{3}([01]\d{3})?\b""")

    /** The [hours] before [end]; without an end, before now. */
    fun url(stationId: String, hours: Long, end: Instant?): String =
        "https://aviationweather.gov/api/data/metar?ids=$stationId&format=json&hours=$hours" +
            (end?.let { "&date=${it.truncatedTo(ChronoUnit.SECONDS)}" } ?: "")

    class Reading(val time: Instant, private val values: JsonObject) {
        val isRoutine get() = values.get("metarType")?.asString == "METAR"

        /** Null for a value that is not there or is no number, as the wind direction "VRB". */
        private fun number(name: String): Double? =
            values.get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble

        val temperature get() = number("temp")
        val wind get() = number("wspd")?.times(KMH_PER_KNOT)
        val gust get() = number("wgst")?.times(KMH_PER_KNOT)
        val windDirection get() = number("wdir")

        /** Of the hour before; only U.S. stations give it. */
        val precipitation get() = number("precip")?.let { if (it == TRACE) 0.0 else it * MM_PER_INCH }

        val isWholeDegrees get() = !TENTHS.containsMatchIn(values.get("rawOb")?.asString.orEmpty())
    }

    fun readings(answer: JsonArray): List<Reading> = answer.map { element ->
        val values = element.asJsonObject
        Reading(Instant.ofEpochSecond(values.get("obsTime").asLong), values)
    }

    /**
     * The hours of [date] up to [now], each with the reading nearest to it within 20 minutes; of two as near, the METAR.
     * The rain is that of a METAR: a special report has only a part of the hour.
     */
    fun day(readings: List<Reading>, date: LocalDate, zone: ZoneId, now: Instant): DayReadings {
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val starts = generateSequence(date.atStartOfDay(zone).toInstant()) { it + Duration.ofHours(1) }
            .takeWhile { it < end && it <= now }
        val hours = starts.mapNotNull { hour ->
            val near = readings.filter { Duration.between(it.time, hour).abs() <= NEAR }
                .sortedWith(compareBy<Reading> { Duration.between(it.time, hour).abs() }.thenBy { !it.isRoutine })
            val reading = near.firstOrNull { it.temperature != null } ?: return@mapNotNull null
            HourValues(
                time = hour,
                temperature = reading.temperature,
                precipitationMm = near.filter { it.isRoutine }.firstNotNullOfOrNull { it.precipitation },
                windKmh = reading.wind,
                gustKmh = reading.gust,
                windDirection = reading.windDirection,
                isWholeDegrees = reading.isWholeDegrees
            )
        }.toList()
        return DayReadings(hours)
    }

    private const val HOURS_FOR_A_DAY = 20

    /** Highest and lowest of the hourly readings of a day; null with fewer than 20 hours. */
    fun fromHours(date: LocalDate, hours: List<HourValues>): DayValues? {
        val temperatures = hours.mapNotNull { it.temperature }
        if (temperatures.size < HOURS_FOR_A_DAY) return null
        return DayValues(
            date = date,
            temperatureMax = temperatures.max(),
            temperatureMin = temperatures.min(),
            windMaxKmh = hours.mapNotNull { it.windKmh }.maxOrNull(),
            gustMaxKmh = hours.mapNotNull { it.gustKmh }.maxOrNull(),
            isWholeDegrees = hours.all { it.isWholeDegrees }
        )
    }
}
