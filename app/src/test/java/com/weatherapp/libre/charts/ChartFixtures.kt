// Test helper: the recorded answers of the services, served by address, and a clock that only the test moves.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.weatherapp.libre.rails.RepoRoot
import com.weatherapp.libre.ForecastModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.last
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Timeout
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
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

/** An answer: its status, 0 for no network, and its text. */
class Reply(val status: Int, val body: String)

/** The services as a network client: it sends nothing, and answers in the time of the test. */
class FakeServices(val time: TestTime = VirtualTime()) : Call.Factory {

    /** The moment at which the time of the test began, unless the test moved it. */
    private var base: Instant = recordedAt
    var now: Instant
        get() = base.plusMillis(time.elapsedMillis)
        set(value) {
            base = value.minusMillis(time.elapsedMillis)
        }

    /** The waits between the pieces of the archive. */
    val pauses: MutableList<Duration> = mutableListOf()

    /** A screen does not live through these waits: only its clock is moved. */
    var jumpsOverPauses = time is MainThreadTime

    val asked: MutableList<String> = mutableListOf()

    /** When each of [asked] went out and, if it came, was answered, in milliseconds. */
    val sentAt: MutableList<Long> = mutableListOf()
    val answered: MutableList<Pair<String, Long>> = mutableListOf()
    val cancelled: MutableList<String> = mutableListOf()

    /** The airports that report, and the recording each sends. To every other one the answer is 204 without a body. */
    val airports: MutableMap<String, String> = listOf("CYQR", "EDDB", "KBIS", "YSSY").associateWith { it }.toMutableMap()

    /** The airports of which Environment Canada has real-time readings, with the recording of each; of the others it has none. */
    val realTime: MutableMap<String, String> = listOf("CYQR", "CYHZ").associateWith { it }.toMutableMap()

    /** How often each recorded reading is sent: an airport that reports very often fills an answer. */
    var reportsEach = 1

    /** A service that answers with the newest readings whatever end is asked for. */
    var ignoresTheEnd = false

    /** Addresses that hold this text get this HTTP status; 0 means no network. */
    val broken: MutableMap<String, Int> = mutableMapOf()

    /** How many milliseconds an answer takes; [NEVER] for one that does not come. */
    var takes: (String) -> Long = { 0 }

    fun askedFor(text: String): Int = asked.count { text in it }

    /** Runs [block] in the time of the test. */
    fun <T> run(block: suspend CoroutineScope.() -> T): T = (time as VirtualTime).run(block)

    override fun newCall(request: Request): Call = FakeCall(request)

    private inner class FakeCall(private val request: Request) : Call {
        // A question in the body is kept and matched like a part of the address.
        private val url = request.url.toString() + (request.body?.let { " " + Buffer().also(it::writeTo).readUtf8() } ?: "")
        private var plan: (() -> Unit)? = null
        private var isOver = false

        override fun enqueue(responseCallback: Callback) {
            asked.add(url)
            sentAt.add(time.elapsedMillis)
            val wait = takes(url)
            // As the service was when it was asked
            val reply = reply(url)
            if (wait == NEVER) return
            plan = time.after(wait) {
                isOver = true
                answered.add(url to time.elapsedMillis)
                if (reply.status == 0) responseCallback.onFailure(this, IOException("no network")) else responseCallback.onResponse(this, responseOf(reply))
            }
        }

        private fun responseOf(reply: Reply) = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("").code(reply.status)
            .body(reply.body.toResponseBody("application/json".toMediaType())).build()

        override fun cancel() {
            if (!isOver) cancelled.add(url)
            isOver = true
            plan?.invoke()
        }

        override fun request() = request
        override fun execute(): Response = throw UnsupportedOperationException()
        override fun isExecuted() = plan != null
        override fun isCanceled() = url in cancelled
        override fun timeout(): Timeout = Timeout.NONE
        override fun clone(): Call = FakeCall(request)
    }

