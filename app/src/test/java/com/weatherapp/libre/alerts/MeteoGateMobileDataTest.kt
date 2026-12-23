// Tests that a country's listing is kept between syncs, so that a sync downloads only what is new.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.MUNICH
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.httpError
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateAttempts
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant

class MeteoGateMobileDataTest {

    @get:Rule
    val cache = TemporaryFolder()

    private var clock = T0
    private val service = FakeMeteoGate({ clock })
    private val berlinBox = square(13.0, 52.0, 14.0, 53.0)
    private val munichBox = square(11.0, 48.0, 12.0, 49.0)

    // What the process remembers besides the file; a restart forgets it.
    private var memo = MeteoGateDetailMemo()
    private var liveLinks = MeteoGateLiveLinks()
    private var attempts = MeteoGateAttempts()

    private fun restartProcess() {
        memo = MeteoGateDetailMemo()
        liveLinks = MeteoGateLiveLinks()
        attempts = MeteoGateAttempts()
    }

    private val germanFile: File get() = File(cache.root, "meteogate/DE.json")

    /** One tab of one sync, with its own provider, as the router makes them. */
    private fun fetch(location: LocationItem = BERLIN): AlertFetchResult = runBlocking {
        MeteoAlarmProvider(
            api = service,
            detailMemo = memo,
            nowMillis = { clock },
            cacheDirectory = cache.root,
            liveLinks = liveLinks,
            phoneLanguage = { "en" },
            attempts = attempts
        ).fetchAlertsForLocation(location)
    }

    private fun assertAlerts(result: AlertFetchResult, vararg ids: String) {
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        assertEquals(ids.toSet(), (result as AlertFetchResult.Success).alerts.map { it.id }.toSet())
    }

    private fun assertRequests(listings: Int, shapes: Int, messages: Int) {
        assertEquals("listing requests", listings, service.listRequests.size)
        assertEquals("shape requests", shapes, service.shapeRequests.size)
        assertEquals("message requests", messages, service.messageRequests.size)
        service.forgetRequests()
    }

    /** Berlin's warning is listed, matched and kept at T0. */
    private fun firstSync() {
        service.addWarning("berlin", T0 - 2 * HOUR, box = berlinBox)
        assertAlerts(fetch(), "cap.berlin")
        assertRequests(listings = 5, shapes = 1, messages = 1)
    }

    @Test
    fun secondSyncAsksOnlyForWhatWasSentSince() {
        firstSync()

        clock = T0 + 15 * MINUTE
        assertAlerts(fetch(), "cap.berlin")

        val request = service.listRequests.single()
        assertEquals(Instant.ofEpochMilli(T0 - 10 * MINUTE), request.sentFrom)
        assertEquals(Instant.ofEpochMilli(clock + 5 * MINUTE), request.sentTo)
        assertRequests(listings = 1, shapes = 0, messages = 0)
    }

    @Test
    fun secondSyncAfterARestartUsesTheFile() {
        firstSync()

        restartProcess()
        clock = T0 + 15 * MINUTE

        assertAlerts(fetch(), "cap.berlin")
        assertRequests(listings = 1, shapes = 0, messages = 0)
    }

    @Test
    fun warningSentSinceIsAdded() {
        firstSync()

        clock = T0 + 15 * MINUTE
        service.addWarning("fresh", T0 + 5 * MINUTE, box = berlinBox)

        assertAlerts(fetch(), "cap.berlin", "cap.fresh")
        // What is new, and whether it superseded Berlin's warning.
        assertRequests(listings = 1 + 1, shapes = 1, messages = 1)
    }

    @Test
    fun fullListingAfterThreeHoursKeepsShapesAndMessages() {
        firstSync()

        restartProcess()
        clock = T0 + 180 * MINUTE
        assertAlerts(fetch(), "cap.berlin")
        assertRequests(listings = 1, shapes = 0, messages = 0)

        clock = T0 + 181 * MINUTE
        assertAlerts(fetch(), "cap.berlin")
        assertRequests(listings = 5, shapes = 0, messages = 0)
    }

