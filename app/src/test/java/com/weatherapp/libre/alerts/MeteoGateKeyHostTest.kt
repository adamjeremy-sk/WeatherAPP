// Tests which requests the MeteoGate header interceptor gives the API key: only https requests to api.meteogate.eu.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateClient
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateHeaderInterceptor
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

    /**
     * Sends a request for [url] through the interceptor and returns the request as it would leave the app.
     * The second interceptor records it and answers 200 itself, so the network is never used.
     */
    private fun sentRequest(url: String): Request {
        var recorded: Request? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(MeteoGateHeaderInterceptor("test-key"))
            .addInterceptor { chain ->
                recorded = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody(null))
                    .build()
            }
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().close()
        return recorded ?: throw AssertionError("The request for $url never reached the recording interceptor")
    }
}
