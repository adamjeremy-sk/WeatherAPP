// The answers of the U.S. National Weather Service recorded on 2026-12-24, and made-up ones that differ from them in ids, times, event codes and two words.
package com.weatherapp.libre.alerts

import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.weatherapp.libre.rails.RepoRoot
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The files are described in docs/sources/nws-2026-12-24/README.md. */
internal object NwsRecordings {

    /** 16:47 to 16:49 UTC by the README. */
    val RECORDED_AT: Instant = Instant.parse("2026-12-24T16:48:00Z")

    fun answer(file: String): String = File(RepoRoot.find(), "docs/sources/nws-2026-12-24/$file.json").readText()

    private val alertsByFile = mutableMapOf<String, List<JsonObject>>()

    /** The alerts of [file], as new objects each time. */
    fun alerts(file: String): List<JsonObject> = alertsByFile
        .getOrPut(file) { JsonParser.parseString(answer(file)).asJsonObject.getAsJsonArray("features").map { it.asJsonObject } }
        .map { it.deepCopy() }

    /** A client for which the service gives [answer] to every request. */
    fun clientAnswering(answer: String): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(answer.toResponseBody()).build()
    }.build()

    /** An answer that lists [alerts], in the frame of the recorded answer without any. */
    fun answerWith(alerts: List<JsonObject>): String = JsonParser.parseString(answer("point_anchorage")).asJsonObject
        .apply { add("features", JsonArray().apply { alerts.forEach(::add) }) }.toString()

    /**
     * A message like the recorded one [index] of [file]. [follows] are named as current messages, [followsExpired] as those whose own time was over.
     *
     * Two words come from the service's documents, because no recording has them: [event], a name from its list of events, and [threat], the
     * highest damage threat (https://www.weather.gov/impacts/understanding), for the kind of storm that the event's name begins with.
     */
    fun message(
        file: String,
        index: Int = 0,
        id: String,
        sent: Instant,
        expires: Instant,
        ends: Instant?,
        follows: List<String> = emptyList(),
        followsExpired: List<String> = emptyList(),
        action: String? = null,
        significance: Char? = null,
        event: String? = null,
        threat: String? = null
    ): JsonObject {
        val alert = alerts(file)[index]
        val properties = alert.getAsJsonObject("properties")
        properties.addProperty("id", id)
        for (name in listOf("sent", "effective")) properties.addProperty(name, text(sent))
        properties.addProperty("expires", text(expires))
        properties.add("ends", if (ends == null) JsonNull.INSTANCE else JsonPrimitive(text(ends)))
        properties.add(
            "references",
            JsonArray().apply { for (old in follows) add(JsonObject().apply { addProperty("identifier", old) }) }
        )
        if (event != null) properties.addProperty("event", event)
        val parameters = properties.getAsJsonObject("parameters")
        if (threat != null) parameters.add(threatOf(properties.get("event").asString), JsonArray().apply { add(threat) })
        parameters.remove("expiredReferences")
        if (followsExpired.isNotEmpty()) {
            val names = followsExpired.joinToString(" ") { "w-nws.webmaster@noaa.gov,$it,2026-12-23T21:59:00-05:00" }
            parameters.add("expiredReferences", JsonArray().apply { add(names) })
        }
        if (action != null || significance != null) {
            val parts = parameters.getAsJsonArray("VTEC").single().asString.split(".").toMutableList()
            if (action != null) parts[1] = action
            if (significance != null) parts[4] = significance.toString()
            parameters.add("VTEC", JsonArray().apply { add(parts.joinToString(".")) })
        }
        return alert
    }

    private fun threatOf(event: String): String = when (event) {
        "Tornado Warning" -> "tornadoDamageThreat"
        "Flash Flood Warning" -> "flashFloodDamageThreat"
        "Severe Thunderstorm Warning" -> "thunderstormDamageThreat"
        else -> throw AssertionError("The service names no damage threat for $event")
    }

    /** The recorded [alert] with all its times moved by [shift]. */
    fun moved(alert: JsonObject, shift: Duration): JsonObject = alert.apply {
        val properties = getAsJsonObject("properties")
        for (name in listOf("sent", "effective", "onset", "expires", "ends")) {
            val time = (properties.get(name) as? JsonPrimitive)?.asString ?: continue
            properties.addProperty(name, text(OffsetDateTime.parse(time).toInstant() + shift))
        }
    }

    /** As the service writes a time, here always for Central Standard Time. */
    fun text(time: Instant): String = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(time.atOffset(ZoneOffset.ofHours(-6)))
}
