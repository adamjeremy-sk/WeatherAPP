// Reads the U.S. Naval Observatory rise/set/twilight files for the golden tests.
// Source: https://aa.usno.navy.mil/api/rstt/oneday, retrieved 2026-12-21 (src/test/resources/golden/usno-rstt/README.md).
package com.weatherapp.libre.golden

import com.google.gson.JsonParser
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

object UsnoRiseSet {

    const val BEGIN_CIVIL_TWILIGHT = "Begin Civil Twilight"
    const val END_CIVIL_TWILIGHT = "End Civil Twilight"

    const val RISE = "Rise"
    const val SET = "Set"

    /** [elevationMeters] is the elevation the prompt of gate R2.4 names, 0 for most cities. The published times are for sea level. */
    data class City(
        val name: String,
        val latitudeDegrees: Double,
        val longitudeDegrees: Double,
        val zone: ZoneId,
        val elevationMeters: Double = 0.0
    )

    /** One published time; the Naval Observatory rounds it to the minute. */
    data class PublishedEvent(val phenomenon: String, val instantUtc: Instant)

    /** One file: a city and a UT day. [text] is the file as published; the events are its entries that carry a time. */
    data class Page(
        val city: City,
        val dateUtc: LocalDate,
        val text: String,
        val sunEvents: List<PublishedEvent>,
        val moonEvents: List<PublishedEvent>
    )

    private val CITIES = listOf(
        City("ottawa", 45.4215, -75.6972, ZoneId.of("America/Toronto"), elevationMeters = 70.0),
        City("halifax", 44.6488, -63.5752, ZoneId.of("America/Halifax")),
        City("vancouver", 49.2827, -123.1207, ZoneId.of("America/Vancouver")),
        City("calgary", 51.0447, -114.0719, ZoneId.of("America/Edmonton"), elevationMeters = 1045.0),
        City("sydney", -33.8688, 151.2093, ZoneId.of("Australia/Sydney")),
        City("quito", -0.1807, -78.4678, ZoneId.of("America/Guayaquil"), elevationMeters = 2850.0),
        City("reykjavik", 64.1466, -21.9426, ZoneId.of("Atlantic/Reykjavik"))
    )

    private val DATES_UTC = listOf(
        LocalDate.of(2026, 3, 20),
        LocalDate.of(2026, 6, 21),
        LocalDate.of(2026, 11, 12),
        LocalDate.of(2026, 12, 21)
    )

    /** All 28 files. Throws when one is missing or is not for the city and day its name says. */
    fun loadAll(): List<Page> = CITIES.flatMap { city -> DATES_UTC.map { date -> load(city, date) } }

    private fun load(city: City, dateUtc: LocalDate): Page {
        val path = "/golden/usno-rstt/usno_rstt_${city.name}_$dateUtc.json"
        val stream = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing resource $path" }
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }

        val root = JsonParser.parseString(text).asJsonObject
        val coordinates = root.getAsJsonObject("geometry").getAsJsonArray("coordinates").map { it.asDouble }
        check(coordinates == listOf(city.longitudeDegrees, city.latitudeDegrees)) { "$path is for $coordinates" }
        val data = root.getAsJsonObject("properties").getAsJsonObject("data")
        val fileDate = LocalDate.of(data["year"].asInt, data["month"].asInt, data["day"].asInt)
        check(fileDate == dateUtc) { "$path is for $fileDate" }
        check(data["tz"].asDouble == 0.0) { "$path is not in UT" }

        fun events(body: String) = data.getAsJsonArray(body).map { it.asJsonObject }
            .filterNot { it["time"].isJsonNull }
            .map {
                val time = LocalTime.parse(it["time"].asString)
                PublishedEvent(it["phen"].asString, dateUtc.atTime(time).toInstant(ZoneOffset.UTC))
            }
        return Page(city, dateUtc, text, events("sundata"), events("moondata"))
    }
}
