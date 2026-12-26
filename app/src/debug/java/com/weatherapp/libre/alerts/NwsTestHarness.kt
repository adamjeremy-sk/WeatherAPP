// Puts a made-up alert of the U.S. National Weather Service on the phone, for the test menu of debug builds: a recorded message goes through the real provider.
package com.weatherapp.libre.alerts

import android.content.Context
import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.nws.NwsProvider
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.time.Instant
import java.time.temporal.ChronoUnit

object NwsTestHarness {

    private const val TAG = "NwsTestHarness"

    /** Recorded on 2026-12-24 (docs/sources/nws-2026-12-24): one that is most severe, a watch, and one that is shown in the app only. */
    enum class Fixture(val filename: String, val displayName: String) {
        BLIZZARD_WARNING("blizzard_warning.json", "US 1. Blizzard Warning (Extreme)"),
        FREEZE_WATCH("freeze_watch.json", "US 2. Freeze Watch (Severe)"),
        WINTER_WEATHER_ADVISORY("winter_weather_advisory.json", "US 3. Winter Weather Advisory (in the app only)")
    }

    fun isCovered(location: LocationItem): Boolean = AlertProviderRouter.sourceForCountryCode(location.countryCode) == AlertSource.NWS

    /** Injects [fixture] at each of [locations] that the service covers, in force for a week from now; returns what was injected. */
    suspend fun inject(context: Context, fixture: Fixture, locations: List<LocationItem>, timezoneStr: String? = null): List<UnifiedAlert> =
        withContext(Dispatchers.IO) {
            val recorded = context.assets.open("nws_fixtures/${fixture.filename}").use { it.bufferedReader().readText() }
            val provider = NwsProvider(heldAlerts = { emptyList() }, httpClient = clientAnswering(sentNow(recorded)))
            locations.filter(::isCovered).flatMap { location ->
                val result = provider.fetchAlertsForLocation(location)
                if (result is AlertFetchResult.Failure) Log.w(TAG, "Test alert not read (${errorName(result.cause)})")
                (result as? AlertFetchResult.Success)?.alerts.orEmpty().map { alert ->
                    alert.copy(id = "${alert.id}_${System.currentTimeMillis()}", areaDesc = "${location.displayName} Region (Test)", isTest = true)
                        .also { announce(context, it, location, timezoneStr) }
                }
            }
        }

    /** As a sync does: into the cache, and a notification and a log entry unless the alert is quiet. */
    private suspend fun announce(context: Context, alert: UnifiedAlert, location: LocationItem, timezoneStr: String?) {
        GlobalAlertCache.writeAlertsForLocation(context, location, listOf(alert))
        if (alert.isQuiet) return
        AlertNotificationHelper.postUnifiedAlertNotification(context, alert, location, timezoneStr, isTestFixture = true)
        val now = System.currentTimeMillis()
        AlertLogRepository.saveEntry(
            context,
            AlertLogEntry(
                id = now, timestampUtc = AlertTime.parseOrNull(alert.sent)?.toEpochMilli() ?: now, locationName = location.displayName,
                alertEvent = alert.eventNative, severity = alert.severity.name, isTest = true
            )
        )
    }

    /** The recorded [answer] with the times of its messages moved: the provider leaves out what is over. */
    private fun sentNow(answer: String): String {
        val now = Instant.now()
        val listing = JsonParser.parseString(answer).asJsonObject
        for (feature in listing.getAsJsonArray("features")) {
            val properties: JsonObject = feature.asJsonObject.getAsJsonObject("properties")
            for (name in listOf("sent", "effective", "onset")) properties.addProperty(name, now.toString())
            for (name in listOf("expires", "ends")) properties.addProperty(name, now.plus(7, ChronoUnit.DAYS).toString())
        }
        return listing.toString()
    }

    private fun clientAnswering(body: String): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body.toResponseBody()).build()
    }.build()
}
