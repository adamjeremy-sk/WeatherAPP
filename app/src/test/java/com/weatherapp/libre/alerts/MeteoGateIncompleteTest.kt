// Tests that a listing which could not be read in full never costs a warning in force, through the real provider, worker and cache.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.MUNICH
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.httpError
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.HOUR
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.MINUTE
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.ORANGE
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.RED
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.T0
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.YELLOW
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateFeatureCollection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoGateIncompleteTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: MeteoGateSyncRig
    private val longAgo = T0 - 5 * HOUR
    private val elsewhere = square(8.0, 47.0, 8.5, 47.5)
    private val munichShape = square(11.0, 48.0, 12.0, 49.0)

    @Before
    fun newPhone() {
        phone = MeteoGateSyncRig(folder.newFolder())
    }

    /** From now on every window but the newest times out. */
    private fun olderWindowsFail() {
        phone.service.listingError = { if (it.sentTo.toEpochMilli() < phone.clock) IOException("timeout") else null }
    }

    private fun everythingAnswers() {
        phone.service.listingError = { null }
    }

    // --- a full listing without its older windows, when the kept one is too old to go on with ---

    private fun addTwoThatNameAnUnknownOne() {
        phone.add("wind", T0 - 30 * HOUR, level = RED, references = listOf("unknown"))
        phone.add("rain", longAgo, level = YELLOW, references = listOf("unknown"))
        assertEquals("rain (sound), wind (sound)", phone.sync(0))
    }

    @Test
    fun warningOfAFailedWindowStaysBesideOneThatNamesTheSameMessage() {
        addTwoThatNameAnUnknownOne()

        olderWindowsFail()
        assertEquals("rain (sound), wind (sound)", phone.sync(200))
        assertEquals("rain (sound), wind (sound)", phone.sync(215))
        everythingAnswers()
        assertEquals("rain (sound), wind (sound)", phone.sync(230))
    }

    @Test
    fun warningOfAFailedWindowStaysWhenTheKeptListingIsLost() {
        addTwoThatNameAnUnknownOne()

        phone.loseListings()
        olderWindowsFail()
        assertEquals("rain (sound), wind (sound)", phone.sync(200))
        everythingAnswers()
        assertEquals("rain (sound), wind (sound)", phone.sync(215))
    }

    @Test
    fun warningOfAFailedWindowStaysWhenTheMessageThatBothNameHasEnded() {
        phone.add("old", longAgo)
        assertEquals("old (sound)", phone.sync(0))
        phone.at(5)
        phone.add("wind", level = RED, references = listOf("old"))
        phone.service.supersede("old", by = "wind")
        assertEquals("wind (sound)", phone.sync(15))
        phone.at(20 * 60)
        phone.add("rain", level = YELLOW, references = listOf("old"))
        assertEquals("rain (sound), wind (sound)", phone.sync(20 * 60 + 15))

        olderWindowsFail()
        assertEquals("rain (sound), wind (sound)", phone.sync(26 * 60))
        everythingAnswers()
        assertEquals("rain (sound), wind (sound)", phone.sync(26 * 60 + 15))
    }

    @Test
    fun cancelOfTheOldMessageLeavesAnUpdateWhoseWindowFailed() {
        for (isListingLost in listOf(false, true)) {
            newPhone()
            phone.add("old", T0 - 50 * HOUR)
            phone.add("update", T0 - 30 * HOUR, level = RED, msgType = "Update", references = listOf("old"))
            assertEquals("update (sound)", phone.sync(0))

            phone.at(190)
            phone.add("end", msgType = "Cancel", references = listOf("old"))
            if (isListingLost) phone.loseListings()
            olderWindowsFail()
            assertEquals("listing lost: $isListingLost", "update (sound)", phone.sync(200))
            everythingAnswers()
            assertEquals("listing lost: $isListingLost", "update (sound)", phone.sync(215))
        }
    }

    /** From now on only the window with the warnings sent at [sentMillis] times out. */
    private fun windowFails(sentMillis: Long) {
        phone.service.listingError = { if (sentMillis in it.sentFrom.toEpochMilli()..it.sentTo.toEpochMilli()) IOException("timeout") else null }
    }

    /** The kept listing is lost, the process still has the messages, and the window of 30 hours before T0 times out. */
    private fun loseListingsAndTheWindowOfThirtyHoursAgo() {
        phone.loseListings()
        windowFails(T0 - 30 * HOUR)
    }

    // One incomplete listing learns that "old" is over, and the next one lacks the window that says so.
    @Test
    fun endLearnedFromAnIncompleteListingIsRemembered() {
        for ((oldLevel, newLevel, shown) in listOf(Triple(ORANGE, RED, "new (sound)"), Triple(RED, YELLOW, "new (silent)"))) {
            newPhone()
            phone.add("old", T0 - 30 * HOUR, level = oldLevel)
            assertEquals("old (sound)", phone.sync(0))

            phone.at(185)
            phone.add("new", level = newLevel)
            phone.service.supersede("old", by = "new")
            windowFails(T0 - 60 * HOUR)
            assertEquals(shown, phone.sync(200))
            val logged = runBlocking { AlertLogRepository.getAllEntries(phone.context) }.size
            assertEquals("One entry for each sound", if (newLevel == RED) 2 else 1, logged)

            windowFails(T0 - 30 * HOUR)
            assertEquals(shown, phone.sync(215))
            assertEquals(shown, phone.sync(230))
            everythingAnswers()
            for (minutes in listOf(245L, 260L, 440L)) assertEquals("at $minutes min", shown, phone.sync(minutes))
            assertEquals("No second sound", logged, runBlocking { AlertLogRepository.getAllEntries(phone.context) }.size)
        }
    }

    @Test
    fun cancelOfARememberedMessageLeavesAnUpdateThatIsMissing() {
        phone.add("old", T0 - 50 * HOUR)
        phone.add("update", T0 - 30 * HOUR, level = RED, msgType = "Update", references = listOf("old"))
        assertEquals("update (sound)", phone.sync(0))

        phone.at(110)
        phone.add("end", msgType = "Cancel", references = listOf("old"))
        loseListingsAndTheWindowOfThirtyHoursAgo()
        assertEquals("update (sound)", phone.sync(120))
        everythingAnswers()
        assertEquals("update (sound)", phone.sync(135))
    }

    @Test
    fun warningThatNamesARememberedMessageLeavesOneThatIsMissing() {
        for (isMarkedByTheService in listOf(false, true)) {
            newPhone()
            phone.add("old", T0 - 50 * HOUR)
            phone.add("wind", T0 - 30 * HOUR, level = RED, references = listOf("old"))
            phone.add("rain", longAgo, level = YELLOW, references = listOf("old"))
            assertEquals("rain (sound), wind (sound)", phone.sync(0))

            if (isMarkedByTheService) phone.service.supersede("old", by = "wind")
            loseListingsAndTheWindowOfThirtyHoursAgo()
            assertEquals("marked: $isMarkedByTheService", "rain (sound), wind (sound)", phone.sync(120))
            everythingAnswers()
            assertEquals("marked: $isMarkedByTheService", "rain (sound), wind (sound)", phone.sync(135))
        }
    }

    @Test
    fun warningOfAFailedWindowIsReturnedUntilItExpires() {
        phone.service.addWarning("short", T0 - 30 * HOUR, expiresMillis = T0 + 190 * MINUTE)
        phone.service.addWarning("long", T0 - 30 * HOUR, expiresMillis = T0 + 10 * HOUR)
        assertEquals(setOf("cap.short", "cap.long"), (phone.fetch() as AlertFetchResult.Success).alerts.map { it.id }.toSet())

        olderWindowsFail()
        phone.at(200)
        assertEquals(listOf("cap.long"), (phone.fetch() as AlertFetchResult.Success).alerts.map { it.id })
        phone.at(10 * 60 + 5)
        assertTrue(phone.fetch() is AlertFetchResult.Failure)
    }

    // --- what an incomplete listing leaves behind ---

    // The first listing of all is incomplete, and what it showed is over before the next one.
    @Test
    fun warningShownByAnIncompleteFirstListingEnds() {
        for (isRestarted in listOf(false, true)) {
            newPhone()
            phone.add("old", longAgo)
            olderWindowsFail()
            assertEquals("old (sound)", phone.sync(0))

            everythingAnswers()
            phone.at(5)
            phone.add("news", shape = elsewhere)
            phone.service.supersede("old", by = "news")
            if (isRestarted) phone.restartProcess()
            for (minutes in listOf(15L, 30L)) assertEquals("restarted: $isRestarted", "", phone.sync(minutes))
        }
    }

    // The process still has the message when the listing that names the end is the first one kept.
    @Test
    fun warningEndsThoughTheKeptListingWasLost() {
        phone.add("old", longAgo)
        assertEquals("old (sound)", phone.sync(0))

        phone.at(5)
        phone.add("new")
        phone.service.supersede("old", by = "new")
        phone.loseListings()
        assertEquals("new (silent)", phone.sync(15))
        assertEquals("new (silent)", phone.sync(30))
    }

    private val bothCities = square(11.0, 48.0, 14.0, 53.0)

    /** Munich's warning was listed at the first sync, but its shape was not needed then: a link to it takes a full listing. */
    private fun addMunichWarningOfUnknownShape() {
        phone.service.addWarning("munich", longAgo, shape = munichShape, box = munichShape)
        assertEquals("", phone.sync(0))
    }

    private fun munichIds(): List<String> = (phone.fetch(MUNICH) as AlertFetchResult.Success).alerts.map { it.id }.sorted()

    // A full listing failed for one tab; the next one's request for new warnings succeeds, but it needs a full listing too.
    @Test
    fun failedFullListingDoesNotHideWhatALaterRequestBrought() {
        addMunichWarningOfUnknownShape()
        phone.at(15)
        phone.service.listingError = { httpError(500) }
        assertTrue(phone.fetch(MUNICH) is AlertFetchResult.Failure)

        phone.at(16)
        phone.add("fresh", shape = bothCities)
        phone.at(17)
        everythingAnswers()
        phone.service.forgetRequests()
        assertEquals(listOf("cap.fresh"), munichIds())
        assertEquals("The failed full listing is not repeated", 1, phone.service.listRequests.size)
        assertEquals("fresh (sound)", phone.sync(18))
    }

    // "fresh" was sent after the last request that succeeded. A failed listing must not make the next sync ask from a later time.
    @Test
    fun failedFullListingDoesNotSkipWhatWasSentBefore() {
        addMunichWarningOfUnknownShape()
        phone.at(2)
        phone.add("fresh")
        phone.at(15)
        phone.service.listingError = { httpError(500) }
        assertTrue(phone.fetch(MUNICH) is AlertFetchResult.Failure)

        everythingAnswers()
        assertEquals("fresh (sound)", phone.sync(30))
    }

    // Without an earlier listing nobody knows what is missing, for the second tab as for the first, which has fetched files since:
    // so "rain" does not take the place of "old", which another warning may have done.
    @Test
    fun everyTabKnowsThatThereWasNoEarlierListing() {
        phone.service.addWarning("old", T0 - 50 * HOUR, shape = bothCities)
        phone.fetch()
        phone.fetch(MUNICH)
        phone.at(110)
        phone.service.addWarning("wind", T0 - 30 * HOUR, shape = bothCities, listedMillis = phone.clock)
        phone.service.supersede("old", by = "wind")
        phone.service.addWarning("rain", phone.clock, shape = bothCities, references = "sender@test,cap.old,2026-12-14T19:00:00+00:00")

        phone.at(120)
        loseListingsAndTheWindowOfThirtyHoursAgo()
        fun named(result: AlertFetchResult) = (result as AlertFetchResult.Success).alerts.associate { it.id to it.references }
        assertEquals(mapOf("cap.rain" to emptyList<String>()), named(phone.fetch()))
        assertEquals("with the kept listing", mapOf("cap.rain" to emptyList<String>()), named(phone.fetch(MUNICH)))
        phone.loseListings()
        assertEquals("without", mapOf("cap.rain" to emptyList<String>()), named(phone.fetch(MUNICH)))
        everythingAnswers()
        phone.at(135)
        assertEquals(setOf("cap.rain", "cap.wind"), named(phone.fetch()).keys)
    }

    // --- a warning that is superseded in one of its areas only ---

    /** Area 0 of "parts" is elsewhere and area 1 holds Berlin; [between] other warnings of the same time are listed between them. */
    private fun addParts(between: Int) {
        phone.add("parts", longAgo, shape = elsewhere, area = 0)
        repeat(between) { phone.add("other$it", longAgo, shape = elsewhere) }
        phone.add("parts", longAgo, area = 1)
        assertEquals("parts (sound)", phone.sync(0))
        phone.at(5)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("parts", by = "news", area = 0)
    }

    private fun secondPagesFail() {
        phone.service.listingError = { if (it.page == 2) IOException("timeout") else null }
    }

    @Test
    fun failedPageDoesNotEndTheAreaThatIsStillInForce() {
        addParts(between = 100)
        secondPagesFail()
        assertEquals("parts (sound)", phone.sync(15))
        everythingAnswers()
        for (minutes in listOf(30L, 200L, 400L)) assertEquals("at $minutes min", "parts (sound)", phone.sync(minutes))
    }

    @Test
    fun failedPageOfAFullListingDoesNotEndItEither() {
        addParts(between = 100)
        secondPagesFail()
        assertEquals("parts (sound)", phone.sync(200))
        assertEquals(listOf("parts 0 ended", "parts 1 in force"), phone.keptAreas().filter { it.startsWith("parts") }.sorted())
        everythingAnswers()
        for (minutes in listOf(215L, 400L, 600L)) assertEquals("at $minutes min", "parts (sound)", phone.sync(minutes))
    }

    /** The service forgets area 1 for a while and names a total that fits, so "parts" seems to be over everywhere. */
    private fun areaOneIsMissing() {
        phone.service.answer = { _, normal ->
            val body = normal.body()
            val left = body?.features?.filter { it.properties?.indexArea != 1 }
            when {
                body == null || left == body.features -> normal
                left.isNullOrEmpty() -> Response.success(204, null as MeteoGateFeatureCollection?)
                else -> Response.success(body.copy(features = left, metadata = body.metadata!!.copy(totalCount = left.size)))
            }
        }
    }

    @Test
    fun wronglyEndedAreaComesBackWithTheNextFullListing() {
        addParts(between = 0)
        areaOneIsMissing()
        assertEquals("", phone.sync(15))

        phone.service.answer = { _, normal -> normal }
        assertEquals("parts (sound)", phone.sync(200))
        assertEquals("parts (sound)", phone.sync(400))
    }

    // A later message replaced the whole warning at the place: by naming it, or by the word of the service.
    @Test
    fun replacedWarningDoesNotComeBackWithAFullListing() {
        for (isNamedByTheMessage in listOf(true, false)) {
            newPhone()
            addParts(between = 0)
            areaOneIsMissing()
            assertEquals("", phone.sync(15))

            phone.service.answer = { _, normal -> normal }
            phone.at(20)
            phone.add("new", references = if (isNamedByTheMessage) listOf("parts") else emptyList())
            if (!isNamedByTheMessage) phone.service.supersede("parts", by = "new", area = 1)
            for (minutes in listOf(30L, 200L, 400L)) assertEquals("new (sound)", phone.sync(minutes))
        }
    }

    // --- asking again for older warnings ---

    /** How many of the requests so far asked for warnings sent at a known time, hours before T0; then forgets them. */
    private fun rechecks(): Int = phone.service.listRequests.count { it.sentTo.toEpochMilli() < T0 - HOUR }.also { phone.service.forgetRequests() }

    private fun rechecksFail() {
        phone.service.listingError = { if (it.sentTo.toEpochMilli() < T0 - HOUR) IOException("timeout") else null }
    }

    @Test
    fun failedRecheckIsMadeAtTheNextSync() {
        phone.add("old", longAgo)
        phone.sync(0)
        phone.at(5)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("old", by = "news")
        rechecksFail()
        assertEquals("old (sound)", phone.sync(15))

        everythingAnswers()
        phone.service.forgetRequests()
        assertEquals("", phone.sync(30))
        assertEquals(1, rechecks())
        assertEquals("", phone.sync(45))
        assertEquals("Answered, so not asked again", 0, rechecks())
    }

    @Test
    fun failedRechecksStayWithinFourWindowsASync() {
        for (hours in 3..8) phone.add("berlin$hours", T0 - hours * HOUR)
        for (hours in 9..11) phone.add("munich$hours", T0 - hours * HOUR, shape = munichShape)
        phone.sync(0)
        phone.fetch(MUNICH)
        phone.at(5)
        phone.add("news", shape = elsewhere)
        phone.service.forgetRequests()

        fun rechecksOfASync(minutes: Long): Int {
            phone.sync(minutes)
            phone.at(minutes + 1)
            phone.fetch(MUNICH)
            return rechecks()
        }
        rechecksFail()
        assertEquals("the four newest", 4, rechecksOfASync(15))
        phone.service.listingError = { IOException("no connection") }
        assertEquals("each tab asks for what is new, and fails", 4, rechecksOfASync(30))
        everythingAnswers()
        assertEquals("the same four", 4, rechecksOfASync(45))
        assertEquals("all answered", 0, rechecksOfASync(60))
    }
}
