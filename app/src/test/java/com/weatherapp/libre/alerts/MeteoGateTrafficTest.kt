// Tests how few requests a country costs: the level filter, its check against the totals, and a budget for large countries.
package com.weatherapp.libre.alerts

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.MUNICH
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateAttempts
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateCountryListings
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListing
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListingClient
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListingMerge
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateListingStore
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.random.Random

class MeteoGateTrafficTest {

    @get:Rule
    val cache = TemporaryFolder()

    private var clock = T0
    private val service = FakeMeteoGate({ clock })
    private val memo = MeteoGateDetailMemo()
    private val liveLinks = MeteoGateLiveLinks()
    private val elsewhere = square(8.0, 47.0, 8.5, 47.5)
    private val munich = square(11.0, 48.0, 12.0, 49.0)

    private fun fetch(location: LocationItem): AlertFetchResult = runBlocking {
        MeteoAlarmProvider(
            api = service,
            detailMemo = memo,
            nowMillis = { clock },
            cacheDirectory = cache.root,
            liveLinks = liveLinks,
            phoneLanguage = { "en" }
        ).fetchAlertsForLocation(location)
    }

    private fun ids(location: LocationItem = BERLIN): Set<String> {
        val result = fetch(location)
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts.map { it.id }.toSet()
    }

    /** The budget of the gate, and the number that the code needs today. */
    private fun assertAtMost(limit: Int, today: Int) {
        val count = service.listRequests.size
        assertTrue("$count listing requests, at most $limit allowed", count <= limit)
        assertEquals("listing requests", today, count)
        service.forgetRequests()
    }

    private fun kept(): JsonObject = JsonParser.parseString(File(cache.root, "meteogate/DE.json").readText()).asJsonObject

    /** Spain as measured on 2026-12-21: 2728 features in a window (28 pages), of which 66 are not green (1 page). */
    private fun addSpanishWindow(index: Int) {
        val sent = T0 - index * 24 * HOUR - 2 * HOUR
        repeat(33) { service.addWarning("yellow$index-$it", sent, shape = elsewhere, languages = listOf("es", "en"), level = YELLOW) }
        repeat(1331) { service.addWarning("green$index-$it", sent, languages = listOf("es", "en"), level = GREEN) }
    }

    @Test
    fun largeCountryWithManyGreenFeaturesStaysInItsBudget() {
        addSpanishWindow(0)
        service.addWarning("berlin", T0 - HOUR, languages = listOf("es", "en"), level = "3; orange; Severe")

        assertEquals(setOf("cap.berlin"), ids())
        assertAtMost(16, today = 7)

        clock = T0 + 15 * MINUTE
        assertEquals(setOf("cap.berlin"), ids())
        assertAtMost(1, today = 1)

        clock = T0 + 200 * MINUTE
        assertEquals(setOf("cap.berlin"), ids())
        assertAtMost(8, today = 7)
    }

    @Test
    fun budgetHoldsWhenEveryWindowIsLarge() {
        repeat(5) { addSpanishWindow(it) }

        assertEquals(emptySet<String>(), ids())
        assertAtMost(16, today = 15)

        // Every window is checked each time, as a warning can turn up in an older one first: sent early for a later day, or listed late.
        clock = T0 + 200 * MINUTE
        assertEquals(emptySet<String>(), ids())
        assertAtMost(15, today = 15)
    }

    /** Germany as measured on 2026-12-21: 6432 features in 8 languages in one window, all yellow; little in the others. */
    @Test
    fun countryWithEightLanguagesStaysInItsBudget() {
        val languages = listOf("de", "en", "ar", "es", "fr", "pl", "ru", "tr")
        repeat(803) { service.addWarning("other$it", T0 - 2 * HOUR, shape = elsewhere, languages = languages, level = YELLOW) }
        service.addWarning("berlin", T0 - 2 * HOUR, languages = languages, level = YELLOW)
        for (day in 1..4) service.addWarning("day$day", T0 - day * 24 * HOUR - HOUR, shape = elsewhere, languages = languages, level = YELLOW)

        assertEquals(setOf("cap.berlin"), ids())
        assertAtMost(22, today = 17)

        clock = T0 + 15 * MINUTE
        assertEquals(setOf("cap.berlin"), ids())
        assertAtMost(1, today = 1)

        clock = T0 + 200 * MINUTE
        assertEquals(setOf("cap.berlin"), ids())
        assertAtMost(17, today = 17)
    }

