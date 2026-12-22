// Proves what the ECCC folder memo keeps on disk: what it writes, what it believes when it reads, and how it is cleared.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.CacheInspector
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.FILE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.LATER_FILE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.OFFICE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.capXml
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.page
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.withHours
import com.weatherapp.libre.alerts.providers.DefaultEcccMemoStore
import com.weatherapp.libre.alerts.providers.EcccFolderListing
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.routing.AlertProviderRouter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EcccFolderMemoStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var cacheDir: File

    private val hour = "${OFFICE}05/"
    private val hourEnd = Instant.parse("2026-12-11T06:00:00Z")

    @Before
    fun setUp() {
        cacheDir = tempFolder.newFolder("cache")
    }

    @After
    fun forgetWhatTheProcessShares() = EcccFolderMemo.shared.clear()

    /** A memo that finds [content] in its file, as a new process does. */
    private fun memoReading(content: String): EcccFolderMemo {
        val folder = tempFolder.newFolder()
        File(folder, EcccFolderMemo.STORE_PATH).apply { parentFile!!.mkdirs() }.writeText(content)
        return EcccFolderMemo(folder)
    }

    /** A memo file with hour 05 listed at [listedAt]. */
    private fun storeOf(listedAt: Instant, version: Int = 1, files: String = "[\"$FILE\"]") =
        "{\"version\":$version,\"folders\":{\"$hour\":" +
            "{\"hourEnd\":${hourEnd.epochSecond},\"listedAt\":${listedAt.epochSecond},\"files\":$files}}}"

    @Test
    fun f_anUnreadableMemoFileCountsAsEmpty() {
        val noon = Instant.parse("2026-12-11T12:00:00Z")
        val contents = listOf(
            "", "null", "[]", "{", "{\"folders\":null}",
            "{\"version\":1,\"folders\":{\"$hour\":null}}",
            "{\"version\":1,\"folders\":{\"$hour\":{}}}",
            storeOf(noon, files = "null"), storeOf(noon, files = "[null]"), storeOf(noon, files = "[]"),
            storeOf(noon, files = "\"x\"")
        )
        for (content in contents) {
            val datamart = withHours("05").apply { file("05", FILE, "warning") }

            assertEquals("Memo file: $content", listOf("warning"), datamart.idsAt("2026-12-11T13:00:00Z", memoReading(content)))
            assertTrue("Memo file: $content", hour in datamart.takeRequested())
        }
    }

    @Test
    fun f2_whatWasListedInTheFutureIsAskedForAgainAndForgottenForGood() {
        val datamart = withHours("12").apply { file("12", FILE, "first") }
        // It is really 12:30 and hour 12 is still open, but the phone's clock, and the Date it was given, say 15:30.
        datamart.sync("2026-12-11T15:30:00Z", EcccFolderMemo(cacheDir))
        datamart.files("12", FILE to "first", LATER_FILE to "warning")

        val clockSetBack = datamart.idsAt("2026-12-11T12:45:00Z", EcccFolderMemo(cacheDir))
        val threeHoursLater = datamart.idsAt("2026-12-11T15:45:00Z", EcccFolderMemo(cacheDir))

        assertEquals(listOf("first", "warning"), clockSetBack)
        assertEquals(listOf("first", "warning"), threeHoursLater)
    }

    @Test
    fun f5_aFolderInTheFileCountsOnlyWhenItWasListedTwoHoursAfterItsEnd() {
        val finished = hourEnd.plusSeconds(2 * 3600L)
        val now = Instant.parse("2026-12-11T09:00:00Z")

        val inTime = memoReading(storeOf(finished)).listing(hour, now)
        val tooEarly = memoReading(storeOf(finished.minusSeconds(1))).listing(hour, now)

        assertEquals(EcccFolderListing(files = listOf(FILE)), inTime)
        assertNull(tooEarly)
    }

    @Test
    fun f6_aFileOfAnotherVersionCountsAsEmpty() {
        val noon = Instant.parse("2026-12-11T12:00:00Z")

        assertEquals(EcccFolderListing(files = listOf(FILE)), memoReading(storeOf(noon, version = 1)).listing(hour, noon))
        assertNull(memoReading(storeOf(noon, version = 2)).listing(hour, noon))
    }

    @Test
    fun f7_aDayFolderIsNeverRememberedEvenWithAFileOfItsOwn() {
        val datamart = withHours("05").apply {
            file("05", FILE, "in the hour")
            answer(OFFICE, page(OFFICE, listOf("direct.cap", "05/")))
            answer("${OFFICE}direct.cap", capXml("direct"))
        }

        assertEquals(listOf("direct", "in the hour"), datamart.idsAt("2026-12-11T13:00:00Z", EcccFolderMemo(cacheDir)))
        val restarted = EcccFolderMemo(cacheDir)
        val now = Instant.parse("2026-12-11T13:15:00Z")
        assertEquals("Sanity: the hour is", EcccFolderListing(files = listOf(FILE)), restarted.listing(hour, now))
        assertNull(restarted.listing(OFFICE, now))

        datamart.answer(OFFICE, page(OFFICE, listOf("direct.cap", "05/", "13/")))
        datamart.file("13", LATER_FILE, "new hour")
        assertEquals(listOf("direct", "in the hour", "new hour"), datamart.idsAt("$now", restarted))
    }

    @Test
    fun g_clearingTheCacheEmptiesTheMemoOnDiskAndInMemory() {
        val context = RuntimeEnvironment.getApplication()
        val memo = EcccFolderMemo.shared
        memo.useCacheDir(context.cacheDir)
        val stored = File(context.cacheDir, EcccFolderMemo.STORE_PATH)
        val datamart = withHours("05").apply { file("05", FILE, "warning") }

        datamart.sync("2026-12-11T13:00:00Z", memo)
        assertTrue("Sanity: the finished hour is on disk", stored.isFile)
        datamart.takeRequested()
        datamart.sync("2026-12-11T13:00:10Z", memo)
        assertEquals("Sanity: everything is remembered", emptyList<String>(), datamart.takeRequested())

        CacheInspector.clearWeatherCache(context)

        assertFalse("The file must be gone", stored.exists())
        datamart.sync("2026-12-11T13:00:20Z", memo)
        val asked = datamart.takeRequested()
        assertTrue("$asked", asked.containsAll(listOf(OFFICE, hour, "$hour$FILE")))
    }

    @Test
    fun h_theAppsProviderUsesTheSharedMemoInTheCacheFolder() {
        val context = RuntimeEnvironment.getApplication()
        // As in a new process: the stores are set up when the preferences are first opened.
        DefaultEcccMemoStore::class.java.getDeclaredField("prefs").apply { isAccessible = true }.set(null, null)
        LocationPreferences(context)

        val provider = AlertProviderRouter.getProviderForCountryCode("CA")
        val memo = EcccProvider::class.java.getDeclaredField("folderMemo").apply { isAccessible = true }.get(provider)
        assertSame(EcccFolderMemo.shared, memo)

        withHours("05").apply { file("05", FILE, "warning") }.sync("2026-12-11T13:00:00Z", EcccFolderMemo.shared)
        assertTrue(File(context.cacheDir, EcccFolderMemo.STORE_PATH).isFile)
    }

    @Test
    fun i_foldersAreDroppedTwentySixHoursAfterTheirEndAtAWrite() {
        val memo = EcccFolderMemo(cacheDir)
        fun rememberAnHourEndingAt(end: Instant, url: String) =
            memo.remember(url, listOf(FILE), end, end.plusSeconds(2 * 3600L))

        rememberAnHourEndingAt(hourEnd, "old")
        rememberAnHourEndingAt(hourEnd.plusSeconds(1), "young")
        memo.save(hourEnd.plusSeconds(26 * 3600L + 1))

        val restarted = EcccFolderMemo(cacheDir)
        val whileUsed = hourEnd.plusSeconds(3 * 3600L)
        assertNull(restarted.listing("old", whileUsed))
        assertEquals(EcccFolderListing(files = listOf(FILE)), restarted.listing("young", whileUsed))
    }
}