    @Test
    fun supersededWarningGoesAtTheNextFullListing() {
        firstSync()
        service.supersede("berlin")

        clock = T0 + 15 * MINUTE
        assertAlerts(fetch(), "cap.berlin")

        clock = T0 + 181 * MINUTE
        val ended = (fetch() as AlertFetchResult.Success).alerts.single()
        assertEquals("cap.berlin Cancel", "${ended.id} ${ended.msgType}")
    }

    @Test
    fun tabsOfOneCountryShareTheListing() {
        service.addWarning("munich", T0 - HOUR, shape = munichBox, box = munichBox)
        firstSync()

        // The sync went on for a while before it came to the second tab.
        clock = T0 + MINUTE
        assertAlerts(fetch(MUNICH), "cap.munich")

        assertRequests(listings = 0, shapes = 1, messages = 1)
    }

    @Test
    fun corruptFileIsIgnored() {
        firstSync()
        restartProcess()
        clock = T0 + 15 * MINUTE

        for (text in listOf("{ not json", "", "null", "[]", "{\"version\":4}", "{\"version\":4,\"fullAtMillis\":$T0,\"requestedAtMillis\":$T0,\"areas\":[null]}")) {
            germanFile.writeText(text)
            restartProcess()
            assertAlerts(fetch(), "cap.berlin")
            assertRequests(listings = 5, shapes = 1, messages = 1)
        }
    }

    @Test
    fun fileOfAnotherVersionIsIgnored() {
        firstSync()
        restartProcess()
        clock = T0 + 15 * MINUTE
        val text = germanFile.readText()
        assertTrue(text.contains("\"version\":4,"))
        germanFile.writeText(text.replace("\"version\":4,", "\"version\":1,"))

        assertAlerts(fetch(), "cap.berlin")
        assertRequests(listings = 5, shapes = 1, messages = 1)
    }

    @Test
    fun listingFromTheFutureIsNotUsed() {
        firstSync()

        clock = T0 - 30 * MINUTE
        assertAlerts(fetch(), "cap.berlin")

        assertEquals(5, service.listRequests.size)
    }

    @Test
    fun expiredAlertIsNotReturned() {
        service.addWarning("short", T0 - HOUR, expiresMillis = T0 + 10 * MINUTE)
        assertAlerts(fetch(), "cap.short")

        clock = T0 + 15 * MINUTE
        assertAlerts(fetch())
    }

    @Test
    fun fileHoldsNoSignedLink() {
        firstSync()

        val text = germanFile.readText()
        assertTrue(text.contains("https://files.test/features/berlin-0.geojson"))
        assertFalse(text.contains("Signature"))
        assertFalse(text.contains("AWSAccessKeyId"))
        assertEquals(listOf("DE.json"), germanFile.parentFile!!.list()!!.toList())
    }

    // The file has no usable link to the shape of Munich's warning: a new listing gives one.
    @Test
    fun tabAddedLaterListsAgainForFreshLinks() {
        service.addWarning("munich", T0 - 2 * HOUR, shape = munichBox, box = munichBox)
        firstSync()

        clock = T0 + 15 * MINUTE
        assertAlerts(fetch(MUNICH), "cap.munich")

        assertRequests(listings = 1 + 5, shapes = 1, messages = 1)
    }

    // One early retry, then hourly at most: a file that stays away must not cost a full listing at every sync.
    @Test
    fun fileThatKeepsFailingDoesNotCostAFullListingEverySync() {
        service.addWarning("broken", T0 - 2 * HOUR, box = berlinBox)
        service.fileErrors["broken-0.geojson"] = httpError(404)

        assertTrue(fetch() is AlertFetchResult.Failure)
        assertRequests(listings = 5, shapes = 1, messages = 0)

        clock = T0 + 15 * MINUTE
        assertTrue(fetch() is AlertFetchResult.Failure)
        assertRequests(listings = 1 + 5, shapes = 1, messages = 0)

        clock = T0 + 30 * MINUTE
        assertTrue(fetch() is AlertFetchResult.Failure)
        assertRequests(listings = 1, shapes = 0, messages = 0)

        service.fileErrors.clear()
        clock = T0 + 80 * MINUTE
        assertAlerts(fetch(), "cap.broken")
    }

