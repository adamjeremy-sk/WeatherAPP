// Tests which requests can carry the API key once the free allowance is used up: only https requests to api.meteogate.eu.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateClient
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateHeaderInterceptor
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateUseKey
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteoGateKeyHostTest {

    @Test
    fun meteoGateRequestCarriesTheKey() {
        val sent = sentRequest("https://api.meteogate.eu/warnings/collections/warnings/locations/FR")
        assertEquals("test-key", sent.header("apikey"))
    }

    @Test
    fun linkToAnotherHostGetsNoKey() {
        assertNull(sentRequest("https://example.org/cap/1.json").header("apikey"))
    }

    @Test
    fun plainHttpToMeteoGateGetsNoKey() {
        assertNull(sentRequest("http://api.meteogate.eu/x").header("apikey"))
    }

    @Test
    fun lookalikeHostGetsNoKey() {
        assertNull(sentRequest("https://api.meteogate.eu.example.org/x").header("apikey"))
    }

    @Test
    fun hostNamedOnlyInTheQueryGetsNoKey() {
        assertNull(sentRequest("https://example.org/?h=api.meteogate.eu").header("apikey"))
    }

    // A redirect is built from the first request with all its headers but Authorization; only a network interceptor decides again on every hop.
    @Test
    fun clientDecidesTheKeyOnEveryHop() {
        val client = MeteoGateClient.newOkHttpClient("test-key")
        assertTrue(client.networkInterceptors.any { it is MeteoGateHeaderInterceptor })
        assertTrue(client.interceptors.none { it is MeteoGateHeaderInterceptor })
    }

    // A redirect keeps the mark of the first request, so on another host only the header interceptor stands between it and the key.
    @Test
    fun markedRequestToAnotherHostGetsNoKey() {
        fun keySentTo(url: String): String? {
            var recorded: Request? = null
            val client = OkHttpClient.Builder()
                .addInterceptor(MeteoGateHeaderInterceptor("test-key"))
                .addInterceptor { chain ->
                    recorded = chain.request()
                    Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body("{}".toResponseBody(null)).build()
                }
                .build()
            client.newCall(Request.Builder().url(url).tag(MeteoGateUseKey::class.java, MeteoGateUseKey).build()).execute().close()
            return recorded!!.header("apikey")
        }
        assertEquals("test-key", keySentTo("https://api.meteogate.eu/x"))
        for (url in listOf("https://example.org/x", "http://api.meteogate.eu/x", "https://api.meteogate.eu.example.org/x")) {
            assertNull(url, keySentTo(url))
        }
    }

    /**
     * Uses up the free allowance (HTTP 429), then sends a request for [url] and returns it as it would leave the app.
     * The last interceptor records it and answers itself, so the network is never used.
     */
    private fun sentRequest(url: String): Request {
        var recorded: Request? = null
        var refuse = true
        val real = MeteoGateClient.newOkHttpClient("test-key")
        val client = OkHttpClient.Builder()
            .apply { (real.interceptors + real.networkInterceptors).forEach { addInterceptor(it) } }
            .addInterceptor { chain ->
                recorded = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (refuse) 429.also { refuse = false } else 200)
                    .message("OK")
                    .body("{}".toResponseBody(null))
                    .build()
            }
            .build()
        client.newCall(Request.Builder().url("https://api.meteogate.eu/warnings/first").build()).execute().close()
        recorded = null
        client.newCall(Request.Builder().url(url).build()).execute().close()
        return recorded ?: throw AssertionError("The request for $url never reached the recording interceptor")
    }
}
