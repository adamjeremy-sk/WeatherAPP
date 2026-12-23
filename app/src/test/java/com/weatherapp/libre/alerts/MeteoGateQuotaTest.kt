// Tests when a MeteoGate request carries the API key: only while the free allowance of the client's address is used up.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateClient
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class MeteoGateQuotaTest {

    private var clock = T0

    /** The key of every request that would have left the app, or "-" for none. */
    private val sentKeys = mutableListOf<String>()

    /** What the service answers to a request, by its key ("-" for none): the headers of a 429, or null for 200. */
    private val refusals = mutableMapOf<String, List<Pair<String, String>>>()

    /** The HTTP code for a key that the service does not accept, or null. */
    private var rejection: Int? = null

    /** The HTTP code for a request without the key when the service wants one, or null. */
    private var freeRejection: Int? = null

    /** The app's own client with its interceptors in their order, and an answer in place of the network. */
    private fun client(key: String): OkHttpClient {
        val real = MeteoGateClient.newOkHttpClient(key) { clock }
        val builder = OkHttpClient.Builder()
        for (interceptor in real.interceptors + real.networkInterceptors) builder.addInterceptor(interceptor)
        return builder.addInterceptor { chain ->
            val usedKey = chain.request().header("apikey") ?: "-"
            sentKeys.add(usedKey)
            val refusal = refusals[usedKey]
            val answer = Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code((if (usedKey == "-") freeRejection else rejection) ?: if (refusal == null) 200 else 429)
                .message("test")
                .body("<html></html>".toResponseBody(null))
            refusal?.forEach { (name, value) -> answer.addHeader(name, value) }
            answer.build()
        }.build()
    }

    private fun OkHttpClient.get(url: String = LISTING): Int =
        newCall(Request.Builder().url(url).build()).execute().use { it.code }

    private fun assertSent(vararg keys: String) {
        assertEquals(keys.toList(), sentKeys)
        sentKeys.clear()
    }

    private fun reset(vararg seconds: String) = seconds.map { "X-RateLimit-Reset" to it }

    @Test
    fun requestsGoWithoutTheKeyAtFirst() {
        val client = client("test-key")
        assertEquals(200, client.get())
        assertEquals(200, client.get())
        assertSent("-", "-")
    }

    @Test
    fun usedUpAllowanceIsBridgedWithTheKeyUntilItsReset() {
        val client = client("test-key")
        refusals["-"] = reset("2889.63")

        assertEquals("The same request is tried again with the key", 200, client.get())
        assertSent("-", "test-key")

        clock = T0 + 2_889_000
        assertEquals(200, client.get())
        assertSent("test-key")

        clock = T0 + 2_890_000
        refusals.clear()
        assertEquals(200, client.get())
        assertSent("-")
    }

    @Test
    fun waitTimeIsTheLargestResetThenRetryAfterThenAQuarterOfAnHourAndAtMostAnHour() {
        val cases = listOf(
            reset("12", "600.5") to 600_500L,
            reset("600.5, 12") to 600_500L,
            listOf("Retry-After" to "120") to 120_000L,
            reset("30") + ("Retry-After" to "120") to 30_000L,
            reset("soon") + ("Retry-After" to "Tue, 15 Dec 2026 01:00:00 GMT") to 15 * 60_000L,
            emptyList<Pair<String, String>>() to 15 * 60_000L,
            reset("86400") to 60 * 60_000L,
            reset("NaN", "Infinity", "-5") to 15 * 60_000L
        )
        for ((headers, wait) in cases) {
            clock = T0
            val client = client("test-key")
            refusals["-"] = headers
            client.get()
            sentKeys.clear()

            clock = T0 + wait - 1
            client.get()
            assertSent("test-key")

            clock = T0 + wait
            refusals.clear()
            client.get()
            assertSent("-")
        }
    }

    @Test
    fun noRequestIsMadeWhileBothAllowancesAreUsedUp() {
        val client = client("test-key")
        refusals["-"] = reset("60")
        refusals["test-key"] = reset("1800")

        assertEquals(429, client.get())
        assertSent("-", "test-key")

        for (later in listOf(0L, 59_999L)) {
            clock = T0 + later
            assertEquals(429, client.get())
        }
        assertSent()

        // The free allowance is back first; used up again, it does not wake the key before its own time.
        clock = T0 + 60_000
        assertEquals(429, client.get())
        assertSent("-")
        refusals.clear()
        clock = T0 + 120_000
        assertEquals(200, client.get())
        assertSent("-")
    }

    @Test
    fun keyIsUsedAgainWhenItsAllowanceIsBackFirst() {
        val client = client("test-key")
        refusals["-"] = reset("1800")
        refusals["test-key"] = reset("60")
        assertEquals(429, client.get())
        sentKeys.clear()

        clock = T0 + 60_000
        refusals.remove("test-key")
        assertEquals(200, client.get())
        assertSent("test-key")
    }

    @Test
    fun rejectedKeyCountsAsNoKey() {
        for (code in listOf(401, 403)) {
            val client = client("test-key")
            clock = T0
            refusals["-"] = reset("60")
            rejection = code
            assertEquals("The answer is that of the free allowance", 429, client.get())
            assertSent("-", "test-key")

            rejection = null
            assertEquals(429, client.get())
            assertSent()

            refusals.clear()
            clock = T0 + 60_000
            assertEquals(200, client.get())
            assertSent("-")

            refusals["-"] = reset("60")
            assertEquals(429, client.get())
            assertSent("-")
            refusals.clear()
        }
    }

    @Test
    fun withoutAKeyEuropeStillWorks() {
        val client = client("")
        assertEquals(200, client.get())
        assertSent("-")

        refusals["-"] = reset("60")
        assertEquals(429, client.get())
        assertSent("-")
        assertEquals(429, client.get())
        assertSent()

        clock = T0 + 60_000
        refusals.clear()
        assertEquals(200, client.get())
        assertSent("-")
    }

    // An address that MeteoGate shuts out without a key: the key opens it, and goes first for an hour.
    @Test
    fun refusedWithoutAKeyIsTriedWithIt() {
        for (code in listOf(401, 403)) {
            clock = T0
            val client = client("test-key")
            freeRejection = code
            assertEquals(200, client.get())
            assertSent("-", "test-key")
            assertEquals(200, client.get())
            assertSent("test-key")

            // The key used up, the other way is tried again, once.
            refusals["test-key"] = reset("60")
            assertEquals(code, client.get())
            assertSent("test-key", "-")
            refusals.clear()

            clock = T0 + 60 * 60_000L
            freeRejection = null
            assertEquals(200, client.get())
            assertSent("-")

            freeRejection = code
            rejection = 401
            assertEquals("Both refused: no more than two requests", 401, client.get())
            assertSent("-", "test-key")
            assertEquals("And the key is not tried again", code, client.get())
            assertSent("-")
            assertEquals("Without a key it is the service's answer", code, client("").get())
            assertSent("-")
            freeRejection = null
            rejection = null
        }
    }

    // The files are on another host, which has its own rules: its 429 says nothing about MeteoGate, and never gets the key.
    @Test
    fun otherHostsAreLeftAlone() {
        val client = client("test-key")
        refusals["-"] = reset("60")
        assertEquals(429, client.get("https://files.test/a.json"))
        assertSent("-")

        refusals.clear()
        assertEquals(200, client.get())
        assertSent("-")

        refusals["-"] = reset("60")
        refusals["test-key"] = reset("60")
        client.get()
        sentKeys.clear()
        refusals.clear()
        assertEquals("Files can be fetched while the listing is refused", 200, client.get("https://files.test/a.json"))
        assertSent("-")
    }

    // A clock set back must not lock the app out for longer than the longest wait.
    @Test
    fun clockSetBackEndsTheWait() {
        val client = client("test-key")
        refusals["-"] = reset("60")
        refusals["test-key"] = reset("60")
        client.get()
        sentKeys.clear()

        clock = T0 - 24 * 60 * 60_000L
        refusals.clear()
        assertEquals(200, client.get())
        assertSent("-")
    }

    private companion object {
        const val LISTING = "https://api.meteogate.eu/warnings/collections/warnings/locations/FR"

        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
    }
}