    // Two tabs in one place see the same file fail in one sync; that is one failure, and the early retry still comes.
    @Test
    fun twoTabsCountAFailedFileOnce() {
        service.addWarning("broken", T0 - HOUR, box = berlinBox)
        service.fileErrors["broken-0.geojson"] = httpError(500)
        assertTrue(fetch() is AlertFetchResult.Failure)
        clock = T0 + MINUTE
        assertTrue(fetch() is AlertFetchResult.Failure)

        service.fileErrors.clear()
        clock = T0 + 15 * MINUTE
        assertAlerts(fetch(), "cap.broken")
    }

    // The router gives the provider neither an API nor a folder; Android sets java.io.tmpdir to the app's cache folder.
    @Test
    fun onlyAProviderOfTheRealServiceWritesToTheAppsCache() {
        service.addWarning("berlin", T0 - HOUR, box = berlinBox)
        val before = System.setProperty("java.io.tmpdir", cache.root.path)
        try {
            val madeUp = MeteoAlarmProvider(api = service, detailMemo = memo, nowMillis = { clock }, liveLinks = liveLinks)
            assertAlerts(runBlocking { madeUp.fetchAlertsForLocation(BERLIN) }, "cap.berlin")
            assertFalse(germanFile.exists())

            val real = MeteoAlarmProvider(defaultApi = { service }, detailMemo = memo, nowMillis = { clock }, liveLinks = liveLinks)
            assertAlerts(runBlocking { real.fetchAlertsForLocation(BERLIN) }, "cap.berlin")
            assertTrue(germanFile.exists())
        } finally {
            System.setProperty("java.io.tmpdir", before)
        }
    }

    @Test
    fun failedRequestKeepsWhatIsKnownAndIsMadeUpForLater() {
        firstSync()

        clock = T0 + 15 * MINUTE
        service.listingError = { IOException("no connection") }
        assertAlerts(fetch(), "cap.berlin")
        assertTrue("Nothing known for Munich, so no empty Success", fetch(MUNICH) is AlertFetchResult.Failure)
        service.forgetRequests()

        clock = T0 + 30 * MINUTE
        service.listingError = { null }
        service.addWarning("fresh", T0 + 5 * MINUTE, box = berlinBox)
        assertAlerts(fetch(), "cap.berlin", "cap.fresh")
        assertEquals(Instant.ofEpochMilli(T0 - 10 * MINUTE), service.listRequests.first().sentFrom)
    }

    // The Greek warning of 2026-12-21 that was sent at 12:28:00 was listed at 13:08:57.
    @Test
    fun warningListedFortyMinutesAfterItWasSentIsFound() {
        firstSync()
        service.addWarning("late", T0 - 40 * MINUTE, box = berlinBox, listedMillis = T0 + MINUTE)

        // A request reaches back that far once an hour only.
        for (minutes in listOf(15, 30, 45)) {
            clock = T0 + minutes * MINUTE
            assertAlerts(fetch(), "cap.berlin")
        }
        clock = T0 + 60 * MINUTE
        assertAlerts(fetch(), "cap.berlin", "cap.late")

        clock = T0 + 75 * MINUTE
        service.forgetRequests()
        fetch()
        assertEquals(Instant.ofEpochMilli(T0 + 50 * MINUTE), service.listRequests.single().sentFrom)
    }

    // Nothing answered at all: the next tab of the sync does not wait for it again, but the next sync asks.
    @Test
    fun attemptWithoutANetworkIsSharedWithinTheSyncOnly() {
        service.addWarning("berlin", T0 - HOUR, box = berlinBox)
        service.listingError = { IOException("no connection") }
        assertTrue(fetch() is AlertFetchResult.Failure)
        val asked = service.listRequests.size
        assertTrue(fetch(MUNICH) is AlertFetchResult.Failure)
        assertEquals(asked, service.listRequests.size)

        clock = T0 + MINUTE
        service.listingError = { null }
        assertAlerts(fetch(), "cap.berlin")
    }

