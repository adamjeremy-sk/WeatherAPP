// The real-time readings of a Canadian airport from Environment Canada (SWOB), and how their messages become the hours of a day.
package com.weatherapp.libre.charts

import com.google.gson.JsonObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal object SwobReadings {

    /** An answer holds no more messages than this. */
    private const val MOST_IN_AN_ANSWER = 1500

    /** The wind over two minutes: that over ten is mostly missing. */
    private const val VALUES = "air_temp,avg_wnd_spd_10m_pst2mts,avg_wnd_dir_10m_pst2mts,max_wnd_gst_spd_10m_pst10mts,pcpn_amt_pst1hr"

    fun url(airportId: String, from: Instant, to: Instant): String =
        "https://api.weather.gc.ca/collections/swob-realtime/items?f=json&limit=$MOST_IN_AN_ANSWER&skipGeometry=true" +
            "&properties=obs_date_tm,$VALUES,url" +
            "&datetime=${from.truncatedTo(ChronoUnit.SECONDS)}/${to.truncatedTo(ChronoUnit.SECONDS)}&icao_stn_id-value=$airportId"

    /** Whether there were more messages than fit the answer. */
    fun isCut(answer: JsonObject): Boolean = (answer.get("numberMatched")?.asInt ?: 0) > answer.getAsJsonArray("features").size()

    /** One hour has several messages: of the machine, of a person, and corrections of these. */
    class Message(val time: Instant, private val values: JsonObject) {

        /** The end of its address tells the kinds apart: -AUTO, -MAN, -MAN-COR1. The later correction counts more. */
        val rank: Int = KIND.find(values.get("url")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty())?.let { kind ->
            val correction = kind.groupValues[2].toIntOrNull() ?: 0
            if (correction > 0) MANUAL + correction else if (kind.groupValues[1] == "MAN") MANUAL else AUTOMATIC
        } ?: 0

        /** A value can be null or not there at all. */
        fun number(name: String): Double? =
            values.get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble
    }

    private val KIND = Regex("""-(AUTO|MAN)(?:-COR(\d+))?-swob""")
    private const val AUTOMATIC = 1
    private const val MANUAL = 2

    fun messages(answer: JsonObject): List<Message> = answer.getAsJsonArray("features").map { feature ->
        val values = feature.asJsonObject.getAsJsonObject("properties")
        Message(Instant.parse(values.get("obs_date_tm").asString), values)
    }

    /**
     * The hours of [date] up to [now]. Each has the values of the messages on the hour, or, if there is none, of those nearest to it
     * within 20 minutes: of several each value of a correction before one of a person before one of the machine.
     */
    fun day(messages: List<Message>, date: LocalDate, zone: ZoneId, now: Instant): DayReadings {
        val byTime = messages.groupBy { it.time }.mapValues { (_, of) -> of.sortedByDescending { it.rank } }
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val hours = generateSequence(date.atStartOfDay(zone).toInstant()) { it + Duration.ofHours(1) }.takeWhile { it < end && it <= now }
        return DayReadings(hours.mapNotNull { hour -> hourOf(byTime, hour) }.toList())
    }

    private fun hourOf(byTime: Map<Instant, List<Message>>, hour: Instant): HourValues? {
        fun distance(time: Instant) = Duration.between(time, hour).abs()
        val near = byTime.keys.filter { distance(it) <= AirportReadings.NEAR && byTime.getValue(it).any { m -> m.number("air_temp") != null } }
        val messages = byTime.getValue(near.minByOrNull(::distance) ?: return null)
        fun value(name: String) = messages.firstNotNullOfOrNull { it.number(name) }
        return HourValues(
            time = hour,
            temperature = value("air_temp"),
            precipitationMm = value("pcpn_amt_pst1hr"),
            windKmh = value("avg_wnd_spd_10m_pst2mts"),
            gustKmh = value("max_wnd_gst_spd_10m_pst10mts"),
            windDirection = value("avg_wnd_dir_10m_pst2mts")
        )
    }
}
