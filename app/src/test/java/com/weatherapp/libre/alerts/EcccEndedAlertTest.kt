// Proves that the alert shown is the part of an ECCC message that covers the location, and that an ended one clears.
package com.weatherapp.libre.alerts

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.work.testing.TestListenableWorkerBuilder
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.DefaultEcccMemoStore
import com.weatherapp.libre.alerts.providers.EcccMemoStore
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.providers.InMemoryEcccMemoStore
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EcccEndedAlertTest {

    /** A CAP file as ECCC files it: UTC day, hour folder, name and content. */
    private class CapFile(val day: String, val hour: String, val name: String, val xml: String)

    /** One `<info>` block of a synthetic message. */
    private class Block(
        val event: String,
        val severity: String,
        val polygon: String,
        val expires: String = "2026-12-11T18:00:00Z",
        val ended: Boolean = false
    )

    private fun place(name: String, admin1: String, latitude: Double, longitude: Double) = LocationItem(
        name = name,
        admin1 = admin1,
        country = "Canada",
        countryCode = "CA",
        latitude = latitude,
        longitude = longitude
    )

    private val york = place("York", "Manitoba", 56.905, -90.82)
    private val churchill = place("Churchill", "Manitoba", 57.848, -94.074)
    private val edmonton = place("Edmonton", "Alberta", 53.536, -113.515)

    private val aroundEdmonton = "53.0,-114.0 54.0,-114.0 54.0,-113.0 53.0,-113.0 53.0,-114.0"
    private val aroundChurchill = "57.0,-95.0 58.0,-95.0 58.0,-93.0 57.0,-93.0 57.0,-95.0"

    private fun realXml(name: String): String =
        javaClass.getResourceAsStream("/eccc/$name")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun mixedFile(): CapFile {
        val name = "T_WWCN12_C_CWWG_202612062011_3168462660.cap"
        return CapFile("20261206", "20", name, realXml(name))
    }

    // The cache drops expired alerts by the real clock and these two files expired on 2026-12-11. Only their
    // <expires> values are moved, to the year 2099; everything else is the real text.
    private fun edmontonFile(hour: String, name: String): CapFile {
        val xml = realXml(name)
        val moved = xml.replace("<expires>2026-", "<expires>2099-")
        assertTrue("No <expires> value was moved in $name", moved != xml)
        return CapFile("20261211", hour, name, moved)
    }

    private fun inEffectFile() = edmontonFile("11", "T_WSCN16_C_CWWG_202612111101_1316540761.cap")
    private fun endedFile() = edmontonFile("12", "T_WSCN16_C_CWWG_202612111207_2631549975.cap")

    private fun syntheticFile(vararg blocks: Block): CapFile {
        val infos = blocks.joinToString("\n") { block ->
            """
              <info>
                <language>en-CA</language>
                <event>${block.event}</event>
                <responseType>${if (block.ended) "AllClear" else "Monitor"}</responseType>
                <urgency>${if (block.ended) "Past" else "Immediate"}</urgency>
                <severity>${block.severity}</severity>
                <certainty>Observed</certainty>
                <expires>${block.expires}</expires>
                <headline>${block.event} headline</headline>
                <area>
                  <areaDesc>${block.event} area</areaDesc>
                  <polygon>${block.polygon}</polygon>
                </area>
              </info>
            """.trimIndent()
        }
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
              <identifier>urn:oid:synthetic</identifier>
              <sender>cap-pac@canada.ca</sender>
              <sent>2026-12-11T12:00:00Z</sent>
              <status>Actual</status>
              <msgType>Update</msgType>
              <scope>Public</scope>
              $infos
            </alert>"""
        return CapFile("20261211", "12", "T_WSCN16_C_CWWG_202612111200_0000000001.cap", xml)
    }

    /** The provider when office CWWG holds exactly [files] and the folder of [unreadableHour] answers 500. */
    private fun provider(
        now: String,
        files: List<CapFile>,
        memoStore: EcccMemoStore = InMemoryEcccMemoStore(),
        unreadableHour: String? = null
    ): EcccProvider {
        val pages = mutableMapOf<String, String>()
        for (file in files) {
            val office = "https://dd.weather.gc.ca/${file.day}/WXO-DD/alerts/cap/${file.day}/CWWG/"
            pages[office] = pages[office].orEmpty() + "<a href=\"${file.hour}/\">${file.hour}/</a>\n"
            pages["$office${file.hour}/"] = "<a href=\"${file.name}\">${file.name}</a>"
            pages["$office${file.hour}/${file.name}"] = file.xml
        }
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val page = pages[url]
                val code = when {
                    unreadableHour != null && url.endsWith("/CWWG/$unreadableHour/") -> 500
                    page == null -> 404
                    else -> 200
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Status")
                    .body((page ?: "Not Found").toResponseBody())
                    .build()
            }
            .build()
        return EcccProvider(client, memoStore, Clock.fixed(Instant.parse(now), ZoneOffset.UTC))
    }

    /** What EcccProvider returns for [location] when office CWWG holds exactly [files]. */
    private fun fetch(location: LocationItem, now: String, vararg files: CapFile): List<UnifiedAlert> {
        val result = runBlocking { provider(now, files.toList()).fetchAlertsForLocation(location) }
        assertTrue("Expected Success but was $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts
    }

    private fun fetchSynthetic(vararg blocks: Block): UnifiedAlert =
        fetch(edmonton, "2026-12-11T13:00:00Z", syntheticFile(*blocks)).single()

    private fun syncToCache(vararg files: CapFile): List<UnifiedAlert> {
        val context = RuntimeEnvironment.getApplication()
        val alerts = fetch(edmonton, "2026-12-11T13:00:00Z", *files)
        GlobalAlertCache.writeAlertsForLocation(context, edmonton, alerts)
        return GlobalAlertCache.readAlertsForLocation(context, edmonton)
    }

    @Test
    fun a_mixedMessageShowsTheWarningInEffectWhereItIsInEffect() {
        val alert = fetch(york, "2026-12-06T21:00:00Z", mixedFile()).single()

        assertEquals(AlertSeverity.YELLOW, alert.severity)
        assertEquals("yellow warning - blizzard - in effect", alert.headline)
        assertEquals("2026-12-07T07:59:01Z", alert.expires)
        assertEquals("Update", alert.msgType)
    }

    @Test
    fun b_mixedMessageIsACancelWhereTheWarningHasEnded() {
        val alert = fetch(churchill, "2026-12-06T21:00:00Z", mixedFile()).single()

        assertEquals("Cancel", alert.msgType)
    }

    @Test
    fun c1_endedMessageClearsTheAlertAnEarlierSyncCached() {
        assertEquals(1, syncToCache(inEffectFile()).size)
        assertEquals(0, syncToCache(inEffectFile(), endedFile()).size)
    }

    @Test
    fun c2_endedMessageClearsTheAlertWithinOneSync() {
        assertEquals(0, syncToCache(inEffectFile(), endedFile()).size)
    }

    @Test
    fun d_laterBlockThatCoversTheLocationIsTheOneShown() {
        val alert = fetchSynthetic(
            Block("wind", "Minor", aroundChurchill, expires = "2026-12-11T14:00:00Z"),
            Block("tornado", "Extreme", aroundEdmonton, expires = "2026-12-11T16:30:00Z")
        )

        assertEquals(AlertSeverity.RED, alert.severity)
        assertEquals("tornado", alert.eventNative)
        assertEquals("tornado headline", alert.headline)
        assertEquals("2026-12-11T16:30:00Z", alert.expires)
        assertEquals("tornado area", alert.areaDesc)
        assertEquals("Update", alert.msgType)
    }

    @Test
    fun e1_activeBlockWinsOverAnEndedOneBeforeIt() {
        val alert = fetchSynthetic(
            Block("wind", "Minor", aroundEdmonton, ended = true),
            Block("snowfall", "Moderate", aroundEdmonton)
        )

        assertEquals("snowfall", alert.eventNative)
        assertEquals(AlertSeverity.YELLOW, alert.severity)
        assertEquals("Update", alert.msgType)
    }

    @Test
    fun e2_activeBlockWinsOverAnEndedOneAfterIt() {
        val alert = fetchSynthetic(
            Block("snowfall", "Moderate", aroundEdmonton),
            Block("wind", "Minor", aroundEdmonton, ended = true)
        )

        assertEquals("snowfall", alert.eventNative)
        assertEquals(AlertSeverity.YELLOW, alert.severity)
        assertEquals("Update", alert.msgType)
    }

    @Test
    fun f1_moreSevereBlockWinsWhenItComesLast() {
        val alert = fetchSynthetic(
            Block("wind", "Moderate", aroundEdmonton),
            Block("tornado", "Extreme", aroundEdmonton)
        )

        assertEquals("tornado", alert.eventNative)
        assertEquals(AlertSeverity.RED, alert.severity)
    }

    @Test
    fun f2_moreSevereBlockWinsWhenItComesFirst() {
        val alert = fetchSynthetic(
            Block("tornado", "Extreme", aroundEdmonton),
            Block("wind", "Moderate", aroundEdmonton)
        )

        assertEquals("tornado", alert.eventNative)
        assertEquals(AlertSeverity.RED, alert.severity)
    }

    @Test
    fun g_cachedWarningStaysWhenALaterResultDoesNotContainIt() {
        val context = RuntimeEnvironment.getApplication()
        fun warning(id: String) = UnifiedAlert(
            id = id,
            source = AlertSource.ECCC,
            locationLat = edmonton.latitude,
            locationLon = edmonton.longitude,
            severity = AlertSeverity.RED,
            eventNative = "tornado",
            headline = null,
            description = null,
            instruction = null,
            onset = null,
            expires = "2099-12-11T18:00:00Z",
            areaDesc = null,
            sent = "2026-12-11T12:00:00Z"
        )

        // EcccProvider returns such a list when the folder that holds the first warning could not be read.
        GlobalAlertCache.writeAlertsForLocation(context, edmonton, listOf(warning("first")))
        GlobalAlertCache.writeAlertsForLocation(context, edmonton, listOf(warning("second")))
        val afterAnotherWarning = GlobalAlertCache.readAlertsForLocation(context, edmonton)
        GlobalAlertCache.writeAlertsForLocation(context, edmonton, emptyList())
        val afterAnEmptyList = GlobalAlertCache.readAlertsForLocation(context, edmonton)

        assertEquals(setOf("first", "second"), afterAnotherWarning.map { it.id }.toSet())
        assertEquals(setOf("first", "second"), afterAnEmptyList.map { it.id }.toSet())
    }

    /**
     * Three syncs of the real worker: the warning is in effect, then ended, and then the hour folder that
     * holds the end of it cannot be read, so that only the older "in effect" file is listed.
     */
    private fun assertEndedWarningStaysCleared(memoStore: EcccMemoStore) {
        val context = RuntimeEnvironment.getApplication()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE).edit()
            .putInt("app_location_tab_count", 1)
            .putInt("app_alert_consent_state", LocationPreferences.ALERT_CONSENT_OPT_IN)
            .apply()
        LocationPreferences(context).saveTabLocation(0, edmonton)
        runBlocking { AlertLogRepository.clearAll(context) }
        val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        /** Runs the worker once and tells what is cached, what is shown, and how often it has alerted so far. */
        fun sync(provider: EcccProvider): String {
            val worker = TestListenableWorkerBuilder.from(context, AlertSyncWorker::class.java).build()
            worker.providerOverride = provider
            runBlocking { worker.doWork() }
            val cached = GlobalAlertCache.readAlertsForLocation(context, edmonton).size
            return "cached $cached, shown ${notifications.activeNotifications.size}, " +
                "alerted ${AlertLogRepository.getAllEntries(context).size}"
        }

        val bothFiles = listOf(inEffectFile(), endedFile())
        val inEffect = sync(provider("2026-12-11T11:30:00Z", listOf(inEffectFile()), memoStore))
        val ended = sync(provider("2026-12-11T12:30:00Z", bothFiles, memoStore))
        val incomplete = sync(provider("2026-12-11T12:45:00Z", bothFiles, memoStore, unreadableHour = "12"))

        assertEquals("cached 1, shown 1, alerted 1", inEffect)
        assertEquals("cached 0, shown 0, alerted 1", ended)
        assertEquals("cached 0, shown 0, alerted 1", incomplete)
    }

    @Test
    fun h_endedWarningDoesNotComeBackWhenALaterSyncIsIncomplete() {
        assertEndedWarningStaysCleared(InMemoryEcccMemoStore())
    }

    @Test
    fun i_endedWarningDoesNotComeBackWithTheMemoStoreOfTheApp() {
        DefaultEcccMemoStore.clear()
        try {
            assertEndedWarningStaysCleared(DefaultEcccMemoStore)
        } finally {
            DefaultEcccMemoStore.clear()
        }
    }
}