    // 804 warnings in 8 languages (65 pages) are sent at once, 5 minutes after a sync; Berlin already had one.
    @Test
    fun burstOfWarningsStaysInTheFreeAllowance() {
        val languages = listOf("de", "en", "ar", "es", "fr", "pl", "ru", "tr")
        service.addWarning("earlier", T0 - 5 * HOUR, languages = languages, level = YELLOW)
        assertEquals(setOf("cap.earlier"), ids())

        clock = T0 + 5 * MINUTE
        repeat(803) { service.addWarning("other$it", clock, shape = elsewhere, languages = languages, level = YELLOW) }
        service.addWarning("berlin", clock, languages = languages, level = YELLOW)
        for (minutes in listOf(15, 30, 45, 60)) {
            clock = T0 + minutes * MINUTE
            assertEquals(setOf("cap.earlier", "cap.berlin"), ids())
        }
        // The live service allows 50 requests an hour without a key (header X-RateLimit-Remaining, seen on 2026-12-22).
        assertAtMost(50, today = 46)
    }

    // The same burst, in which the earlier warning of Berlin is superseded by one that is never listed. The request for that one
    // reads the burst again, and takes the place of the hourly one that would have done so at 60 minutes.
    @Test
    fun requestForASuccessorInABurstStaysInTheFreeAllowance() {
        val languages = listOf("de", "en", "ar", "es", "fr", "pl", "ru", "tr")
        service.addWarning("earlier", T0 - 5 * HOUR, languages = languages, level = YELLOW)
        ids()
        val counts = mutableListOf(service.listRequests.size)

        clock = T0 + 5 * MINUTE
        repeat(804) { service.addWarning("other$it", clock, shape = elsewhere, languages = languages, level = YELLOW) }
        service.supersede("earlier", by = "neverListed")
        for (minutes in listOf(15, 30, 45, 60, 75)) {
            service.forgetRequests()
            clock = T0 + minutes * MINUTE
            ids()
            counts += service.listRequests.size
        }

        // The burst takes 13 requests, the recheck of the earlier warning 1.
        assertEquals(listOf(5, 13 + 1 + 13, 13, 1, 1, 13), counts)
        for (hour in counts.windowed(4)) assertTrue("$hour", hour.sum() <= 50)
    }

    // The same burst while every request for the older warnings of Berlin times out: these wait for a sync with little to read.
    @Test
    fun failedRechecksWaitWhileABurstIsRead() {
        val languages = listOf("de", "en", "ar", "es", "fr", "pl", "ru", "tr")
        for (hours in 3..8) service.addWarning("berlin$hours", T0 - hours * HOUR, languages = languages, level = YELLOW)
        fun requestsAt(minutes: Int): Int {
            clock = T0 + minutes * MINUTE
            ids()
            return service.listRequests.size.also { service.forgetRequests() }
        }
        val counts = mutableListOf(requestsAt(0))

        clock = T0 + 5 * MINUTE
        repeat(804) { service.addWarning("other$it", clock, shape = elsewhere, languages = languages, level = YELLOW) }
        service.listingError = { if (it.sentTo.toEpochMilli() < T0 - HOUR) IOException("timeout") else null }
        for (minutes in listOf(15, 30, 45, 60)) counts += requestsAt(minutes)
        service.listingError = { null }
        counts += requestsAt(75)

        // The burst takes 13 requests, the rechecks 4: at 15 minutes for the first time, then at 45 and 75.
        assertEquals(listOf(5, 13 + 4, 13, 1 + 4, 13, 1 + 4), counts)
        // Four syncs are an hour; the live service allows 50 requests in it without a key.
        for (hour in counts.windowed(4)) assertTrue("$hour", hour.sum() <= 50)
    }

