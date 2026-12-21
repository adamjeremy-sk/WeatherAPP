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

    data class City(val name: String, val latitudeDegrees: Double, val longitudeDegrees: Double, val zone: ZoneId)

    /** One published time; the Naval Observatory rounds it to the minute. */
    data class SunEvent(val phenomenon: String, val instantUtc: Instant)

    /** One file: a city and a UT day. [text] is the file as published; [sunEvents] are its Sun entries that carry a time. */
    data class Page(val city: City, val dateUtc: LocalDate, val text: String, val sunEvents: List<SunEvent>)

    private val CITIES = listOf(
        City("ottawa", 45.4215, -75.6972, ZoneId.of("America/Toronto")),
        City("halifax", 44.6488, -63.5752, ZoneId.of("America/Halifax")),
        City("vancouver", 49.2827, -123.1207, ZoneId.of("America/Vancouver")),
        City("calgary", 51.0447, -114.0719, ZoneId.of("America/Edmonton")),
        City("sydney", -33.8688, 151.2093, ZoneId.of("Australia/Sydney")),
        City("quito", -0.1807, -78.4678, ZoneId.of("America/Guayaquil")),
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

        val sunEvents = data.getAsJsonArray("sundata").map { it.asJsonObject }
            .filterNot { it["time"].isJsonNull }
            .map {
                val time = LocalTime.parse(it["time"].asString)
                SunEvent(it["phen"].asString, dateUtc.atTime(time).toInstant(ZoneOffset.UTC))
            }
        return Page(city, dateUtc, text, sunEvents)
    }
}
