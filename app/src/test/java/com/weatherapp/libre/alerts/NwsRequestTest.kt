// Tests what the app sends to the U.S. National Weather Service, and that any answer but a list of alerts is a failure.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.BuildConfig
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.nws.NwsClient
import com.weatherapp.libre.alerts.providers.nws.NwsProvider
import com.weatherapp.libre.net.sharedHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.Locale

class NwsRequestTest {

    private val requests = mutableListOf<Request>()

    private fun clientAnswering(code: Int = 200, body: () -> ResponseBody): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
        requests += chain.request()
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("Status $code").body(body()).build()
    }.build()

    private fun fetch(client: OkHttpClient, latitude: Double = 46.7867, longitude: Double = -92.1005): AlertFetchResult = runBlocking {
        NwsProvider(heldAlerts = { emptyList() }, httpClient = client, waitBeforeAskingAgain = {})
            .fetchAlertsForLocation(LocationItem(name = "Place", countryCode = "US", latitude = latitude, longitude = longitude))
    }

    private fun failureOf(answer: String, code: Int = 200): Throwable {
        val result = fetch(clientAnswering(code) { answer.toResponseBody() })
        assertTrue("HTTP $code, ${answer.take(40)}: expected Failure, got $result", result is AlertFetchResult.Failure)
        return (result as AlertFetchResult.Failure).cause
    }

    @Test
    fun thePlaceIsSentWithFourDecimalsInAnyLanguageOfThePhone() {
        val saved = Locale.getDefault()
        try {
            // French writes a comma in a number, Arabic of Egypt other digits.
            for (language in listOf(Locale.US, Locale.FRANCE, Locale.forLanguageTag("ar-EG"))) {
                Locale.setDefault(language)
                requests.clear()
                fetch(clientAnswering { NwsRecordings.answer("point_anchorage").toResponseBody() }, latitude = 13.444299999, longitude = 144.79)
                assertEquals("https://api.weather.gov/alerts/active?point=13.4443,144.7900", requests.single().url.toString())
            }
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun theRequestSaysWhoAsks() {
        fetch(clientAnswering { NwsRecordings.answer("point_anchorage").toResponseBody() })

        val request = requests.single()
        assertEquals("application/geo+json", request.header("Accept"))
        assertEquals("WeatherAPP-Libre/${BuildConfig.VERSION_NAME} (https://www.weatherapplibre.ca)", request.header("User-Agent"))
    }

    /** What sets the name is the request itself, so the client that the app's services share has nothing to add to those of others. */
    @Test
    fun otherServicesDoNotGetTheName() {
        assertEquals(0, sharedHttpClient.interceptors.size + sharedHttpClient.networkInterceptors.size)
        val client = NwsClient.newHttpClient()
        assertTrue(client.interceptors.isEmpty())
        assertEquals(listOf(NwsClient.OnlyTheService), client.networkInterceptors)
    }

    @Test
    fun aRedirectToAnotherHostIsNotFollowed() {
        fun send(url: String) = clientAnswering { "{}".toResponseBody() }.newBuilder().apply { interceptors().add(0, NwsClient.OnlyTheService) }.build()
            .newCall(Request.Builder().url(url).build()).execute().close()

        send("https://api.weather.gov/alerts/active?point=1.0000,2.0000")
        assertEquals(1, requests.size)
        for (url in listOf("https://example.org/?point=1.0000,2.0000", "http://api.weather.gov/alerts/active", "https://api.weather.gov.example.org/")) {
            assertThrows(url, IOException::class.java) { send(url) }
        }
        assertEquals("Nothing was sent there", 1, requests.size)
    }

    @Test
    fun aPlaceOutOfBoundsIsAFailure() =
        assertEquals("HttpStatusException 400", errorName(failureOf(NwsRecordings.answer("point_regina_out_of_bounds"), code = 400)))

    @Test
    fun everyOtherStatusIsAFailureWhateverTheBodySays() {
        for (code in listOf(204, 301, 403, 404, 429, 500, 503)) {
            assertEquals("HttpStatusException $code", errorName(failureOf(NwsRecordings.answer("point_anchorage"), code)))
        }
    }

    @Test
    fun a200WithoutAListOfAlertsIsAFailure() {
        val whole = NwsRecordings.answer("point_duluth")
        for (answer in listOf(
            "", "null", "[]", "{}", """{"features": null}""", """{"features": {}}""", "<html><body>Down for maintenance</body></html>", "Down",
            NwsRecordings.answer("point_regina_out_of_bounds"), whole.take(whole.length / 2), whole.dropLast(3)
        )) {
            assertTrue(answer.take(40), failureOf(answer) is IOException)
        }
    }

    @Test
    fun aListOfWhichNothingCanBeReadIsAFailure() {
        for (answer in listOf("""{"features": [null]}""", """{"features": [{}]}""", """{"features": [{"properties": {"event": "Flood Warning"}}]}""")) {
            assertTrue(answer, failureOf(answer) is IOException)
        }
    }

    @Test
    fun aBrokenTransferIsAFailure() {
        val result = fetch(
            clientAnswering {
                object : ForwardingSource(Buffer().writeUtf8(NwsRecordings.answer("point_duluth"))) {
                    override fun read(sink: Buffer, byteCount: Long): Long =
                        super.read(sink, byteCount).also { if (it == -1L) throw IOException("unexpected end of stream") }
                }.buffer().asResponseBody()
            }
        )
        assertTrue("$result", result is AlertFetchResult.Failure)
    }

    @Test
    fun aPlaceWithoutAlertsIsNoFailure() =
        assertEquals(AlertFetchResult.Success(emptyList()), fetch(clientAnswering { NwsRecordings.answer("point_anchorage").toResponseBody() }))

    @Test
    fun aDefectEndsOnlyTheFetchAndACancellationEndsTheSync() {
        val client = clientAnswering { NwsRecordings.answer("point_duluth").toResponseBody() }
        fun fetchWith(error: RuntimeException) = runBlocking {
            NwsProvider(heldAlerts = { throw error }, httpClient = client).fetchAlertsForLocation(LocationItem(name = "Place", latitude = 46.7867, longitude = -92.1005))
        }

        assertTrue(fetchWith(IllegalStateException("defect")) is AlertFetchResult.Failure)
        assertThrows(CancellationException::class.java) { fetchWith(CancellationException("stopped")) }
        assertFalse(requests.isEmpty())
    }
}