    // Six warnings hold Berlin, each sent at another time; the oldest two wait for the next full listing.
    @Test
    fun newWarningCostsAtMostFourMoreRequests() {
        addSpanishWindow(0)
        for (hours in 3..8) service.addWarning("berlin$hours", T0 - hours * HOUR, level = YELLOW)
        assertEquals(6, ids().size)
        service.forgetRequests()

        clock = T0 + 15 * MINUTE
        service.addWarning("new", T0 + 5 * MINUTE, shape = elsewhere, level = YELLOW)
        assertEquals(6, ids().size)
        assertEquals("A second tab of the sync asks nothing more", 6, ids().size)
        assertAtMost(5, today = 5)

        clock = T0 + 30 * MINUTE
        assertEquals(6, ids().size)
        assertAtMost(1, today = 1)
    }

    // Every green area of the Spanish window holds Berlin; none of its files is needed.
    @Test
    fun placeInAGreenAreaFetchesNoFile() {
        addSpanishWindow(0)

        assertEquals(emptySet<String>(), ids())
        assertEquals(emptyList<String>(), service.messageRequests + service.shapeRequests)

        clock = T0 + 200 * MINUTE
        assertEquals(emptySet<String>(), ids())
        assertEquals(emptyList<String>(), service.messageRequests + service.shapeRequests)
    }

    // The country had yellow and green when the filter was checked; its first red has a spelling that nobody knew.
    @Test
    fun firstRedInAnUnknownSpellingIsShownAtOnceAndStays() {
        addSpanishWindow(0)
        assertEquals(emptySet<String>(), ids())
        assertEquals(true, kept()["filterIsComplete"].asBoolean)

        clock = T0 + 15 * MINUTE
        service.addWarning("red", T0 + 5 * MINUTE, level = "4; RED; Extreme")
        assertEquals(setOf("cap.red"), ids())
        assertEquals("Learned from the message", false, kept()["filterIsComplete"].asBoolean)

        clock = T0 + 200 * MINUTE
        assertEquals(setOf("cap.red"), ids())
    }

    // The same with so many warnings since the last sync that the request is checked against the totals.
    @Test
    fun mismatchInARequestForNewWarningsIsRemembered() {
        addSpanishWindow(0)
        ids()

        clock = T0 + 15 * MINUTE
        repeat(120) { service.addWarning("fill$it", T0 + 5 * MINUTE, shape = elsewhere, level = YELLOW) }
        service.addWarning("red", T0 + 5 * MINUTE, shape = munich, level = "4; RED; Extreme")
        assertEquals(emptySet<String>(), ids())
        assertEquals(false, kept()["filterIsComplete"].asBoolean)

        service.forgetRequests()
        clock = T0 + 200 * MINUTE
        assertEquals("A place added later", setOf("cap.red"), ids(MUNICH))
        assertTrue(service.listRequests.all { it.level == null })
    }

    // Munich's red one is not a hit of the only tab, and it reaches the newest window before the next full listing.
    @Test
    fun newestWindowIsAlwaysChecked() {
        addSpanishWindow(0)
        ids()
        service.addWarning("red", T0 - 90 * MINUTE, shape = munich, level = "4; RED; Extreme", listedMillis = T0 + 100 * MINUTE)

        clock = T0 + 200 * MINUTE
        assertEquals(setOf("cap.red"), ids(MUNICH))
        assertEquals(false, kept()["filterIsComplete"].asBoolean)
    }

