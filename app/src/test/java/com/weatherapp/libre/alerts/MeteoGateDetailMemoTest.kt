package com.weatherapp.libre.alerts

import com.google.gson.JsonParser
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateApi
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCapArea
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCapInfo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCapParameter
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailedCap
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeature
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeatureCollection
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateGeometry
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLink
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateShapeFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

/**
 * Tests the MeteoGate detail memo: its time limit, its size limit, and the detail requests
 * MeteoAlarmProvider makes with it. Every test has its own memo and a fixed clock.
 */
class MeteoGateDetailMemoTest {

    private val berlin = LocationItem(
        id = 801L,
        name = "Berlin",
        admin1 = "Berlin",
        country = "Germany",
        countryCode = "DE",
        latitude = 52.5200,
        longitude = 13.4050
    )

    private val potsdam = LocationItem(
        id = 802L,
        name = "Potsdam",
        admin1 = "Brandenburg",
        country = "Germany",
        countryCode = "DE",
        latitude = 52.3906,
        longitude = 13.0645
    )

    private val berlinUrl = "mock://memo/berlin"
    private val munichUrl = "mock://memo/munich"
    private val hamburgUrl = "mock://memo/hamburg"

    // Three warnings in one country list, each with its own detail link; only the first covers Berlin and Potsdam.
    private val features = listOf(
        berlinUrl to "[[[13.0,52.0],[13.0,53.0],[14.0,53.0],[14.0,52.0],[13.0,52.0]]]",
        munichUrl to "[[[11.0,48.0],[11.0,49.0],[12.0,49.0],[12.0,48.0],[11.0,48.0]]]",
        hamburgUrl to "[[[9.7,53.4],[9.7,53.7],[10.2,53.7],[10.2,53.4],[9.7,53.4]]]"
    ).map { (url, ring) ->
        MeteoGateFeature(
            id = "feature_$url",
            links = listOf(MeteoGateLink(rel = "json", type = "application/json", href = url)),
            geometry = MeteoGateGeometry(type = "Polygon", coordinates = JsonParser.parseString(ring))
        )
    }

    private val details = mapOf(
        berlinUrl to detail("cap_memo_berlin", "3; Orange; Severe", "52.0,13.0 53.0,13.0 53.0,14.0 52.0,14.0 52.0,13.0"),
        munichUrl to detail("cap_memo_munich", "2; Yellow; Moderate", "48.0,11.0 49.0,11.0 49.0,12.0 48.0,12.0 48.0,11.0"),
        hamburgUrl to detail("cap_memo_hamburg", "2; Yellow; Moderate", "53.4,9.7 53.7,9.7 53.7,10.2 53.4,10.2 53.4,9.7")
    )

    private var clockMillis = T0

    /** Counts every detail request; a URL in [failuresLeft] throws that many times before it answers. */
    private class CountingMeteoGateApi(
        private val features: List<MeteoGateFeature>,
        private val details: Map<String, MeteoGateDetailedCap>,
        private val failuresLeft: MutableMap<String, Int> = mutableMapOf()
    ) : MeteoGateApi {
        val detailCalls = mutableListOf<String>()

        override suspend fun getWarningsForCountry(
            countryCode: String,
            datetime: String,
            active: String,
            language: String?,
            awarenessLevel: String?,
            page: Int
        ): Response<MeteoGateFeatureCollection> {
            return Response.success(MeteoGateFeatureCollection(features = features))
        }

        override suspend fun getDetailedCapJson(url: String): MeteoGateDetailedCap {
            detailCalls.add(url)
            val failures = failuresLeft[url] ?: 0
            if (failures > 0) {
                failuresLeft[url] = failures - 1
                throw IOException("Detail failed for $url")
            }
            return details[url] ?: throw IOException("No detail for $url")
        }

        override suspend fun getShape(url: String): MeteoGateShapeFile = throw IOException("No shape for $url")
    }

    private fun provider(api: MeteoGateApi, memo: MeteoGateDetailMemo) =
        MeteoAlarmProvider(api = api, detailMemo = memo, nowMillis = { clockMillis })

    private fun alertsOf(result: AlertFetchResult): List<UnifiedAlert> {
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts
    }

    private fun assertOnlyBerlinWarning(alerts: List<UnifiedAlert>) {
        assertEquals(1, alerts.size)
        assertEquals("cap_memo_berlin", alerts[0].id)
        assertEquals(AlertSeverity.ORANGE, alerts[0].severity)
    }

    @Test
    fun twoTabsInOneCountryFetchEachDetailOnce() = runBlocking {
        val api = CountingMeteoGateApi(features, details)
        val memo = MeteoGateDetailMemo()

        // Each tab gets its own provider from the router; both share the memo.
        val berlinAlerts = alertsOf(provider(api, memo).fetchAlertsForLocation(berlin))
        val potsdamAlerts = alertsOf(provider(api, memo).fetchAlertsForLocation(potsdam))

        // Only the warning whose area holds the tabs is fetched at all.
        assertEquals(listOf(berlinUrl), api.detailCalls)
        assertOnlyBerlinWarning(berlinAlerts)
        assertOnlyBerlinWarning(potsdamAlerts)
    }

