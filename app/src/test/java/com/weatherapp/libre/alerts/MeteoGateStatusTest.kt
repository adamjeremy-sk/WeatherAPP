// Tests that a European message which its agency marks as a test, an exercise or a draft is not shown and ends nothing (R5.1, audit L2).
package com.weatherapp.libre.alerts

import com.google.gson.Gson
import com.google.gson.JsonNull
import com.google.gson.JsonPrimitive
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateApi
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailedCap
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteoGateStatusTest {

    private val gson = Gson()

    /** The service, whose message [id] has [status] in its JSON; without the field when null. */
    private class WithStatus(private val service: FakeMeteoGate, private val gson: Gson, private val id: String, private val status: String?) :
        MeteoGateApi by service {
        override suspend fun getDetailedCapJson(url: String): MeteoGateDetailedCap {
            val json = gson.toJsonTree(service.getDetailedCapJson(url)).asJsonObject
            json.remove("status")
            if ("/$id.json" in url && status != null) json.add("status", if (status == "null") JsonNull.INSTANCE else JsonPrimitive(status))
            return gson.fromJson(json, MeteoGateDetailedCap::class.java)
        }
    }

    private fun idsWith(service: FakeMeteoGate, id: String, status: String?): List<Pair<String, String>> = runBlocking {
        val result = MeteoAlarmProvider(
            api = WithStatus(service, gson, id, status),
            detailMemo = MeteoGateDetailMemo(),
            nowMillis = { T0 },
            liveLinks = MeteoGateLiveLinks(),
            phoneLanguage = { "en" }
        ).fetchAlertsForLocation(BERLIN)
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        (result as AlertFetchResult.Success).alerts.map { it.id to it.msgType }
    }

    @Test
    fun onlyAnActualMessageIsShownAndAMissingStatusCountsAsActual() {
        val service = FakeMeteoGate({ T0 }).apply { addWarning("w", T0 - HOUR) }

        for (status in listOf("Test", "Exercise", "System", "Draft", "test")) {
            assertEquals("Status $status", emptyList<Any>(), idsWith(service, "w", status))
        }
        for (status in listOf("Actual", "actual", " Actual ", "", "null", null)) {
            assertEquals("Status $status", listOf("cap.w" to "Alert"), idsWith(service, "w", status))
        }
    }

    @Test
    fun aTestThatNamesARealWarningNeitherReplacesNorCancelsIt() {
        for (msgType in listOf("Update", "Cancel")) {
            val service = FakeMeteoGate({ T0 }).apply {
                addWarning("w", T0 - 2 * HOUR)
                addWarning("drill", T0 - HOUR, msgType = msgType, references = "sender@test,cap.w,2026-12-14T19:00:00+00:00")
            }

            assertEquals("A $msgType", listOf("cap.w" to "Alert"), idsWith(service, "drill", "Exercise"))
        }
    }

    /** Two syncs of one phone: [id] is in force in the first, which fetches its message, and superseded in the second. */
    private fun idsOnceSuperseded(status: String): List<Pair<String, String>> {
        val service = FakeMeteoGate({ T0 }).apply { addWarning("w", T0 - HOUR) }
        val provider = MeteoAlarmProvider(
            api = WithStatus(service, gson, "w", status), detailMemo = MeteoGateDetailMemo(), nowMillis = { T0 },
            liveLinks = MeteoGateLiveLinks(), phoneLanguage = { "en" }
        )
        runBlocking { provider.fetchAlertsForLocation(BERLIN) }
        service.supersede("w")
        val result = runBlocking { provider.fetchAlertsForLocation(BERLIN) }
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts.map { it.id to it.msgType }
    }

    @Test
    fun aTestThatIsOverIsNotReportedAsEnded() {
        assertEquals("Sanity: a real one is", listOf("cap.w" to "Cancel"), idsOnceSuperseded("Actual"))

        assertEquals(emptyList<Any>(), idsOnceSuperseded("Test"))
    }

    private companion object {
        const val T0 = MeteoGateSyncRig.T0
        const val HOUR = MeteoGateSyncRig.HOUR
    }
}
