// Proves that ECCC folder listings and CAP files are shared and remembered only when that cannot hide a warning.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.CALGARY
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.EDMONTON
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.FILE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.LATER_FILE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.OFFICE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.OFFICE_DAY_BEFORE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.ST_ALBERT
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.assertFailure
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.capXml
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.filePage
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.folderPage
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.idsOf
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.withHours
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.providers.InMemoryEcccMemoStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Runs on Robolectric so that CAP files go through Android's own XML parser, as on a phone.
 * The file on disk has its own tests: [EcccFolderMemoStoreTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EcccFolderMemoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        cacheDir = tempFolder.newFolder("cache")
    }

    @Test
    fun a_finishedHoursAreNotAskedForAgainEvenAfterARestart() {
        val yesterdaysHours = (15..23).map { "$it" }
        val todaysHours = (0..10).map { "%02d".format(it) }
        val finished = yesterdaysHours.map { "$OFFICE_DAY_BEFORE$it/" } + todaysHours.map { "$OFFICE$it/" }
        val datamart = EcccFakeDatamart().apply {
            answer(OFFICE_DAY_BEFORE, folderPage(OFFICE_DAY_BEFORE, yesterdaysHours))
            answer(OFFICE, folderPage(OFFICE, todaysHours))
            finished.forEachIndexed { i, url ->
                answer(url, filePage(url, "$i.cap"))
                answer("$url$i.cap", capXml("$i"))
            }
        }
        val memo = EcccFolderMemo(cacheDir)
        // Each place's verdict on a file survives a restart in the app too.
        val verdicts = InMemoryEcccMemoStore()
        fun requestsOfSync(now: String, memo: EcccFolderMemo): List<String> {
            val ids = idsOf(datamart.sync(now, memo, verdicts = verdicts).single())
            assertTrue("At $now: $ids", ids.containsAll((2..19).map { "$it" }))
            return datamart.takeRequested()
        }

        val first = requestsOfSync("2026-12-11T13:00:00Z", memo)
        val second = requestsOfSync("2026-12-11T13:15:00Z", memo)
        val restarted = requestsOfSync("2026-12-11T13:30:00Z", EcccFolderMemo(cacheDir))
        val afterFourHours = requestsOfSync("2026-12-11T17:00:00Z", EcccFolderMemo(cacheDir))
        val next = requestsOfSync("2026-12-11T17:15:00Z", EcccFolderMemo(cacheDir))
        println(
            "COUNT case a: first sync ${first.size}, second sync ${second.size}, after a restart ${restarted.size}, " +
                "after 4 hours ${afterFourHours.size}, the sync after that ${next.size}"
        )

        assertEquals("The first sync asks for all 20 hour folders", finished.toSet(), first.filter { it in finished }.toSet())
        assertEquals(emptyList<String>(), second.filter { it in finished })
        assertEquals(emptyList<String>(), restarted.filter { it in finished })
        assertTrue("The day folders are asked for at every sync", restarted.containsAll(listOf(OFFICE, OFFICE_DAY_BEFORE)))
        // Hour 15 of the day before ended more than 24 hours ago by then.
        assertEquals(finished.drop(1).toSet(), afterFourHours.filter { it in finished }.toSet())
        assertEquals(emptyList<String>(), next.filter { it in finished })
    }

    @Test
    fun b_theCurrentHourAndOneThatEndedLessThanTwoHoursAgoAreAskedForAgain() {
        val datamart = withHours("11", "13").apply {
            file("11", FILE, "first")
            file("13", LATER_FILE, "second")
        }
        val memo = EcccFolderMemo(cacheDir)

        datamart.sync("2026-12-11T13:50:00Z", memo)
        datamart.takeRequested()
        datamart.sync("2026-12-11T13:59:59Z", memo)
        val again = datamart.takeRequested()

        assertTrue("$again", "${OFFICE}11/" in again)
        assertTrue("$again", "${OFFICE}13/" in again)
    }

    @Test
    fun b2_anHourListedBeforeItWasFinishedIsAskedForOnceMoreAfterwards() {
        val datamart = withHours("12").apply { file("12", FILE, "first") }
        val memo = EcccFolderMemo(cacheDir)

        datamart.sync("2026-12-11T14:59:30Z", memo)
        // Less than 60 seconds later the listing is shared, but it was made too early to be remembered.
        datamart.sync("2026-12-11T15:00:10Z", memo)
        datamart.files("12", FILE to "first", LATER_FILE to "late")

        assertEquals(listOf("first", "late"), datamart.idsAt("2026-12-11T15:15:00Z", memo))
    }

    /** As in 20261221/CWHX/08, whose newest file came 21 minutes after the hour (Orchestrator, 2026-12-21). */
    @Test
    fun b3_aFileThatAppearsTwentyOneMinutesAfterTheHourIsFoundByTheNextSync() {
        val datamart = withHours("08").apply { file("08", FILE, "first") }
        val memo = EcccFolderMemo(cacheDir)

        assertEquals(listOf("first"), datamart.idsAt("2026-12-11T09:20:00Z", memo))
        datamart.files("08", FILE to "first", LATER_FILE to "late")

        assertEquals(listOf("first", "late"), datamart.idsAt("2026-12-11T09:35:00Z", memo))
    }

    @Test
    fun b4_aFileFiledFiveHoursLateIsFoundWithinFourHours() {
        val datamart = withHours("05").apply { file("05", FILE, "first") }
        val memo = EcccFolderMemo(cacheDir)
        val start = Instant.parse("2026-12-11T08:00:00Z")
        val filed = Instant.parse("2026-12-11T11:00:00Z") // Hour 05 ended at 06:00.

        val listed = mutableListOf<Instant>()
        val found = mutableListOf<Instant>()
        for (now in generateSequence(start) { it.plusSeconds(15 * 60L) }.takeWhile { it <= filed.plusSeconds(4 * 3600L) }) {
            if (now == filed) datamart.files("05", FILE to "first", LATER_FILE to "late")
            if ("late" in datamart.idsAt("$now", memo)) found.add(now)
            if ("${OFFICE}05/" in datamart.takeRequested()) listed.add(now)
        }

        assertEquals(Instant.parse("2026-12-11T12:00:00Z"), found.first())
        assertEquals("Every sync from then on finds it", 13, found.size)
        assertEquals("Asked for once in 4 hours", listOf(start, start.plusSeconds(4 * 3600L)), listed)
    }

    @Test
    fun b5_theTimeOfAListingIsTheTimeBeforeTheRequest() {
        val hour = "${OFFICE}05/"
        val datamart = withHours("05").apply { file("05", FILE, "first") }
        val memo = EcccFolderMemo(cacheDir)
        // Hour 05 is finished at 08:00, ten seconds after the request; the answer takes thirty.
        val clock = SettableClock(Instant.parse("2026-12-11T07:59:50Z"))
        datamart.onRequest = { if (it == hour) clock.time = Instant.parse("2026-12-11T08:00:20Z") }

        assertEquals(listOf("first"), idsOf(datamart.sync(clock, memo).single()))
        datamart.files("05", FILE to "first", LATER_FILE to "late")

        assertEquals(listOf("first", "late"), datamart.idsAt("2026-12-11T08:15:00Z", memo))
    }

    /** The finished hour 05 answers [page] with 200 at one sync and its real listing at the next: is the warning found? */
    private fun assertAskedForAgainAfter(page: String) {
        val datamart = withHours("05").apply {
            answer("${OFFICE}05/", page)
            answer("${OFFICE}05/$LATER_FILE", capXml("on the page"))
        }
        val memo = EcccFolderMemo(tempFolder.newFolder())
        val onThePage = if (LATER_FILE in page) listOf("on the page") else emptyList()

        assertEquals("Used for this sync: $page", onThePage, datamart.idsAt("2026-12-11T13:00:00Z", memo))
        datamart.file("05", FILE, "warning")

        assertEquals(page, listOf("warning"), datamart.idsAt("2026-12-11T13:15:00Z", memo))
    }

    @Test
    fun c_aFinishedHourThatCouldNotBeReadIsAskedForAgain() {
        val unreadable = listOf<EcccFakeDatamart.() -> Unit>(
            { answer("${OFFICE}05/", "Error", code = 500) },
            { breakOff("${OFFICE}05/", filePage("${OFFICE}05/", FILE)) }
        )
        for (makeUnreadable in unreadable) {
            val datamart = withHours("05").apply(makeUnreadable)
            val memo = EcccFolderMemo(tempFolder.newFolder())

            assertFailure(datamart.sync("2026-12-11T13:00:00Z", memo).single())
            assertFailure(datamart.sync("2026-12-11T13:00:10Z", memo).single())
            datamart.file("05", FILE, "found")

            assertEquals(listOf("found"), datamart.idsAt("2026-12-11T13:00:20Z", memo))
        }
    }

    @Test
    fun c2_aMissingFinishedHourIsAskedForAgainAtTheNextSync() {
        val datamart = withHours("05").apply { remove("${OFFICE}05/") }
        val memo = EcccFolderMemo(cacheDir)

        assertEquals(emptyList<String>(), datamart.idsAt("2026-12-11T13:00:00Z", memo))
        datamart.file("05", FILE, "found")

        assertEquals(listOf("found"), datamart.idsAt("2026-12-11T13:15:00Z", memo))
    }

    @Test
    fun c3_aPageThatIsNotTheListingOfTheFolderIsAskedForAgain() {
        assertAskedForAgainAfter("<html><title>Maintenance</title>The site is being serviced.</html>")
        assertAskedForAgainAfter("<html><title>Maintenance</title><a href=\"$LATER_FILE\">$LATER_FILE</a></html>")
        assertAskedForAgainAfter(filePage("${OFFICE}04/", LATER_FILE))
    }

    @Test
    fun c4_anEmptyListingIsAskedForAgain() {
        assertAskedForAgainAfter(filePage("${OFFICE}05/"))
    }

    @Test
    fun c5_aListingCutShortWithACleanCloseIsAskedForAgain() {
        val datamart = withHours("05").apply { files("05", "1.cap" to "1", "2.cap" to "2", "3.cap" to "3") }
        val memo = EcccFolderMemo(cacheDir)
        val whole = filePage("${OFFICE}05/", "1.cap", "2.cap", "3.cap")
        datamart.answer("${OFFICE}05/", whole.substringBefore("<a href=\"2.cap\">"))

        assertEquals(listOf("1"), datamart.idsAt("2026-12-11T13:00:00Z", memo))
        datamart.answer("${OFFICE}05/", whole)

        assertEquals(listOf("1", "2", "3"), datamart.idsAt("2026-12-11T13:15:00Z", memo))
    }

    @Test
    fun c6_aRememberedFolderWhoseFileIsGoneIsAskedForAgain() {
        val datamart = withHours("05").apply { file("05", FILE, "gone") }

        assertEquals(listOf("gone"), datamart.idsAt("2026-12-11T13:00:00Z", EcccFolderMemo(cacheDir)))
        datamart.file("05", LATER_FILE, "present")
        datamart.remove("${OFFICE}05/$FILE")
        // The new process asks for the remembered file, and the server has it no more.
        assertFailure(datamart.sync("2026-12-11T13:15:00Z", EcccFolderMemo(cacheDir)).single())

        assertEquals("After a restart too", listOf("present"), datamart.idsAt("2026-12-11T13:30:00Z", EcccFolderMemo(cacheDir)))
    }

    @Test
    fun c7_aListingJustSharedWhoseFileIsGoneIsAskedForAgain() {
        val datamart = withHours("13").apply { answer("${OFFICE}13/", filePage("${OFFICE}13/", FILE)) }
        val memo = EcccFolderMemo(cacheDir)

        assertFailure(datamart.sync("2026-12-11T13:20:00Z", memo).single())
        datamart.file("13", LATER_FILE, "present")

        assertEquals(listOf("present"), datamart.idsAt("2026-12-11T13:20:10Z", memo))
    }

    @Test
    fun d_aFileThatAppearsInTheCurrentHourIsFoundByTheNextSync() {
        val datamart = withHours("05", "13").apply { file("05", FILE, "first") }
        val memo = EcccFolderMemo(cacheDir)

        assertEquals(listOf("first"), datamart.idsAt("2026-12-11T13:05:00Z", memo))
        datamart.file("13", LATER_FILE, "second")

        assertEquals(listOf("first", "second"), datamart.idsAt("2026-12-11T13:20:00Z", memo))
    }

    @Test
    fun d2_aWarningInARememberedHourIsFoundForATabAddedLater() {
        val datamart = withHours("05").apply { file("05", FILE, "warning") }

        val first = datamart.sync("2026-12-11T13:00:00Z", EcccFolderMemo(cacheDir), CALGARY)
        val later = datamart.sync("2026-12-11T14:00:00Z", EcccFolderMemo(cacheDir), CALGARY, EDMONTON)

        assertEquals(listOf(emptyList<String>()), first.map { idsOf(it) })
        assertEquals(listOf(emptyList(), listOf("warning")), later.map { idsOf(it) })
    }

    @Test
    fun e_threeTabsOfOneProvinceAskOnceForEachFolderAndFile() {
        val datamart = withHours("05", "13").apply {
            file("05", FILE, "first")
            file("13", LATER_FILE, "second")
        }

        val results = datamart.sync("2026-12-11T13:20:00Z", EcccFolderMemo(cacheDir), EDMONTON, CALGARY, ST_ALBERT)
        val requested = datamart.takeRequested()
        println("COUNT case e: ${requested.size} requests for ${requested.distinct().size} addresses")

        val both = listOf("first", "second")
        assertEquals(listOf(both, emptyList(), both), results.map { idsOf(it) })
        assertEquals("Nothing is asked twice", requested.distinct(), requested)
        assertTrue(requested.containsAll(listOf("${OFFICE}05/$FILE", "${OFFICE}13/$LATER_FILE")))
    }

    @Test
    fun e2_aSharedListingIsAskedForAgainAfterSixtySeconds() {
        val datamart = withHours("13")
        val memo = EcccFolderMemo(cacheDir)

        datamart.sync("2026-12-11T13:20:00Z", memo)
        datamart.file("13", LATER_FILE, "new")

        assertEquals("Shared", emptyList<String>(), datamart.idsAt("2026-12-11T13:20:59Z", memo))
        assertEquals("Asked again", listOf("new"), datamart.idsAt("2026-12-11T13:21:00Z", memo))
    }

    @Test
    fun f3_anHourThatIsStillOpenByTheServersClockIsNotRemembered() {
        val datamart = withHours("12").apply {
            file("12", FILE, "first")
            answer("${OFFICE}12/", filePage("${OFFICE}12/", FILE), date = "Fri, 11 Dec 2026 12:30:00 GMT")
        }
        val memo = EcccFolderMemo(cacheDir)

        datamart.sync("2026-12-11T15:30:00Z", memo)
        datamart.files("12", FILE to "first", LATER_FILE to "warning")

        assertEquals(listOf("first", "warning"), datamart.idsAt("2026-12-11T15:45:00Z", memo))
    }

    @Test
    fun f4_anAnswerFromAnotherAddressWithAnotherCodeOrWithoutADateIsNotRemembered() {
        val listing = filePage("${OFFICE}05/", FILE)
        val answers = mapOf<String, EcccFakeDatamart.() -> Unit>(
            "redirected" to { answer("${OFFICE}05/", listing, redirected = true) },
            "203" to { answer("${OFFICE}05/", listing, code = 203) },
            "no Date" to { answer("${OFFICE}05/", listing, hasDate = false) }
        )
        for ((name, makeAnswer) in answers) {
            val datamart = withHours("05").apply { file("05", FILE, "first") }.apply(makeAnswer)
            val memo = EcccFolderMemo(tempFolder.newFolder())

            assertEquals(name, listOf("first"), datamart.idsAt("2026-12-11T13:00:00Z", memo))
            datamart.files("05", FILE to "first", LATER_FILE to "warning")

            assertEquals(name, listOf("first", "warning"), datamart.idsAt("2026-12-11T13:15:00Z", memo))
        }
    }

    @Test
    fun j_capFilesAreKeptForTenMinutesAndAtMostAThousand() {
        fun alert(id: String) = CapAlert(id, "sender", Instant.EPOCH, "Actual", "Alert")
        val start = Instant.parse("2026-12-11T13:00:00Z")
        val memo = EcccFolderMemo()

        memo.putCapFile("0", alert("0"), start)
        assertNotNull(memo.capFile("0", start.plusSeconds(599)))
        assertNull(memo.capFile("0", start.plusSeconds(600)))
        assertNull("Read in the future: the clock was set back", memo.capFile("0", start.minusSeconds(1)))

        for (i in 1..1000) memo.putCapFile("$i", alert("$i"), start)
        assertNull("The oldest goes first", memo.capFile("0", start))
        assertEquals("1", memo.capFile("1", start)?.identifier)
        assertEquals("1000", memo.capFile("1000", start)?.identifier)
    }

    private class SettableClock(@Volatile var time: Instant) : Clock() {
        override fun instant(): Instant = time
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
    }
}
