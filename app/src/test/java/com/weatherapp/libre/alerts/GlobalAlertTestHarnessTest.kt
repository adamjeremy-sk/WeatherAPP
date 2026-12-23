package com.weatherapp.libre.alerts

import android.content.Context
import com.google.gson.JsonParser
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateApi
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateBasicProperties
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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlobalAlertTestHarnessTest {

    @Test
    fun testMockMeteoGateApiParsesAndMapsSeverity() = runBlocking {
        val mockCollection = MeteoGateFeatureCollection(
            features = listOf(
                MeteoGateFeature(
                    id = "test_feature_01",
                    properties = MeteoGateBasicProperties(countryCode = "FR"),
                    links = listOf(
                        MeteoGateLink(rel = "json", type = "application/json", href = "mock://detail/1")
                    ),
                    geometry = MeteoGateGeometry(
                        type = "Polygon",
                        coordinates = JsonParser.parseString("[[[2.0,48.0],[2.0,49.0],[3.0,49.0],[3.0,48.0],[2.0,48.0]]]")
                    )
                )
            )
        )

        val mockDetail = MeteoGateDetailedCap(
            identifier = "test_feature_01",
            info = listOf(
                MeteoGateCapInfo(
                    event = "Wind Warning",
                    headline = "Extreme Wind Warning",
                    parameter = listOf(
                        MeteoGateCapParameter(valueName = "awareness_level", value = "4; red; Extreme")
                    ),
                    area = listOf(
                        MeteoGateCapArea(
                            areaDesc = "Paris Region",
                            polygon = listOf("48.0,2.0 49.0,2.0 49.0,3.0 48.0,3.0 48.0,2.0")
                        )
                    )
                )
            )
        )

        val mockApi = object : MeteoGateApi {
            override suspend fun getWarningsForCountry(
                countryCode: String,
                datetime: String,
                active: String,
                language: String?,
                awarenessLevel: String?,
                page: Int
            ) = Response.success(mockCollection)
            override suspend fun getDetailedCapJson(url: String) = mockDetail
            override suspend fun getShape(url: String) = MeteoGateShapeFile()
        }

        val provider = MeteoAlarmProvider(api = mockApi, detailMemo = MeteoGateDetailMemo())
        val location = LocationItem(
            id = 500L,
            name = "Paris",
            country = "France",
            countryCode = "FR",
            latitude = 48.8566,
            longitude = 2.3522
        )

        val result = provider.fetchAlertsForLocation(location)
        assertTrue(result is AlertFetchResult.Success)
        val alerts = (result as AlertFetchResult.Success).alerts
        assertEquals(1, alerts.size)
        assertEquals("test_feature_01", alerts[0].id)
        assertEquals(AlertSeverity.RED, alerts[0].severity)
        assertEquals(AlertSource.METEOALARM, alerts[0].source)
        assertEquals(48.8566, alerts[0].locationLat, 0.0001)
        assertEquals(2.3522, alerts[0].locationLon, 0.0001)
    }

    @Test
    fun testEcccInjectionSavesAlertLogEntry() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        AlertLogRepository.clearAll(context)

        val location = LocationItem(
            id = 600L,
            name = "Toronto",
            admin1 = "Ontario",
            country = "Canada",
            countryCode = "CA",
            latitude = 43.6532,
            longitude = -79.3832
        )

        val injected = GlobalAlertTestHarness.injectEcccTestFixture(
            context = context,
            fixture = GlobalAlertTestHarness.EcccTestFixture.TORNADO_WARNING,
            locations = listOf(location),
            timezoneStr = "America/Toronto"
        )

        assertTrue("Expected at least one injected ECCC test alert", injected.isNotEmpty())

        val entries = AlertLogRepository.getAllEntries(context)
        assertEquals("Expected exactly 1 alert log entry", 1, entries.size)

        val entry = entries.first()
        assertTrue("Expected isTest to be true", entry.isTest)
        assertEquals(location.displayName, entry.locationName)
        assertTrue("Expected non-blank severity", entry.severity.isNotBlank())
    }

    @Test
    fun testGlobalInjectionSavesAlertLogEntry() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        AlertLogRepository.clearAll(context)

        val location = LocationItem(
            id = 700L,
            name = "Paris",
            admin1 = "Ile-de-France",
            country = "France",
            countryCode = "FR",
            latitude = 48.8566,
            longitude = 2.3522
        )

        val injected = GlobalAlertTestHarness.injectGlobalTestFixture(
            context = context,
            fixture = GlobalAlertTestHarness.GlobalTestFixture.RED_WIND,
            locations = listOf(location),
            timezoneStr = "Europe/Paris"
        )

        assertTrue("Expected at least one injected global test alert", injected.isNotEmpty())

        val entries = AlertLogRepository.getAllEntries(context)
        assertEquals("Expected exactly 1 alert log entry", 1, entries.size)

        val entry = entries.first()
        assertTrue("Expected isTest to be true", entry.isTest)
        assertEquals(location.displayName, entry.locationName)
        assertTrue("Expected non-blank severity", entry.severity.isNotBlank())
    }

    @Test
    fun testGlobalInjectionGivesEachTabItsOwnAlert() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()

        // Far apart, so the fixture re-stamped around one does not cover the other.
        val paris = LocationItem(
            id = 701L,
            name = "Paris",
            admin1 = "Ile-de-France",
            country = "France",
            countryCode = "FR",
            latitude = 48.8566,
            longitude = 2.3522
        )
        val rome = LocationItem(
            id = 702L,
            name = "Rome",
            admin1 = "Lazio",
            country = "Italy",
            countryCode = "IT",
            latitude = 41.9028,
            longitude = 12.4964
        )

        val injected = GlobalAlertTestHarness.injectGlobalTestFixture(
            context = context,
            fixture = GlobalAlertTestHarness.GlobalTestFixture.RED_WIND,
            locations = listOf(paris, rome),
            timezoneStr = "Europe/Paris"
        )

        // The harness labels each injected alert with its tab's name.
        assertEquals(1, injected.count { it.areaDesc == "${paris.displayName} Region (Test)" })
        assertEquals(1, injected.count { it.areaDesc == "${rome.displayName} Region (Test)" })
        // What posts them again from the cache must know that they are tests.
        assertEquals("isTest as cached", listOf(true, true), listOf(paris, rome).flatMap { GlobalAlertCache.readAlertsForLocation(context, it) }.map { it.isTest })
    }
}
