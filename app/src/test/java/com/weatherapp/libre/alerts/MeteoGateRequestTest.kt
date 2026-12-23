// Tests the listing request as it leaves the app and how its answers are read, through Retrofit but without the network.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateApi
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateClient
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeatureCollection
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class MeteoGateRequestTest {

    private var sent: Request? = null

    /** An API whose every request is answered here with [code] and [body], so the network is never used. */
    private fun api(code: Int, body: String): MeteoGateApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            sent = chain.request()
            okhttp3.Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("test")
                .body(body.toResponseBody(null))
                .build()
        }.build()
        return Retrofit.Builder()
            .baseUrl(MeteoGateClient.BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MeteoGateApi::class.java)
    }

    private fun list(
        code: Int,
        body: String,
        language: String? = null,
        level: String? = null
    ): Response<MeteoGateFeatureCollection> = runBlocking {
        api(code, body).getWarningsForCountry("GR", "2026-12-20T23:44:38Z/2026-12-21T23:43:38Z", ACTIVE, language, level, 2)
    }

    // The form of the address the responses in docs/sources/meteogate-2026-12-21 were recorded with.
    @Test
    fun requestHasTheRecordedForm() {
        list(204, "")
        val address = "https://api.meteogate.eu/warnings/collections/warnings/locations/GR" +
            "?datetime=2026-12-20T23:44:38Z/2026-12-21T23:43:38Z&active=$ACTIVE"
        assertEquals("$address&page=2", sent!!.url.toString())

        list(204, "", language = "el-GR")
        assertEquals("$address&language=el-GR&page=2", sent!!.url.toString())

        list(204, "", level = "2; yellow; Moderate|3; orange; Severe")
        assertEquals("2; yellow; Moderate|3; orange; Severe", sent!!.url.queryParameter("awareness_level"))
    }

    @Test
    fun noContentIsASuccessWithoutABody() {
        val response = list(204, "")
        assertTrue(response.isSuccessful)
        assertNull(response.body())
    }

    @Test
    fun recordedPageIsRead() {
        val page = list(200, FakeMeteoGate.resource("FR_page2.json")!!).body()!!

        assertEquals(140, page.metadata!!.totalCount)
        assertEquals(2, page.metadata!!.totalPages)
        assertEquals(40, page.features!!.size)
        assertEquals("bbox", page.features!![0].properties!!.geometryType)
        assertEquals(0, page.features!![0].properties!!.indexFeature)
        assertEquals("Polygon", page.features!![0].geometry!!.type)
    }

    @Test
    fun recordedShapeIsRead() = runBlocking {
        val body = FakeMeteoGate.resource("GR_d2421557-6f2a-4555-99e6-562abfd58057.geojson")!!
        assertEquals("MultiPolygon", api(200, body).getShape("https://files.test/x.geojson").geometry!!.type)
    }

    private companion object {
        const val ACTIVE = "2026-12-21T23:43:38Z/2026-12-22T22:43:38Z"
    }
}
