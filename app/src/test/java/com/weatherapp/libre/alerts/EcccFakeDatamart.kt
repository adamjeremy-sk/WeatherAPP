// A fake ECCC Datamart for the folder memo tests: serves folder pages and CAP files and records what was asked.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.providers.EcccMemoStore
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.providers.InMemoryEcccMemoStore
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertTrue
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Collections

/** Answers only the addresses given to it, 404 for everything else. */
class EcccFakeDatamart {

    /** One answer; [date] is its Date header (null: the phone's time), [redirected] whether another address gave it. */
    private class Answer(
        val code: Int,
        val date: String? = null,
        val hasDate: Boolean = true,
        val redirected: Boolean = false,
        val body: () -> ResponseBody
    )

    private val answers = Collections.synchronizedMap(mutableMapOf<String, Answer>())
    private val requested = Collections.synchronizedList(mutableListOf<String>())

    @Volatile
    private var clock: Clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)

    /** Called with the address of each request before it is answered. */
    @Volatile
    var onRequest: (String) -> Unit = {}

    private val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val url = chain.request().url.toString()
            requested.add(url)
            onRequest(url)
            val answer = answers[url] ?: Answer(404) { "Not Found".toResponseBody() }
            fun response(code: Int) = Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("Status $code")
            val date = answer.date ?: DateTimeFormatter.RFC_1123_DATE_TIME.format(clock.instant().atOffset(ZoneOffset.UTC))
            response(answer.code)
                .apply { if (answer.hasDate) header("Date", date) }
                .apply { if (answer.redirected) priorResponse(response(302).build()) }
                .body(answer.body())
                .build()
        }
        .build()

    fun answer(
        url: String,
        body: String,
        code: Int = 200,
        date: String? = null,
        hasDate: Boolean = true,
        redirected: Boolean = false
    ) {
        answers[url] = Answer(code, date, hasDate, redirected) { body.toResponseBody() }
    }

    /** Serves [sent] and then loses the connection, as OkHttp reports it when a transfer is cut off. */
    fun breakOff(url: String, sent: String) {
        answers[url] = Answer(200) {
            object : ForwardingSource(Buffer().writeUtf8(sent)) {
                override fun read(sink: Buffer, byteCount: Long): Long {
                    val count = super.read(sink, byteCount)
                    if (count == -1L) throw IOException("unexpected end of stream")
                    return count
                }
            }.buffer().asResponseBody()
        }
    }

    /** Takes the file or folder at [url] away: 404 from now on. */
    fun remove(url: String) {
        answers.remove(url)
    }

    fun file(hour: String, name: String, id: String) = files(hour, name to id)

    /** Serves exactly the files [namesAndIds] in today's folder of [hour]; each holds a warning for Edmonton. */
    fun files(hour: String, vararg namesAndIds: Pair<String, String>) {
        val url = "$OFFICE$hour/"
        answer(url, filePage(url, *namesAndIds.map { it.first }.toTypedArray()))
        for ((name, id) in namesAndIds) answer("$url$name", capXml(id))
    }

    /** What was asked since the last call. */
    fun takeRequested(): List<String> = requested.toList().also { requested.clear() }

    /** One sync at the fixed time [now]; see the other [sync]. */
    fun sync(
        now: String,
        memo: EcccFolderMemo,
        vararg places: LocationItem = arrayOf(EDMONTON),
        verdicts: EcccMemoStore = InMemoryEcccMemoStore()
    ): List<AlertFetchResult> = sync(Clock.fixed(Instant.parse(now), ZoneOffset.UTC), memo, *places, verdicts = verdicts)

    /** One sync as the worker does it: a provider of its own for each of [places], all sharing [memo]. */
    fun sync(
        clock: Clock,
        memo: EcccFolderMemo,
        vararg places: LocationItem = arrayOf(EDMONTON),
        verdicts: EcccMemoStore = InMemoryEcccMemoStore()
    ): List<AlertFetchResult> {
        this.clock = clock
        return places.map { runBlocking { EcccProvider(client, verdicts, clock, memo).fetchAlertsForLocation(it) } }
    }

    /** The ids of the alerts that one sync at [now] finds for Edmonton. */
    fun idsAt(now: String, memo: EcccFolderMemo): List<String> = idsOf(sync(now, memo).single())

    companion object {
        /** Today's folder of Alberta's office, and yesterday's. */
        const val OFFICE = "https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/CWWG/"
        const val OFFICE_DAY_BEFORE = "https://dd.weather.gc.ca/20261210/WXO-DD/alerts/cap/20261210/CWWG/"
        const val FILE = "T_WSCN16_C_CWWG_202612110512_0000000001.cap"
        const val LATER_FILE = "T_WSCN16_C_CWWG_202612111310_0000000002.cap"

        val EDMONTON = LocationItem(
            id = 1L,
            name = "Edmonton",
            admin1 = "Alberta",
            country = "Canada",
            countryCode = "CA",
            latitude = 53.536,
            longitude = -113.515
        )
        /** About 14 km from Edmonton, so inside [capXml]'s circle; Calgary, about 280 km away, is outside. */
        val ST_ALBERT = EDMONTON.copy(id = 2L, name = "St. Albert", latitude = 53.6305, longitude = -113.6256)
        val CALGARY = EDMONTON.copy(id = 3L, name = "Calgary", latitude = 51.0447, longitude = -114.0719)

        /** Serves today's office folder with exactly these [hours], each holding no file. */
        fun withHours(vararg hours: String) = EcccFakeDatamart().apply {
            answer(OFFICE, folderPage(OFFICE, hours.toList()))
            for (hour in hours) answer("$OFFICE$hour/", filePage("$OFFICE$hour/"))
        }

        fun folderPage(url: String, hours: List<String>) = page(url, hours.map { "$it/" })

        fun filePage(url: String, vararg files: String) = page(url, files.toList())

        /** The page of the folder at [url], in the form of the real server's (Apache; seen by the Orchestrator 2026-12-21). */
        fun page(url: String, links: List<String>): String {
            val title = "Index of " + url.removePrefix("https://dd.weather.gc.ca").removeSuffix("/")
            return "<html>\n<head><title>$title</title></head>\n<body>\n<h1>$title</h1>\n<pre>" +
                links.joinToString("\n") { "<a href=\"$it\">$it</a>" } + "\n</pre>\n</body></html>\n"
        }

        fun idsOf(result: AlertFetchResult): List<String> {
            assertTrue("Expected Success but was $result", result is AlertFetchResult.Success)
            return (result as AlertFetchResult.Success).alerts.map { it.id }
        }

        fun assertFailure(result: AlertFetchResult) =
            assertTrue("Expected Failure but was $result", result is AlertFetchResult.Failure)

        fun capXml(id: String) = """<?xml version="1.0" encoding="UTF-8"?>
            <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
              <identifier>$id</identifier>
              <sender>cap-pac@canada.ca</sender>
              <sent>2026-12-11T05:12:00Z</sent>
              <status>Actual</status>
              <msgType>Alert</msgType>
              <scope>Public</scope>
              <info>
                <language>en-CA</language>
                <event>blizzard</event>
                <urgency>Immediate</urgency>
                <severity>Severe</severity>
                <certainty>Observed</certainty>
                <area>
                  <areaDesc>Edmonton area</areaDesc>
                  <circle>53.536,-113.515 50.0</circle>
                </area>
              </info>
            </alert>"""
    }
}
