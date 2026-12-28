// Test helper: the recorded answers of the services, served by address, and a clock that only the test moves.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.weatherapp.libre.rails.RepoRoot
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Collections
import java.util.zip.GZIPInputStream

fun fixture(name: String): String {
    val file = File(RepoRoot.find(), "app/src/test/resources/charts/$name")
    return if (name.endsWith(".gz")) GZIPInputStream(file.inputStream()).use { it.reader().readText() } else file.readText()
}

/** The moment of the recordings: 2026-12-27, 16:01 in Regina. */
val recordedAt: Instant = Instant.parse("2026-12-27T22:01:00Z")

val regina = ChartPlace(50.45, -104.62, "CA", 579.0, ZoneId.of("America/Regina"))
val rosetown = ChartPlace(51.565, -107.924, "CA", 588.0, ZoneId.of("America/Regina"))
val bismarck = ChartPlace(46.81, -100.78, "US", 514.0, ZoneId.of("America/Chicago"))
val berlin = ChartPlace(52.52, 13.41, "DE", 38.0, ZoneId.of("Europe/Berlin"))

/** No airport within reach and at its height. */
val lhasa = ChartPlace(29.65, 91.1, "CN", 3650.0, ZoneId.of("Asia/Shanghai"))

private const val NOTHING = """{"features":[]}"""

class FakeServices {
    var now: Instant = recordedAt
    val pauses: MutableList<Duration> = Collections.synchronizedList(mutableListOf<Duration>())
    val asked: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

    /** The airports that report, and the recording each sends. To every other one the answer is 204 without a body. */
    val airports: MutableMap<String, String> = listOf("CYQR", "EDDB", "KBIS", "YSSY").associateWith { it }.toMutableMap()

    /** How often each recorded reading is sent: an airport that reports very often fills an answer. */
    var reportsEach = 1

    /** A service that answers with the newest readings whatever end is asked for. */
    var ignoresTheEnd = false

    /** Addresses that hold this text get this HTTP status; 0 means no network. */
    val broken: MutableMap<String, Int> = mutableMapOf()

    fun askedFor(text: String): Int = synchronized(asked) { asked.count { text in it } }

    val client: OkHttpClient = OkHttpClient.Builder().addInterceptor(
        Interceptor { chain ->
            val address = chain.request().url.toString()
            // A question in the body is kept and matched like a part of the address.
            val body = chain.request().body?.let { Buffer().also(it::writeTo).readUtf8() }
            val url = if (body == null) address else "$address $body"
            asked.add(url)
            val status = broken.entries.firstOrNull { it.key in url }?.value
            if (status == 0) throw IOException("no network")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("")
                .code(status ?: if (isUnknownAirport(url)) 204 else 200)
                .body((if (status == null) answer(url) else "").toResponseBody("application/json".toMediaType()))
                .build()
        }
    ).build()

    fun repository(context: android.content.Context) = ChartsRepository(context, client, { now }) { wait ->
        pauses.add(wait)
        now += wait
    }

    /** Another answer for an address, or null for the recorded one. */
    var instead: (String) -> String? = { null }

    private fun answer(url: String): String = instead(url) ?: when {
        "rcc-acis" in url -> when {
            "\"sid\":\"KBIS\"" !in url -> """{"error":"no data available"}"""
            "smry" in url -> fixture("acis_kbis_records.json.gz")
            else -> fixture("acis_kbis.json.gz")
        }
        "skipGeometry" in url -> if ("4016566" in url) fixture("eccc_history_regina.json.gz") else NOTHING
        "climate-hourly" in url -> if ("4016566" in url) fixture("eccc_hourly_regina.json") else NOTHING
        "climate-daily" in url -> if ("4016566" in url) fixture("eccc_daily_regina.json") else NOTHING
        "ltce-temperature" in url -> if ("VSSK23V" in url) fixture("eccc_records_rosetown.json") else NOTHING
        "aviationweather.gov" in url -> airport(url)
        "previous-runs" in url -> fixture("previous_regina_${url.substringAfter("models=").substringBefore('&')}.json")
        "archive-api" in url && "models=era5_seamless" in url ->
            archive(url, url.substringAfter("start_date=").take(4), url.substringAfter("end_date=").take(4))
        else -> fixture("model_regina.json")
    }

    private fun isUnknownAirport(url: String) =
        "aviationweather.gov" in url && url.substringAfter("ids=").substringBefore('&') !in airports

    /** As the service does it: the readings of the hours before the end, newest first, so many at most. */
    private fun airport(url: String): String {
        fun parameter(name: String) = url.substringAfter("$name=", "").substringBefore('&')
        val recording = airports[parameter("ids")] ?: return ""
        val asked = parameter("date").takeIf { it.isNotEmpty() && !ignoresTheEnd }?.let(Instant::parse) ?: now
        val oldest = asked.minusSeconds(parameter("hours").toLong() * 3600).epochSecond
        val readings = JsonParser.parseString(fixture("metar_$recording.json.gz")).asJsonArray
        val answer = JsonArray()
        readings.map { it.asJsonObject }
            .filter { it.get("obsTime").asLong in oldest..asked.epochSecond }
            .flatMap { reading -> List(reportsEach) { reading } }
            .take(AirportReadings.MOST_IN_AN_ANSWER)
            .forEach(answer::add)
        return answer.toString()
    }

    /** The years asked for, cut out of the recording of all 30. */
    private fun archive(url: String, firstYear: String, lastYear: String): String {
        // Berlin's recording for Berlin, Regina's, which has no precipitation, for every other place.
        val recording = if ("latitude=52.52" in url) "seamless_berlin.json.gz" else "seamless_regina.json.gz"
        val whole = JsonParser.parseString(fixture(recording)).asJsonObject
        val daily = whole.getAsJsonObject("daily")
        val wanted = daily.getAsJsonArray("time").map { it.asString.take(4) in firstYear..lastYear }
        val cut = JsonObject()
        for ((name, values) in daily.entrySet()) {
            val part = JsonArray()
            values.asJsonArray.forEachIndexed { i, value -> if (wanted[i]) part.add(value) }
            cut.add(name, part)
        }
        whole.add("daily", cut)
        return whole.toString()
    }
}

fun <T> ChartPart<T>.value(): T = (this as? ChartPart.Loaded<T>)?.value ?: throw AssertionError("Not loaded: $this")