    @Test
    fun secondSyncUsesMemoUntilThreeHoursHavePassed() = runBlocking {
        val api = CountingMeteoGateApi(features, details)
        val memo = MeteoGateDetailMemo()

        assertOnlyBerlinWarning(alertsOf(provider(api, memo).fetchAlertsForLocation(berlin)))
        assertEquals(listOf(berlinUrl), api.detailCalls)

        clockMillis = T0 + minutes(10)
        assertOnlyBerlinWarning(alertsOf(provider(api, memo).fetchAlertsForLocation(berlin)))
        assertEquals(listOf(berlinUrl), api.detailCalls)

        clockMillis = T0 + minutes(3 * 60 + 1)
        assertOnlyBerlinWarning(alertsOf(provider(api, memo).fetchAlertsForLocation(berlin)))
        assertEquals(listOf(berlinUrl, berlinUrl), api.detailCalls)
    }

    @Test
    fun failedDetailIsFetchedAgainAtNextSync() = runBlocking {
        val api = CountingMeteoGateApi(features, details, failuresLeft = mutableMapOf(berlinUrl to 1))
        val memo = MeteoGateDetailMemo()

        val firstSync = provider(api, memo).fetchAlertsForLocation(berlin)
        assertTrue("Expected Failure, got $firstSync", firstSync is AlertFetchResult.Failure)
        assertEquals(1, api.detailCalls.count { it == berlinUrl })

        clockMillis = T0 + minutes(10)
        val secondSync = alertsOf(provider(api, memo).fetchAlertsForLocation(berlin))
        assertEquals(2, api.detailCalls.count { it == berlinUrl })
        assertOnlyBerlinWarning(secondSync)
    }

    @Test
    fun entryIsReturnedForThreeHoursThenDropped() {
        val memo = MeteoGateDetailMemo()
        val detail = details.getValue(berlinUrl)

        memo.put(berlinUrl, detail, T0)

        assertSame(detail, memo.get(berlinUrl, T0 + minutes(2 * 60 + 59)))
        assertNull(memo.get(berlinUrl, T0 + minutes(3 * 60 + 1)))
    }

    @Test
    fun oldestEntryGoesFirstBeyondFiveHundred() {
        val memo = MeteoGateDetailMemo()
        val detail = details.getValue(berlinUrl)

        for (i in 1..501) {
            memo.put("mock://memo/size/$i", detail, T0)
        }

        assertNull(memo.get("mock://memo/size/1", T0))
        assertNotNull(memo.get("mock://memo/size/501", T0))
    }

    @Test
    fun disabledMemoReturnsNullAfterPut() {
        val memo = MeteoGateDetailMemo(enabled = false)

        memo.put(berlinUrl, details.getValue(berlinUrl), T0)

        assertNull(memo.get(berlinUrl, T0))
    }

    @Test
    fun memoHitsWhenOnlyTheQueryOfTheLinkDiffers() {
        val memo = MeteoGateDetailMemo()
        val detail = details.getValue(berlinUrl)

        memo.put("$berlinUrl?Signature=first&Expires=1", detail, T0)

        assertSame(detail, memo.get("$berlinUrl?Signature=second&Expires=2", T0 + minutes(1)))
        assertSame(detail, memo.get(berlinUrl, T0 + minutes(1)))
        assertNull(memo.get("$munichUrl?Signature=first&Expires=1", T0 + minutes(1)))
    }

    @Test
    fun memoHoldsShapesUnderTheSameRules() {
        val memo = MeteoGateDetailMemo()
        val shape = features[0].geometry!!

        memo.putShape("mock://shape/1?Signature=first", shape, T0)

        assertSame(shape, memo.getShape("mock://shape/1?Signature=second", T0 + minutes(2 * 60 + 59)))
        assertNull(memo.getShape("mock://shape/1", T0 + minutes(3 * 60 + 1)))

        for (i in 1..501) memo.putShape("mock://shape/size/$i", shape, T0)
        assertNull(memo.getShape("mock://shape/size/1", T0))
        assertNotNull(memo.getShape("mock://shape/size/501", T0))

        val disabled = MeteoGateDetailMemo(enabled = false)
        disabled.putShape("mock://shape/1", shape, T0)
        assertNull(disabled.getShape("mock://shape/1", T0))
    }

    private fun detail(identifier: String, awarenessLevel: String, polygon: String) = MeteoGateDetailedCap(
        identifier = identifier,
        info = listOf(
            MeteoGateCapInfo(
                event = "Wind Warning",
                parameter = listOf(MeteoGateCapParameter(valueName = "awareness_level", value = awarenessLevel)),
                area = listOf(MeteoGateCapArea(areaDesc = "Test Region", polygon = listOf(polygon)))
            )
        )
    )

    private fun minutes(count: Int): Long = count * 60_000L

    private companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
    }
}