    private fun reply(url: String): Reply {
        val status = broken.entries.firstOrNull { it.key in url }?.value
        if (status != null) return Reply(status, "")
        return Reply(if (isUnknownAirport(url)) 204 else 200, answer(url))
    }

    fun repository(context: android.content.Context) = ChartsRepository(context, this, { now }, time.dispatcher) { wait ->
        pauses.add(wait)
        if (jumpsOverPauses) now += wait else delay(wait.toMillis())
    }

    /** Another answer for an address, or null for the recorded one. */
    var instead: (String) -> String? = { null }

    private fun answer(url: String): String = instead(url) ?: when {
        "rcc-acis" in url -> when {
            "\"sid\":\"KBIS\"" !in url -> """{"error":"no data available"}"""
            "smry" in url -> fixture("acis_kbis_records.json.gz")
            else -> fixture("acis_kbis.json.gz")
        }
        "climate-daily" in url && "skipGeometry" in url -> if ("4016566" in url) fixture("eccc_history_regina.json.gz") else NOTHING
        "climate-hourly" in url -> if ("4016566" in url) fixture("eccc_hourly_regina.json") else NOTHING
        "climate-daily" in url -> if ("4016566" in url) fixture("eccc_daily_regina.json") else NOTHING
        "ltce-temperature" in url -> if ("VSSK23V" in url) fixture("eccc_records_rosetown.json") else NOTHING
        "swob-realtime" in url -> messages(url)
        "aviationweather.gov" in url -> airport(url)
        "previous-runs" in url -> fixture("previous_regina_${url.substringAfter("models=").substringBefore('&')}.json")
        "archive-api" in url && "models=era5_seamless" in url ->
            archive(url, url.substringAfter("start_date=").take(4), url.substringAfter("end_date=").take(4))
        else -> fixture("model_regina.json")
    }

    private fun isUnknownAirport(url: String) =
        "aviationweather.gov" in url && url.substringAfter("ids=").substringBefore('&') !in airports

    /** The messages of the time asked for. The recordings of the other airports have another day: a test that needs them moves the clock. */
    private fun messages(url: String): String {
        val recording = realTime[url.substringAfter("icao_stn_id-value=")] ?: return NOTHING
        val (from, to) = url.substringAfter("datetime=").substringBefore('&').split('/').map(Instant::parse)
        val answer = JsonParser.parseString(fixture("swob_$recording.json")).asJsonObject
        val wanted = JsonArray()
        answer.getAsJsonArray("features").filter { Instant.parse(it.asJsonObject.getAsJsonObject("properties")["obs_date_tm"].asString) in from..to }.forEach(wanted::add)
        answer.add("features", wanted)
        answer.addProperty("numberMatched", wanted.size())
        return answer.toString()
    }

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

/** An answer that never comes. */
const val NEVER = Long.MAX_VALUE

/** What there is of a part in the end. */
suspend fun <T> Flow<ChartPart<T>>.end(): ChartPart<T> = last()

suspend fun <T> Flow<ChartPart<T>>.value(): T = end().value()

fun <T> ChartPart<T>.value(): T = (this as? ChartPart.Loaded<T>)?.value ?: throw AssertionError("Not loaded: $this")

/** Hours and days together, as the views of the days have them. The model is only asked where it has to serve. */
suspend fun ChartsRepository.happened(place: ChartPlace, model: ForecastModel, now: Instant): ChartPart<Happened> {
    val hours = pastHours(place).end()
    val days = pastDays(place).end()
    fun together(series: ModelSeries?) = happenedOf(place, now, weekOf(place), hours, days, series)!!
    val without = together(null)
    val needsModel = (hours == ChartPart.NotAvailable && days == ChartPart.NotAvailable) || ((place.isCanadian || place.isAmerican) && days == ChartPart.NotAvailable)
    return if (needsModel) together(model(place, model).end().valueOrNull()) else without
}