    @Test
    fun everyKnownSpellingPassesTheFilter() {
        val spellings = listOf(
            "2; yellow; Moderate", "2; Yellow; Moderate", "3; orange; Severe", "3; Orange; Severe", "4; red; Extreme", "4; Red; Extreme"
        )
        addSpanishWindow(0)
        service.addWarning("otherGreen", T0 - HOUR, level = "1; Green; Minor")
        for ((index, level) in spellings.withIndex()) service.addWarning("spelling$index", T0 - HOUR, level = level)

        assertEquals(spellings.indices.map { "cap.spelling$it" }.toSet(), ids())
        assertEquals(true, kept()["filterIsComplete"].asBoolean)
        assertEquals(emptyList<String>(), service.messageRequests.filter { it.startsWith("green") || it.startsWith("otherGreen") })
    }

    @Test
    fun levelInAnUnknownSpellingTurnsTheFilterOff() {
        addSpanishWindow(0)
        service.addWarning("odd", T0 - HOUR, level = "3; ORANGE; severe")

        assertEquals(setOf("cap.odd"), ids())
        assertEquals(false, kept()["filterIsComplete"].asBoolean)
        assertEquals(T0, kept()["filterCheckedAtMillis"].asLong)
        service.forgetRequests()

        clock = T0 + 15 * MINUTE
        service.addWarning("oddLater", T0 + 5 * MINUTE, level = "4; RED; extreme")
        assertEquals(setOf("cap.odd", "cap.oddLater"), ids())

        clock = T0 + 200 * MINUTE
        assertEquals(setOf("cap.odd", "cap.oddLater"), ids())
        assertTrue("No filter for a day", service.listRequests.all { it.level == null })
    }

    // No window of a small country has a second page, so its spellings were never checked and the filter is not used.
    @Test
    fun smallCountryIsNeverFilteredUnchecked() {
        service.addWarning("other", T0 - HOUR, shape = elsewhere)
        assertEquals(emptySet<String>(), ids())

        clock = T0 + 15 * MINUTE
        service.addWarning("odd", T0 + 5 * MINUTE, level = "2;yellow;Moderate")
        assertEquals(setOf("cap.odd"), ids())

        assertTrue(service.listRequests.all { it.level == null })
    }

    // The first window is large and passes the check; the second has one page, which says nothing about its spellings.
    @Test
    fun oddWarningInASmallWindowSurvivesTheNextFullListing() {
        addSpanishWindow(0)
        service.addWarning("odd", T0 - 40 * HOUR, shape = munich, level = "3; ORANGE; severe")
        assertEquals(emptySet<String>(), ids())
        assertEquals(true, kept()["filterIsComplete"].asBoolean)

        clock = T0 + 200 * MINUTE
        assertEquals("A place added later", setOf("cap.odd"), ids(MUNICH))
    }

    /** The second window is large and passes the check; the newest has one page, with a warning that no filter names. */
    private fun addOddWarningBesideALargeOlderWindow() {
        addSpanishWindow(1)
        service.addWarning("odd", T0 - 20 * HOUR, shape = munich, level = "3; ORANGE; severe")
    }

    // Five hours later the odd one has moved into the window that passed without it.
    @Test
    fun oddWarningThatMovesIntoACheckedWindowIsShownAtANewPlace() {
        addOddWarningBesideALargeOlderWindow()
        assertEquals(emptySet<String>(), ids())
        assertEquals("The older window passed", true, kept()["filterIsComplete"].asBoolean)

        clock = T0 + 5 * HOUR
        assertEquals(setOf("cap.odd"), ids(MUNICH))
    }

    // Without its message nobody knew that its level has another spelling.
    @Test
    fun oddWarningWhoseMessageFailedIsShownAfterItMovedIntoACheckedWindow() {
        addOddWarningBesideALargeOlderWindow()
        service.fileErrors["odd.json"] = IOException("timeout")
        assertTrue(fetch(MUNICH) is AlertFetchResult.Failure)

        service.fileErrors.clear()
        clock = T0 + 5 * HOUR
        assertEquals(setOf("cap.odd"), ids(MUNICH))
    }

