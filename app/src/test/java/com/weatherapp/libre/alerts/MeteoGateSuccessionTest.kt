// Tests which warning takes the place of one that ended, on the banner and in the notifications, and that none in force is ever lost by it.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.MUNICH
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.HOUR
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.ORANGE
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.RED
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.T0
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.WIND
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.YELLOW
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoGateSuccessionTest {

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

    private fun fetched(): List<UnifiedAlert> = (phone.fetch() as AlertFetchResult.Success).alerts

    // --- a successor that cannot be read ---

    @Test
    fun oldWarningStaysUntilItsSuccessorCanBeRead() {
        phone.add("old", longAgo)
        assertEquals("old (sound)", phone.sync(0))

        phone.at(5)
        phone.add("new", level = RED)
        phone.service.supersede("old", by = "new")
        phone.service.fileErrors["new.json"] = IOException("timeout")
        assertEquals("old (sound)", phone.sync(15))
        assertTrue(phone.fetch() is AlertFetchResult.Failure)

        phone.service.fileErrors.clear()
        assertEquals("new (sound)", phone.sync(30))
    }

    @Test
    fun oldWarningStaysBesideAnotherOneWhileItsSuccessorCannotBeRead() {
        phone.add("old", longAgo, type = WIND)
        phone.add("other", longAgo)
        phone.sync(0)

        phone.at(5)
        phone.add("new", level = RED, type = WIND)
        // The service names a successor that is not listed; the new one is found by its kind, once it can be read.
        phone.add("later", type = WIND)
        phone.service.supersede("old", by = "neverListed")
        phone.service.fileErrors["new.json"] = IOException("timeout")
        assertEquals("later (sound), old (sound), other (sound)", phone.sync(15))
    }

    @Test
    fun cancelFromTheServiceIsPassedOnThoughSomethingElseFailed() {
        phone.add("old", longAgo)
        phone.add("broken", longAgo)
        phone.service.fileErrors["broken.json"] = IOException("timeout")
        assertEquals("old (sound)", phone.sync(0))

        phone.at(5)
        phone.add("end", msgType = "Cancel", references = listOf("old"))
        assertEquals("", phone.sync(15))
    }

    // --- a successor that is not listed ---

    /** "old" is shown; at 14 minutes the service marks it as superseded by [successor]. "news" makes the app ask for it again. */
    private fun supersedeOld(successor: String) {
        phone.add("old", longAgo)
        assertEquals("old (sound)", phone.sync(0))
        phone.at(14)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("old", by = successor)
    }

    /** Listed now and sent 34 minutes ago, so not asked for in a request for new warnings. */
    private fun addLate() = phone.service.addWarning(
        "late", phone.clock - 34 * 60_000L, level = RED, listedMillis = phone.clock, expiresMillis = Instant.parse("2099-01-02T00:00:00Z").toEpochMilli()
    )

    private fun requestsAt(minutes: Long, shown: String): Int {
        phone.service.forgetRequests()
        assertEquals("at $minutes min", shown, phone.sync(minutes))
        return phone.service.listRequests.size
    }

    @Test
    fun successorThatIsListedLateIsShownInTheSyncThatEndsTheOldOne() {
        supersedeOld("late")
        addLate()
        assertEquals("late (sound)", phone.sync(15))
        assertEquals("late (sound)", phone.sync(30))
    }

    // France replaces its warnings by green ones that are over when they are sent, and so are never listed as active.
    @Test
    fun successorThatIsNeverListedCostsOneRequestInAll() {
        supersedeOld("neverListed")
        // The new warnings, the old one again, and the one request for the successor; then the new warnings only.
        assertEquals(3, requestsAt(15, ""))
        for (minutes in listOf(30L, 45L, 60L, 75L, 90L)) assertEquals("at $minutes min", 1, requestsAt(minutes, ""))
        phone.restartProcess()
        assertEquals("After a restart", 1, requestsAt(105, ""))
    }

    @Test
    fun oldWarningStaysWhileTheRequestForItsSuccessorFails() {
        supersedeOld("late")
        addLate()
        // Only a request that reaches back an hour before the last one starts this early and ends now.
        phone.service.listingError = { request ->
            if (request.sentFrom.toEpochMilli() < T0 - 30 * 60_000L && request.sentTo.toEpochMilli() > T0) IOException("timeout") else null
        }
        assertEquals("old (sound)", phone.sync(15))
        assertTrue(phone.fetch() is AlertFetchResult.Failure)

        phone.service.listingError = { null }
        assertEquals("late (sound)", phone.sync(30))
    }

    // The request for the successor comes after "stays" was asked for again: it has an answer in this sync.
    @Test
    fun requestForASuccessorDoesNotRepeatTheRechecks() {
        phone.add("stays", longAgo + 2 * HOUR)
        phone.add("old", longAgo)
        phone.sync(0)
        phone.at(14)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("old", by = "neverListed")
        // The new warnings, each of the two again, and the one request for the successor.
        assertEquals(4, requestsAt(15, "stays (sound)"))
    }

    private fun shownAt(place: LocationItem): List<String> = phone.shownAt(place).map { it.id }

    // Berlin's request for a successor brings nothing new; what "news" may have ended in Munich is still to be asked for.
    @Test
    fun requestForASuccessorLeavesTheRechecksOfTheNextTab() {
        phone = MeteoGateSyncRig(folder.newFolder(), listOf(BERLIN, MUNICH))
        phone.add("old", longAgo)
        phone.add("munich", longAgo + 2 * HOUR, shape = munichShape)
        phone.sync(0)
        assertEquals(listOf("cap.munich"), shownAt(MUNICH))

        phone.at(14)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("old", by = "neverListed")
        phone.service.supersede("munich")
        phone.sync(15)
        assertEquals(emptyList<String>(), shownAt(BERLIN))
        assertEquals(emptyList<String>(), shownAt(MUNICH))
    }

    // "old" is recent, so the first request shows its end and brings nothing new. Only the second one brings "late", which ended "other" too.
    @Test
    fun successorThatIsListedLateEndsTheOlderWarningInTheSameSync() {
        phone.add("old", T0 - 5 * 60_000L)
        phone.add("other", longAgo)
        assertEquals("old (sound), other (sound)", phone.sync(0))
        phone.at(14)
        phone.service.supersede("old", by = "late")
        phone.service.supersede("other", by = "late")
        addLate()
        assertEquals("late (sound)", phone.sync(15))
    }

    // "old" is followed by "next", which holds Munich only and is known from there, and that one by "late".
    @Test
    fun lastSuccessorIsAskedForWhenTheFirstIsKnownAndOver() {
        phone = MeteoGateSyncRig(folder.newFolder(), listOf(BERLIN, MUNICH))
        phone.add("old", longAgo)
        phone.add("next", longAgo, shape = munichShape)
        phone.sync(0)
        assertEquals(listOf("cap.old"), shownAt(BERLIN))
        assertEquals(listOf("cap.next"), shownAt(MUNICH))

        phone.at(14)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("old", by = "next")
        phone.service.supersede("next", by = "late")
        addLate()
        phone.sync(15)
        assertEquals(listOf("cap.late"), shownAt(BERLIN))
        assertEquals(emptyList<String>(), shownAt(MUNICH))
    }

    // --- a Cancel ---

    @Test
    fun cancelOfTheOldMessageLeavesTheUpdateInForce() {
        phone.add("old", longAgo)
        phone.sync(0)
        phone.at(5)
        phone.add("update", msgType = "Update", references = listOf("old"))
        assertEquals("update (silent)", phone.sync(15))

        phone.at(20)
        phone.add("end", msgType = "Cancel", references = listOf("old"))
        assertEquals("update (silent)", phone.sync(30))
        assertEquals("update (silent)", phone.sync(200))
    }

    @Test
    fun cancelOfTheUpdateEndsIt() {
        phone.add("old", longAgo)
        phone.sync(0)
        phone.at(5)
        phone.add("update", msgType = "Update", references = listOf("old"))
        phone.sync(15)

        phone.at(20)
        phone.add("end", msgType = "Cancel", references = listOf("update"))
        assertEquals("", phone.sync(30))
    }

    // Both name "old". The cached copy of the one that ended still names it, but must not take the other along.
    @Test
    fun cancelOfOneWarningLeavesAnotherThatNamesTheSameMessage() {
        for (rainCameFirst in listOf(false, true)) {
            newPhone()
            phone.add("rain", longAgo + HOUR, level = ORANGE, references = listOf("old"))
            if (!rainCameFirst) phone.add("wind", longAgo, level = RED, references = listOf("old"))
            assertEquals(if (rainCameFirst) "rain (sound)" else "rain (sound), wind (sound)", phone.sync(0))

            phone.at(5)
            if (rainCameFirst) phone.add("wind", phone.clock - 60_000L, level = RED, references = listOf("old"))
            phone.add("end", msgType = "Cancel", references = listOf("rain"))
            for (minutes in listOf(15L, 30L, 200L)) assertEquals("rain came first: $rainCameFirst, at $minutes min", "wind (sound)", phone.sync(minutes))
            assertEquals("Each has sounded once", 2, AlertLogRepository.getAllEntries(phone.context).size)
        }
    }

    // What the cached copies name joins them for ECCC, which sends its whole history each time, and never for MeteoGate.
    @Test
    fun onlyCachedAlertsOfMeteoGateLoseTheirReferences() {
        fun alert(id: String, source: AlertSource, msgType: String, vararg names: String) = UnifiedAlert(
            id, source, BERLIN.latitude, BERLIN.longitude, AlertSeverity.ORANGE, "Wind", null, null, null, onset = null,
            expires = "2099-01-01T00:00:00Z", areaDesc = null, msgType = msgType, references = names.toList()
        )
        for ((source, left) in listOf(AlertSource.ECCC to emptyList(), AlertSource.METEOALARM to listOf("update"))) {
            newPhone()
            GlobalAlertCache.writeAlertsForLocation(phone.context, BERLIN, listOf(alert("update", source, "Update", "old")))
            // Written again without it, so the cached copy counts, and it keeps what it names.
            GlobalAlertCache.writeAlertsForLocation(phone.context, BERLIN, emptyList())
            assertEquals(listOf("old"), GlobalAlertCache.readAlertsForLocation(phone.context, BERLIN).single().references)
            GlobalAlertCache.writeAlertsForLocation(phone.context, BERLIN, listOf(alert("end", source, "Cancel", "old")))
            assertEquals("$source", left, GlobalAlertCache.readAlertsForLocation(phone.context, BERLIN).map { it.id })
        }
    }

    // Both follow "first": were the end of "second" sent with its references, the cache would drop "third" with it.
    @Test
    fun endOfOneWarningTakesNoOtherAlong() {
        phone.add("third", longAgo - HOUR, references = listOf("first"))
        phone.add("second", longAgo, references = listOf("first"))
        assertEquals("second (sound), third (sound)", phone.sync(0))

        phone.at(5)
        phone.add("new", shape = elsewhere)
        phone.service.supersede("second", by = "new")
        assertEquals("third (sound)", phone.sync(15))
        assertEquals(emptyList<String>(), fetched().single { it.msgType == "Cancel" }.references)
    }

    // --- which warning follows ---

    // Today's wind is withdrawn; tomorrow's was there before, and its notification must be the one that stays.
    @Test
    fun warningThatWasInForceBesideTheOldOneIsNotItsSuccessor() {
        for ((today, tomorrow) in listOf("a" to "z", "z" to "a")) {
            newPhone()
            phone.add(today, longAgo, type = WIND, days = 1..2)
            phone.add(tomorrow, longAgo + HOUR, type = WIND, days = 2..3)
            phone.sync(0)

            phone.at(5)
            phone.add("news", shape = elsewhere)
            phone.service.supersede(today, by = "neverListed")
            assertEquals("$tomorrow (sound)", phone.sync(15))
            assertEquals("$tomorrow (sound)", phone.sync(200))
        }
    }

    // The service itself names tomorrow's: one chain, and whichever key it has, its notification shows tomorrow's.
    @Test
    fun namedSuccessorThatWasKnownKeepsOneNotificationOfItsOwn() {
        for ((today, tomorrow) in listOf("a" to "z", "z" to "a")) {
            newPhone()
            phone.add(today, longAgo, days = 1..2)
            phone.add(tomorrow, longAgo + HOUR, days = 2..3)
            phone.sync(0)

            phone.at(5)
            phone.add("news", shape = elsewhere)
            phone.service.supersede(today, by = tomorrow)
            val after = phone.sync(15)
            assertEquals(if (tomorrow == "z") "z (silent)" else "a (sound)", after)
            assertEquals(after, phone.sync(30))
        }
    }

    // The user has heard of the orange one already; that the yellow one gives way to it is no news.
    @Test
    fun knownSuccessorMakesNoSecondSound() {
        phone.add("a", longAgo, level = YELLOW)
        phone.add("z", longAgo + HOUR, level = ORANGE)
        phone.sync(0)

        phone.at(5)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("a", by = "z")
        assertEquals("z (silent)", phone.sync(15))
    }

    private fun chainKeyAfterReplacement(add: () -> Unit): Map<String, String?> {
        newPhone()
        phone.add("old", longAgo, type = WIND, days = 1..2)
        phone.sync(0)
        phone.at(5)
        add()
        phone.service.supersede("old", by = "neverListed")
        phone.sync(15)
        return com.weatherapp.libre.alerts.cache.GlobalAlertCache.readAlertsForLocation(phone.context, FakeMeteoGate.BERLIN)
            .associate { it.id.removePrefix("cap.") to it.chainKey?.removePrefix("cap.") }
    }

    @Test
    fun successorIsFoundByKindOnlyWhenThereIsNoDoubt() {
        assertEquals("one of the same kind", mapOf("new" to "old"), chainKeyAfterReplacement { phone.add("new", type = WIND, days = 1..2) })
        assertEquals("one that follows directly", mapOf("new" to "old"), chainKeyAfterReplacement { phone.add("new", type = WIND, days = 2..3) })
        assertEquals("one days later", mapOf("new" to "new"), chainKeyAfterReplacement { phone.add("new", type = WIND, days = 5..6) })
        assertEquals("another kind", mapOf("new" to "new"), chainKeyAfterReplacement { phone.add("new", type = "10; Rain") })
        assertEquals("another sender", mapOf("new" to "new"), chainKeyAfterReplacement { phone.add("new", type = WIND, sender = "other@test") })
        assertEquals("two of the kind", mapOf("new" to "new", "new2" to "new2"), chainKeyAfterReplacement {
            phone.add("new", type = WIND)
            phone.add("new2", type = WIND)
        })
    }

    // An old message that is listed late did not follow the newer one, even if the service says so: both would vanish in one chain.
    @Test
    fun successorIsALaterMessage() {
        phone.add("old", longAgo)
        phone.sync(0)

        phone.at(5)
        phone.service.addWarning("earlier", longAgo - HOUR, level = ORANGE, listedMillis = phone.clock, expiresMillis = 4_070_908_800_000L + 24 * HOUR)
        phone.service.supersede("old", by = "earlier")
        assertEquals("earlier (sound)", phone.sync(200))
    }

    // Two updates of a warning that this phone never saw.
    @Test
    fun twoWarningsThatNameTheSameUnknownOneAreBothShown() {
        phone.add("wind", longAgo, references = listOf("unknown"))
        phone.add("rain", longAgo + HOUR, references = listOf("unknown"))
        assertEquals("rain (sound), wind (sound)", phone.sync(0))
        assertEquals("rain (sound), wind (sound)", phone.sync(15))
    }

    // Neither was sent after the other, so neither replaces the other; the cache would keep one of them.
    @Test
    fun warningsOfOneTimeThatNameEachOtherAreBothShown() {
        for (secondNames in listOf(listOf("first"), emptyList())) {
            newPhone()
            phone.add("first", longAgo, references = listOf("second"))
            phone.add("second", longAgo, references = secondNames)
            assertEquals("first (sound), second (sound)", phone.sync(0))
            assertEquals("first (sound), second (sound)", phone.sync(15))
            assertEquals("first (sound), second (sound)", phone.sync(200))
        }
    }

    // --- what the listing remembers ---

    @Test
    fun onlyTheSupersededAreaEnds() {
        phone.add("parts", longAgo, area = 0)
        phone.service.addWarning(
            "parts", longAgo, shape = square(11.0, 48.0, 12.0, 49.0), area = 1, level = ORANGE, expiresMillis = 4_070_908_800_000L + 24 * HOUR
        )
        assertEquals("parts (sound)", phone.sync(0))

        phone.at(5)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("parts", area = 0)
        assertEquals("", phone.sync(15))
        assertEquals(listOf("Alert"), (phone.fetch(MUNICH) as AlertFetchResult.Success).alerts.map { it.msgType })
    }

    @Test
    fun endedWarningStaysEndedWhenItIsListedAgain() {
        phone.add("old", longAgo)
        phone.sync(0)
        phone.at(5)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("old")
        assertEquals("", phone.sync(15))

        phone.service.reinstate("old")
        assertEquals("", phone.sync(200))
    }

    @Test
    fun endIsReportedUntilTheMessageExpiresOrFiveDaysHavePassed() {
        phone.service.addWarning("dated", longAgo, level = ORANGE, expiresMillis = T0 + 10 * HOUR)
        phone.service.addWarning("undated", longAgo, level = ORANGE, hasExpiry = false)
        assertEquals(2, fetched().size)
        phone.service.supersede("dated")
        phone.service.supersede("undated")

        fun endedAfter(hours: Long): Set<String> {
            phone.at(hours * 60)
            return fetched().filter { it.msgType == "Cancel" }.map { it.id }.toSet()
        }
        assertEquals(setOf("cap.dated", "cap.undated"), endedAfter(4))
        assertEquals(setOf("cap.dated", "cap.undated"), endedAfter(9))
        assertEquals(setOf("cap.undated"), endedAfter(13))
        assertEquals(setOf("cap.undated"), endedAfter(4 * 24))
        assertEquals(emptySet<String>(), endedAfter(6 * 24))
    }

    // The phone was off when "next" came and was withdrawn: a warning that is over when it is first seen says as much as a new one.
    @Test
    fun endIsLearnedFromAWarningThatIsOverItself() {
        phone.add("old", longAgo)
        assertEquals("old (sound)", phone.sync(0))
        phone.at(5)
        phone.add("next", shape = elsewhere)
        phone.service.supersede("old", by = "next")
        phone.at(6)
        phone.service.supersede("next")
        assertEquals("", phone.sync(15))
    }

    // "update" was short and is over itself. The listing never brought the mark of "old", only the name in "update".
    @Test
    fun replacedWarningStaysAwayWhenTheOneThatNamedItIsForgotten() {
        phone.add("old", longAgo)
        assertEquals("old (sound)", phone.sync(0))
        phone.at(5)
        phone.service.addWarning(
            "update", phone.clock, level = ORANGE, expiresMillis = T0 + 60 * 60_000L, references = "sender@test,cap.old,2026-12-14T19:00:00+00:00"
        )
        phone.service.supersede("old", by = "update")
        phone.sync(15)
        phone.at(20)
        phone.add("news", shape = elsewhere)
        phone.service.supersede("update", by = "news")
        for (minutes in listOf(30L, 75L, 90L, 200L, 215L)) assertEquals("at $minutes min", "", phone.sync(minutes))
    }

    // The newer message holds Berlin only. Whether Berlin is a tab must make no difference to Munich.
    @Test
    fun resultOfAPlaceDoesNotDependOnTheOtherTabs() {
        val both = square(11.0, 48.0, 14.0, 53.0)
        val results = listOf(true, false).map { berlinIsATab ->
            newPhone()
            phone.add("old", longAgo, shape = both)
            if (berlinIsATab) phone.fetch()
            phone.fetch(MUNICH)
            phone.at(5)
            phone.add("new", references = listOf("old"))
            phone.at(15)
            if (berlinIsATab) assertEquals(listOf("cap.new"), fetched().map { it.id })
            (phone.fetch(MUNICH) as AlertFetchResult.Success).alerts.map { it.id to it.msgType }
        }
        assertEquals(listOf("cap.old" to "Alert"), results[0])
        assertEquals(results[1], results[0])
    }
}
