// Proves that EcccProvider looks in the right Datamart folders and reports what it could not read.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.EcccMemoEntry
import com.weatherapp.libre.alerts.providers.EcccMemoStore
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.providers.InMemoryEcccMemoStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** Runs on Robolectric so that CAP files go through Android's own XML parser, as on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EcccCoverageTest {

    /** Answers only the exact addresses given to it, 404 for everything else, and records what was asked. */
    private class FakeDatamart {
        private val answers = Collections.synchronizedMap(mutableMapOf<String, Pair<Int, () -> ResponseBody>>())
        val requested: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requested.add(url)
                val (code, body) = answers[url] ?: Pair(404) { "Not Found".toResponseBody() }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Status $code")
                    .body(body())
                    .build()
            }
            .build()

        fun answer(url: String, body: String, code: Int = 200) {
            answers[url] = Pair(code) { body.toResponseBody() }
        }

        fun fail(url: String) = answer(url, "Error", code = 500)

        val asked = CountDownLatch(1)
        val released = CountDownLatch(1)

        /** Keeps the request for [url] open until [released], so that a test can cancel the sync meanwhile. */
        fun hold(url: String) {
            answers[url] = Pair(200) {
                asked.countDown()
                released.await(10, TimeUnit.SECONDS)
                "".toResponseBody()
            }
        }

        /** Serves [sent] and then loses the connection, as OkHttp reports it when a transfer is cut off. */
        fun breakOff(url: String, sent: String) {
            answers[url] = Pair(200) {
                object : ForwardingSource(Buffer().writeUtf8(sent)) {
                    override fun read(sink: Buffer, byteCount: Long): Long {
                        val count = super.read(sink, byteCount)
                        if (count == -1L) throw IOException("unexpected end of stream")
                        return count
                    }
                }.buffer().asResponseBody()
            }
        }
    }

    private val edmonton = LocationItem(
        id = 1L,
        name = "Edmonton",
        admin1 = "Alberta",
        country = "Canada",
        countryCode = "CA",
        latitude = 53.536,
        longitude = -113.515
    )

    private val whitehorse = LocationItem(
        id = 2L,
        name = "Whitehorse",
        admin1 = "Yukon",
        country = "Canada",
        countryCode = "CA",
        latitude = 60.7212,
        longitude = -135.0568
    )

    private val day = "https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/"
    private val dayBefore = "https://dd.weather.gc.ca/20261210/WXO-DD/alerts/cap/20261210/"
    private val capFile = "T_WSCN16_C_CWWG_202612111101_1316540761.cap"
    private val landFile = "T_ABCN00_C_LAND_202612111101_1316540761.cap"
    private val alertId = "urn:oid:2.49.0.1.124.1316540761.2026"
    private val afternoon = "2026-12-11T13:00:00Z"

    private val capXml: String by lazy {
        javaClass.getResourceAsStream("/eccc/$capFile")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun folderPage(vararg hours: String): String =
        hours.joinToString("\n") { "<img src=\"/icons/folder.gif\" alt=\"[DIR]\"> <a href=\"$it/\">$it/</a>" }

    private fun filePage(vararg files: String): String =
        files.joinToString("\n") { "<img src=\"/icons/unknown.gif\" alt=\"[   ]\"> <a href=\"$it\">$it</a>" }

    private fun provider(
        datamart: FakeDatamart,
        now: String = afternoon,
        memoStore: EcccMemoStore = InMemoryEcccMemoStore()
    ): EcccProvider = EcccProvider(
        httpClient = datamart.client,
        memoStore = memoStore,
        clock = Clock.fixed(Instant.parse(now), ZoneOffset.UTC)
    )

    /** Lists [capFile] in CWWG/11/, where ECCC filed it, without answering for the file itself. */
    private fun FakeDatamart.listRealFile() {
        answer("${day}CWWG/", folderPage("11"))
        answer("${day}CWWG/11/", filePage(capFile))
    }

    private fun FakeDatamart.serveRealFile() {
        listRealFile()
        answer("${day}CWWG/11/$capFile", capXml)
    }

    private fun alertsOf(result: AlertFetchResult): List<UnifiedAlert> {
        assertTrue("Expected Success but was $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts
    }

    private fun assertFailure(result: AlertFetchResult) {
        assertTrue("Expected Failure but was $result", result is AlertFetchResult.Failure)
    }

    @Test
    fun a_albertaAlertIsFoundUnderItsRealOffice() = runBlocking {
        val datamart = FakeDatamart().apply { serveRealFile() }

        val alerts = alertsOf(provider(datamart).fetchAlertsForLocation(edmonton))

        assertEquals(listOf(alertId), alerts.map { it.id })
    }

    @Test
    fun b_yesterdaysAlertIsStillFoundAfterMidnightUtc() = runBlocking {
        val datamart = FakeDatamart().apply { serveRealFile() }

        val alerts = alertsOf(provider(datamart, now = "2026-12-12T00:30:00Z").fetchAlertsForLocation(edmonton))

        assertEquals(listOf(alertId), alerts.map { it.id })
    }

    @Test
    fun c_alertFiledOnlyUnderLandIsFound() = runBlocking {
        // LAND holds tornado, severe thunderstorm and tsunami alerts, so no real LAND file exists in winter.
        // This is the real CWWG statement served under a LAND name.
        val datamart = FakeDatamart().apply {
            answer("${day}LAND/", folderPage("11"))
            answer("${day}LAND/11/", filePage(landFile))
            answer("${day}LAND/11/$landFile", capXml)
        }

        val alerts = alertsOf(provider(datamart).fetchAlertsForLocation(edmonton))

        assertEquals(listOf(alertId), alerts.map { it.id })
    }

    @Test
    fun d_anotherProvincesLandFileIsNeverRequested() = runBlocking {
        val ontarioFile = "T_ONCN00_C_LAND_202612111101_0000000001.cap"
        val datamart = FakeDatamart().apply {
            answer("${day}LAND/", folderPage("11"))
            answer("${day}LAND/11/", filePage(ontarioFile, landFile))
            answer("${day}LAND/11/$ontarioFile", capXml)
            answer("${day}LAND/11/$landFile", capXml)
        }

        provider(datamart).fetchAlertsForLocation(edmonton)

        assertFalse(datamart.requested.any { it.endsWith(ontarioFile) })
        assertTrue("The Alberta file of the same page must be read", "${day}LAND/11/$landFile" in datamart.requested)
    }

    @Test
    fun e_unreadableOfficeFolderIsAFailureEvenWhenLandIsEmpty() = runBlocking {
        val datamart = FakeDatamart().apply { fail("${day}CWWG/") }

        assertFailure(provider(datamart).fetchAlertsForLocation(edmonton))
    }

    @Test
    fun f_aFoundAlertIsReturnedEvenWhenLandIsUnreadable() = runBlocking {
        val datamart = FakeDatamart().apply {
            serveRealFile()
            fail("${day}LAND/")
        }

        val alerts = alertsOf(provider(datamart).fetchAlertsForLocation(edmonton))

        assertEquals(listOf(alertId), alerts.map { it.id })
    }

    @Test
    fun g_undownloadableCapFileIsAFailure() = runBlocking {
        val datamart = FakeDatamart().apply {
            listRealFile()
            fail("${day}CWWG/11/$capFile")
        }

        assertFailure(provider(datamart).fetchAlertsForLocation(edmonton))
    }

    @Test
    fun h_capFileCutOffHalfWayIsReadAgainOnTheNextSync() = runBlocking {
        val datamart = FakeDatamart().apply {
            listRealFile()
            answer("${day}CWWG/11/$capFile", capXml.substring(0, capXml.length / 2))
        }
        val provider = provider(datamart)

        val first = alertsOf(provider.fetchAlertsForLocation(edmonton))
        datamart.serveRealFile()
        val second = alertsOf(provider.fetchAlertsForLocation(edmonton))

        assertEquals(emptyList<String>(), first.map { it.id })
        assertEquals(listOf(alertId), second.map { it.id })
    }

    @Test
    fun i_nothingFiledAnywhereIsSuccessWithoutAlerts() = runBlocking {
        val alerts = alertsOf(provider(FakeDatamart()).fetchAlertsForLocation(edmonton))

        assertEquals(0, alerts.size)
    }

    @Test
    fun j_whitehorseReadsItsOwnOfficeAndLandButNeverOntario() = runBlocking {
        val datamart = FakeDatamart()

        provider(datamart).fetchAlertsForLocation(whitehorse)

        assertFalse(datamart.requested.any { "/CWTO/" in it })
        assertEquals(
            setOf("${day}CWVR/", "${day}LAND/", "${dayBefore}CWVR/", "${dayBefore}LAND/"),
            datamart.requested.toSet()
        )
    }

    @Test
    fun k_downloadThatBreaksOffIsAFailureAndDoesNotHang() = runBlocking {
        val datamart = FakeDatamart().apply {
            listRealFile()
            breakOff("${day}CWWG/11/$capFile", capXml.substring(0, capXml.length / 2))
        }

        val result = withTimeout(10_000) { provider(datamart).fetchAlertsForLocation(edmonton) }

        assertFailure(result)
        assertEquals("unexpected end of stream", (result as AlertFetchResult.Failure).cause.message)
    }

    @Test
    fun l_unreadableHourFolderIsAFailureButAMissingOneIsNot() = runBlocking {
        val unreadable = FakeDatamart().apply {
            answer("${day}CWWG/", folderPage("11"))
            fail("${day}CWWG/11/")
        }
        val missing = FakeDatamart().apply { answer("${day}CWWG/", folderPage("11")) }

        assertFailure(provider(unreadable).fetchAlertsForLocation(edmonton))
        assertEquals(0, alertsOf(provider(missing).fetchAlertsForLocation(edmonton)).size)
        assertTrue("${day}CWWG/11/" in missing.requested)
    }

    @Test
    fun m_emptyOrMalformedCapFileIsReadAgainOnTheNextSync() = runBlocking {
        for (unreadable in listOf("", "<alert></alert>")) {
            val datamart = FakeDatamart().apply {
                listRealFile()
                answer("${day}CWWG/11/$capFile", unreadable)
            }
            val provider = provider(datamart)

            val first = alertsOf(provider.fetchAlertsForLocation(edmonton))
            datamart.serveRealFile()
            val second = alertsOf(provider.fetchAlertsForLocation(edmonton))

            assertEquals(emptyList<String>(), first.map { it.id })
            assertEquals(listOf(alertId), second.map { it.id })
        }
    }

    @Test
    fun n_canadianLocationWithoutAProvinceFindsItsAlertAndIsMemoizedUnderCa() = runBlocking {
        val datamart = FakeDatamart().apply { serveRealFile() }
        val memoStore = InMemoryEcccMemoStore()

        val alerts = alertsOf(provider(datamart, memoStore = memoStore).fetchAlertsForLocation(edmonton.copy(admin1 = null)))

        assertEquals(listOf(alertId), alerts.map { it.id })
        assertEquals(true, memoStore.get("eccc_memo_en_CA_53.536_-113.515_$capFile")?.matched)
    }

    @Test
    fun o_capFileCutOffBetweenTwoElementsDoesNotHang() {
        val datamart = FakeDatamart().apply {
            listRealFile()
            answer("${day}CWWG/11/$capFile", capXml.substringBefore("</area>"))
        }
        val result = AtomicReference<AlertFetchResult>()

        // A parser that spins cannot be cancelled, so the sync runs in a thread that may be left behind.
        val sync = thread(isDaemon = true) {
            result.set(runBlocking { provider(datamart).fetchAlertsForLocation(edmonton) })
        }
        sync.join(10_000)

        assertFalse("Still parsing after 10 s in ${sync.stackTrace.take(6)}", sync.isAlive)
        assertEquals(0, alertsOf(result.get()).size)
    }

    /** The ids found for a place in Quebec when the real [file] is served in [folder] and nothing else is filed. */
    private fun idsFoundInQuebec(place: LocationItem, now: String, folder: String, file: String): List<String> {
        val xml = javaClass.getResourceAsStream("/eccc/$file")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val hour = folder.removeSuffix("/").substringAfterLast("/")
        val datamart = FakeDatamart().apply {
            answer(folder.removeSuffix("$hour/"), folderPage(hour))
            answer(folder, filePage(file))
            answer("$folder$file", xml)
        }
        return runBlocking { alertsOf(provider(datamart, now).fetchAlertsForLocation(place)) }.map { it.id }
    }

    @Test
    fun p_gatineauWarningFiledByTheOntarioOfficeIsFound() {
        val gatineau = edmonton.copy(name = "Gatineau", admin1 = "Quebec", latitude = 45.4765, longitude = -75.7013)

        val ids = idsFoundInQuebec(
            gatineau,
            now = "2026-11-27T06:00:00Z",
            folder = "https://dd.weather.gc.ca/20261127/WXO-DD/alerts/cap/20261127/CWTO/05/",
            file = "T_WZCN90_C_CWTO_202611270508_2425770882.cap"
        )

        assertEquals(listOf("urn:oid:2.49.0.1.124.2425770882.2026"), ids)
    }

    @Test
    fun q_ilesDeLaMadeleineWarningFiledByTheAtlanticOfficeIsFound() {
        val capAuxMeules = edmonton.copy(name = "Cap-aux-Meules", admin1 = "Quebec", latitude = 47.3786, longitude = -61.8608)

        val ids = idsFoundInQuebec(
            capAuxMeules,
            now = "2026-12-01T10:00:00Z",
            folder = "https://dd.weather.gc.ca/20261201/WXO-DD/alerts/cap/20261201/CWHX/08/",
            file = "T_WWCN13_C_CWHX_202612010848_3580549950.cap"
        )

        assertEquals(listOf("urn:oid:2.49.0.1.124.3580549950.2026"), ids)
    }

    @Test
    fun r_alertFiledSixteenHoursEarlierIsStillFound() = runBlocking {
        val datamart = FakeDatamart().apply { serveRealFile() }

        // The file was sent at 11:02:59Z the day before.
        val alerts = alertsOf(provider(datamart, now = "2026-12-12T03:02:59Z").fetchAlertsForLocation(edmonton))

        assertEquals(listOf(alertId), alerts.map { it.id })
    }

    @Test
    fun s_incompleteSyncAddsWhatEarlierSyncsReadForThisLocationOnly() = runBlocking {
        fun remembered(id: String) = EcccMemoEntry(
            matched = true,
            alert = UnifiedAlert(
                id = id,
                source = AlertSource.ECCC,
                locationLat = 0.0,
                locationLon = 0.0,
                severity = AlertSeverity.YELLOW,
                eventNative = "wind",
                headline = null,
                description = null,
                instruction = null,
                onset = null,
                expires = null,
                areaDesc = null
            )
        )
        val memoStore = InMemoryEcccMemoStore().apply {
            put("eccc_memo_en_CWWG_53.536_-113.515_earlier.cap", remembered("here"))
            put("eccc_memo_en_CWWG_53.536_-113.5157_earlier.cap", remembered("a place whose longitude starts alike"))
            put("eccc_memo_en_CWTO_53.536_-113.515_earlier.cap", remembered("another office"))
        }
        val complete = FakeDatamart().apply { serveRealFile() }
        val incomplete = FakeDatamart().apply {
            serveRealFile()
            fail("${day}LAND/")
        }

        val completeIds = alertsOf(provider(complete, memoStore = memoStore).fetchAlertsForLocation(edmonton)).map { it.id }
        val incompleteIds = alertsOf(provider(incomplete, memoStore = memoStore).fetchAlertsForLocation(edmonton)).map { it.id }

        assertEquals(listOf(alertId), completeIds)
        assertEquals(setOf(alertId, "here"), incompleteIds.toSet())
        assertEquals("An alert already in the result is not added twice", 2, incompleteIds.size)
    }

    /** How the sync ends when it is cancelled while [url] is being read: what it returned, or what it threw. */
    private fun outcomeWhenCancelledWhileReading(url: String, datamart: FakeDatamart): Any? {
        val outcome = AtomicReference<Any>()
        datamart.hold(url)
        runBlocking {
            val sync = launch(Dispatchers.Default) {
                outcome.set(
                    try {
                        provider(datamart).fetchAlertsForLocation(edmonton)
                    } catch (e: Throwable) {
                        e
                    }
                )
            }
            assertTrue("$url was never asked for", datamart.asked.await(10, TimeUnit.SECONDS))
            sync.cancelAndJoin()
        }
        datamart.released.countDown()
        return outcome.get()
    }

    private fun assertCancelled(outcome: Any?) =
        assertTrue("Expected a CancellationException but was $outcome", outcome is CancellationException)

    @Test
    fun t_cancellationWhileListingAnOfficeFolderIsRethrown() {
        assertCancelled(outcomeWhenCancelledWhileReading("${day}CWWG/", FakeDatamart()))
    }

    @Test
    fun u_cancellationWhileListingAnHourFolderIsRethrown() {
        val datamart = FakeDatamart().apply { answer("${day}CWWG/", folderPage("11")) }

        assertCancelled(outcomeWhenCancelledWhileReading("${day}CWWG/11/", datamart))
    }

    @Test
    fun v_cancellationDuringADownloadIsRethrown() {
        val datamart = FakeDatamart().apply { listRealFile() }

        assertCancelled(outcomeWhenCancelledWhileReading("${day}CWWG/11/$capFile", datamart))
    }
}