    // A warning sent "after now" by a phone clock that is 4 minutes slow.
    @Test
    fun slowPhoneClockLosesNothing() {
        val realTime = T0 + 4 * MINUTE
        service.addWarning("berlin", realTime - MINUTE, box = berlinBox, listedMillis = T0)

        assertAlerts(fetch(), "cap.berlin")
    }

    @Test
    fun tabsOfOneSyncShareAFailedFullListing() {
        service.addWarning("munich", T0 - HOUR, shape = munichBox, box = munichBox)
        service.listingError = { if (it.sentTo.toEpochMilli() < clock) httpError(500) else null }
        assertTrue(fetch() is AlertFetchResult.Failure)
        assertEquals(5, service.listRequests.size)

        clock = T0 + MINUTE
        assertTrue(fetch() is AlertFetchResult.Failure)
        assertAlerts(fetch(MUNICH), "cap.munich")
        assertEquals("Neither tab lists again", 5, service.listRequests.size)

        clock = T0 + 15 * MINUTE
        service.listingError = { null }
        assertAlerts(fetch())
        assertEquals(10, service.listRequests.size)
    }

    @Test
    fun incompleteFullListingDoesNotCountAsOne() {
        service.addWarning("berlin", T0 - HOUR, box = berlinBox)
        service.listingError = { if (it.sentTo.toEpochMilli() < clock) httpError(500) else null }
        assertAlerts(fetch(), "cap.berlin")
        service.forgetRequests()

        clock = T0 + 15 * MINUTE
        service.listingError = { null }
        assertAlerts(fetch(), "cap.berlin")
        assertEquals(5, service.listRequests.size)
    }

    // Munich's warning needs fresh links 15 minutes after a full listing, and the full listing that this takes fails in the older windows.
    @Test
    fun forcedFullListingThatFailsForgetsNothing() {
        service.addWarning("berlin", T0 - 30 * HOUR, box = berlinBox)
        service.addWarning("munich", T0 - 2 * HOUR, shape = munichBox, box = munichBox)
        assertAlerts(fetch(), "cap.berlin")
        assertRequests(listings = 5, shapes = 1, messages = 1)

        clock = T0 + 15 * MINUTE
        service.listingError = { if (it.sentTo.toEpochMilli() < T0) httpError(500) else null }
        assertAlerts(fetch(MUNICH), "cap.munich")
        assertRequests(listings = 1 + 5, shapes = 1, messages = 1)

        restartProcess()
        clock = T0 + 30 * MINUTE
        assertAlerts(fetch(), "cap.berlin")
        assertAlerts(fetch(MUNICH), "cap.munich")
        // The files fetched during the failed listing are kept too.
        assertRequests(listings = 1, shapes = 0, messages = 0)
    }

    // Both tabs use one failed full listing of a country whose kept listing is too old, and each fetches files of its own.
    @Test
    fun filesOfEveryTabAreKeptWithAnIncompleteListing() {
        firstSync()
        clock = T0 + 200 * MINUTE
        service.addWarning("fresh", T0 + 190 * MINUTE, box = berlinBox)
        service.addWarning("munich", T0 + 190 * MINUTE, shape = munichBox, box = munichBox)
        service.listingError = { if (it.sentTo.toEpochMilli() < clock) httpError(500) else null }
        assertAlerts(fetch(), "cap.berlin", "cap.fresh")
        assertAlerts(fetch(MUNICH), "cap.munich")
        assertRequests(listings = 5, shapes = 2, messages = 2)

        restartProcess()
        clock = T0 + 215 * MINUTE
        assertAlerts(fetch(), "cap.berlin", "cap.fresh")
        assertAlerts(fetch(MUNICH), "cap.munich")
        assertRequests(listings = 5, shapes = 0, messages = 0)
    }

    // "Clear All Cache" deletes the folder; what the process remembers must not stand in for the listing.
    @Test
    fun clearedCacheListsAgain() {
        firstSync()
        assertTrue(File(cache.root, "meteogate").deleteRecursively())

        clock = T0 + MINUTE
        assertAlerts(fetch(), "cap.berlin")

        assertEquals(5, service.listRequests.size)
        assertTrue(germanFile.exists())
    }

    private companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
