// Proves that the ECCC memo is per location, so two tabs in one region each get their own alerts.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.EcccMemoEntry
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.providers.InMemoryEcccMemoStore
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class EcccMemoLocationTest {

    private val torontoLocation = LocationItem(
        id = 1L,
        name = "Toronto",
        admin1 = "Ontario",
        country = "Canada",
        countryCode = "CA",
        latitude = 43.6532,
        longitude = -79.3832
    )

    private val ottawaLocation = LocationItem(
        id = 3L,
        name = "Ottawa",
        admin1 = "Ontario",
        country = "Canada",
        countryCode = "CA",
        latitude = 45.4215,
        longitude = -75.6972
    )

    private fun buildCapXml(
        identifier: String,
        areaDesc: String,
        circleLat: Double,
        circleLon: Double,
        radiusKm: Double
    ): String {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
              <identifier>$identifier</identifier>
              <sender>cap-pac@ec.gc.ca</sender>
              <sent>2026-03-01T12:00:00Z</sent>
              <status>Actual</status>
              <msgType>Alert</msgType>
              <scope>Public</scope>
              <info>
                <language>en-CA</language>
                <category>Met</category>
                <event>Severe Thunderstorm Warning</event>
                <urgency>Immediate</urgency>
                <severity>Severe</severity>
                <certainty>Observed</certainty>
                <effective>2026-03-01T12:00:00Z</effective>
                <expires>2026-03-01T18:00:00Z</expires>
                <senderName>Environment and Climate Change Canada</senderName>
                <headline>Severe Thunderstorm Warning</headline>
                <description>Severe thunderstorm warning description.</description>
                <instruction>Take cover if weather approaches.</instruction>
                <area>
                  <areaDesc>$areaDesc</areaDesc>
                  <circle>$circleLat,$circleLon $radiusKm</circle>
                </area>
              </info>
            </alert>
        """.trimIndent()
    }

    private fun createMockHttpClient(capXml: String, capRequestCounter: AtomicInteger): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val url = request.url.toString()
                val bodyText = if (url.endsWith(".cap") || url.endsWith(".xml")) {
                    capRequestCounter.incrementAndGet()
                    capXml
                } else {
                    """
                        <html>
                        <body>
                        <a href="12/">12/</a>
                        <a href="sample_region.cap">sample_region.cap</a>
                        </body>
                        </html>
                    """.trimIndent()
                }

                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create(null, bodyText))
                    .build()
            }
            .build()
    }

    @Test
    fun secondLocationInSameRegionSeesAlertThatOnlyItMatches() = runBlocking {
        val capXml = buildCapXml(
            identifier = "urn:oid:2.49.0.1.124.0.2026.CAP-OTTAWA-001",
            areaDesc = "Ottawa Area",
            circleLat = 45.4215,
            circleLon = -75.6972,
            radiusKm = 50.0
        )
        val counter = AtomicInteger(0)
        val mockClient = createMockHttpClient(capXml, counter)
        val memoStore = InMemoryEcccMemoStore()
        val provider = EcccProvider(httpClient = mockClient, memoStore = memoStore)

        val torontoResult = provider.fetchAlertsForLocation(torontoLocation)
        val ottawaResult = provider.fetchAlertsForLocation(ottawaLocation)

        assertTrue(torontoResult is AlertFetchResult.Success)
        val torontoAlerts = (torontoResult as AlertFetchResult.Success).alerts
        assertEquals(0, torontoAlerts.size)

        assertTrue(ottawaResult is AlertFetchResult.Success)
        val ottawaAlerts = (ottawaResult as AlertFetchResult.Success).alerts
        assertEquals(1, ottawaAlerts.size)
        assertEquals("urn:oid:2.49.0.1.124.0.2026.CAP-OTTAWA-001", ottawaAlerts[0].id)
    }

    @Test
    fun memoizedAlertCarriesTheRequestingLocationsCoordinates() = runBlocking {
        val capXml = buildCapXml(
            identifier = "urn:oid:2.49.0.1.124.0.2026.CAP-BOTH-001",
            areaDesc = "Wide Area",
            circleLat = 44.5,
            circleLon = -77.5,
            radiusKm = 300.0
        )
        val counter = AtomicInteger(0)
        val mockClient = createMockHttpClient(capXml, counter)
        val memoStore = InMemoryEcccMemoStore()
        val provider = EcccProvider(httpClient = mockClient, memoStore = memoStore)

        val torontoResult = provider.fetchAlertsForLocation(torontoLocation)
        val ottawaResult = provider.fetchAlertsForLocation(ottawaLocation)

        assertTrue(torontoResult is AlertFetchResult.Success)
        val torontoAlerts = (torontoResult as AlertFetchResult.Success).alerts
        assertEquals(1, torontoAlerts.size)
        assertEquals(torontoLocation.latitude, torontoAlerts[0].locationLat, 1e-9)
        assertEquals(torontoLocation.longitude, torontoAlerts[0].locationLon, 1e-9)

        assertTrue(ottawaResult is AlertFetchResult.Success)
        val ottawaAlerts = (ottawaResult as AlertFetchResult.Success).alerts
        assertEquals(1, ottawaAlerts.size)
        assertEquals(ottawaLocation.latitude, ottawaAlerts[0].locationLat, 1e-9)
        assertEquals(ottawaLocation.longitude, ottawaAlerts[0].locationLon, 1e-9)
    }

    @Test
    fun sameLocationIsServedFromMemoWithoutRefetching() = runBlocking {
        val capXml = buildCapXml(
            identifier = "urn:oid:2.49.0.1.124.0.2026.CAP-TORONTO-001",
            areaDesc = "Toronto Area",
            circleLat = 43.6532,
            circleLon = -79.3832,
            radiusKm = 50.0
        )
        val counter = AtomicInteger(0)
        val mockClient = createMockHttpClient(capXml, counter)
        val memoStore = InMemoryEcccMemoStore()
        val provider = EcccProvider(httpClient = mockClient, memoStore = memoStore)

        val result1 = provider.fetchAlertsForLocation(torontoLocation)
        val result2 = provider.fetchAlertsForLocation(torontoLocation)

        assertTrue(result1 is AlertFetchResult.Success)
        val alerts1 = (result1 as AlertFetchResult.Success).alerts
        assertEquals(1, alerts1.size)

        assertTrue(result2 is AlertFetchResult.Success)
        val alerts2 = (result2 as AlertFetchResult.Success).alerts
        assertEquals(1, alerts2.size)

        assertEquals(1, counter.get())
    }

    @Test
    fun matchedAlertsAreThoseOfTheKeyPrefixThatAreStillRemembered() {
        fun alert(id: String) = UnifiedAlert(
            id = id,
            source = AlertSource.ECCC,
            locationLat = 43.6,
            locationLon = -79.3,
            severity = AlertSeverity.YELLOW,
            eventNative = "wind",
            headline = null,
            description = null,
            instruction = null,
            onset = null,
            expires = null,
            areaDesc = null
        )
        val fortyNineHoursAgo = System.currentTimeMillis() - 49 * 3600 * 1000L
        val memoStore = InMemoryEcccMemoStore()
        memoStore.put("eccc_memo_CWTO_43.6_-79.3_a.cap", EcccMemoEntry(matched = true, alert = alert("matched")))
        memoStore.put("eccc_memo_CWTO_43.6_-79.3_b.cap", EcccMemoEntry(matched = false))
        memoStore.put("eccc_memo_CWTO_43.6_-79.38_c.cap", EcccMemoEntry(matched = true, alert = alert("elsewhere")))
        memoStore.put("eccc_memo_CWTO_43.6_-79.3_d.cap", EcccMemoEntry(true, fortyNineHoursAgo, alert("too old")))

        assertEquals(listOf("matched"), memoStore.matchedAlerts("eccc_memo_CWTO_43.6_-79.3_").map { it.id })
    }
}