    // At T0 it starts more than 23 hours ahead, so it is not listed; ten hours later it is, in a window that passed the check without it.
    @Test
    fun oddWarningSentLongBeforeItStartsIsShownAtANewPlace() {
        for (hours in listOf(2, 26)) repeat(120) { service.addWarning("before$hours-$it", T0 - hours * HOUR, shape = elsewhere, level = YELLOW) }
        service.addWarning("odd", T0 - 20 * HOUR, shape = munich, level = "3; ORANGE; severe", onsetMillis = T0 + 30 * HOUR)
        assertEquals(emptySet<String>(), ids())
        assertEquals(true, kept()["filterIsComplete"].asBoolean)

        clock = T0 + 10 * HOUR
        assertEquals(setOf("cap.odd"), ids(MUNICH))
    }

    /**
     * Random numbers of warnings at random times, one of them odd, listed up to 41 minutes late and starting up to 48 hours after
     * it was sent, and up to six full listings 3 to 30 hours apart: each has the odd one while the service lists it.
     */
    @Test
    fun oddWarningIsInEveryFullListing() {
        val missed = mutableListOf<String>()
        for (seed in SEEDS) {
            val random = Random(seed)
            var now = T0
            val country = FakeMeteoGate({ now }, pageSize = 2)
            repeat(5) { batch ->
                val sent = T0 + random.nextLong(-70 * HOUR, 30 * HOUR)
                repeat(listOf(1, 3).random(random)) { country.addWarning("w$batch-$it", sent + it * MINUTE, level = YELLOW) }
            }
            val sent = T0 + random.nextLong(-70 * HOUR, 30 * HOUR)
            val listed = sent + if (random.nextBoolean()) 0L else random.nextLong(41 * MINUTE)
            val onset = sent + if (random.nextBoolean()) 0L else random.nextLong(48 * HOUR)
            country.addWarning("odd", sent, listedMillis = listed, onsetMillis = onset, level = "3; ORANGE; severe")

            val links = MeteoGateLiveLinks()
            val listings = MeteoGateCountryListings(
                MeteoGateListingClient(country), MeteoGateListingStore(null), MeteoGateListingMerge(links, memo), MeteoGateAttempts(), { now }
            )
            var kept: MeteoGateListing? = null
            for (listing in 1..6) {
                kept = runBlocking { listings.listInFull("DE", now, kept) }.listing
                val isListed = listed <= now && now - sent < 118 * HOUR && onset < now + 23 * HOUR - MINUTE
                if (isListed && kept.areas.none { it.alertId == "odd" }) missed += "seed $seed at ${(now - T0) / MINUTE} min"
                // It was found, and nothing is checked for the rest of the day.
                if (!kept.filterIsComplete) break
                now += random.nextLong(3 * HOUR, 30 * HOUR)
            }
        }
        assertEquals("${missed.size} listings without it", emptyList<String>(), missed.take(5))
    }

    @Test
    fun filterIsCheckedAgainAfterADay() {
        addSpanishWindow(0)
        ids()

        clock = T0 + 23 * HOUR
        service.forgetRequests()
        ids()
        assertEquals(T0, kept()["filterCheckedAtMillis"].asLong)

        clock = T0 + 27 * HOUR
        service.addWarning("odd", T0 + 5 * HOUR, level = "3; ORANGE; severe")
        repeat(100) { service.addWarning("fill$it", T0 + 5 * HOUR, shape = elsewhere, level = YELLOW) }
        assertEquals(setOf("cap.odd"), ids())
        assertEquals(clock, kept()["filterCheckedAtMillis"].asLong)
        assertEquals(false, kept()["filterIsComplete"].asBoolean)
    }

    @Test
    fun failedCheckStillShowsWhatThePageHeld() {
        service.addWarning("berlin", T0 - HOUR)
        addSpanishWindow(0)
        service.listingError = { if (it.level != null) FakeMeteoGate.httpError(500) else null }

        assertEquals(setOf("cap.berlin"), ids())
    }

    private companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        // When a window that had passed was filtered at once later, 1322 missed the odd warning.
        val SEEDS = 1260..1379
        const val YELLOW = "2; yellow; Moderate"
        const val GREEN = "1; green; Minor"
    }
}
