// Proves with recorded files that Canadian warnings come in the phone's language, and that only their texts depend on it (R5.1, audit M4); also that only messages of status Actual count (L2).
package com.weatherapp.libre.alerts

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.providers.EcccMemoEntry
import com.weatherapp.libre.alerts.providers.EcccMemoStore
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.providers.InMemoryEcccMemoStore
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [EcccLanguageTest.CountingNotificationManager::class])
class EcccLanguageTest {

    /** Counts the posts with and without sound. */
    @Implements(NotificationManager::class)
    class CountingNotificationManager : ShadowNotificationManager() {
        @Implementation
        override fun notify(tag: String?, id: Int, notification: Notification) {
            if (notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY) silent++ else sounds++
            super.notify(tag, id, notification)
        }

        companion object {
            var sounds = 0
            var silent = 0
        }
    }

    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        CountingNotificationManager.sounds = 0
        CountingNotificationManager.silent = 0
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun place(name: String, admin1: String, latitude: Double, longitude: Double) =
        LocationItem(name = name, admin1 = admin1, country = "Canada", countryCode = "CA", latitude = latitude, longitude = longitude)

    private val edmonton = place("Edmonton", "Alberta", 53.536, -113.515)
    private val york = place("York", "Manitoba", 56.905, -90.82)
    private val churchill = place("Churchill", "Manitoba", 57.848, -94.074)
    private val gatineau = place("Gatineau", "Quebec", 45.4765, -75.7013)
    private val capAuxMeules = place("Cap-aux-Meules", "Quebec", 47.3786, -61.8608)

    private val statement = "T_WSCN16_C_CWWG_202612111101_1316540761.cap"
    private val statementEnded = "T_WSCN16_C_CWWG_202612111207_2631549975.cap"
    private val blizzard = "T_WWCN12_C_CWWG_202612062011_3168462660.cap"
    private val freezingRain = "T_WZCN90_C_CWTO_202611270508_2425770882.cap"
    private val wind = "T_WWCN13_C_CWHX_202612010848_3580549950.cap"

    private fun real(name: String): String = javaClass.getResourceAsStream("/eccc/$name")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }

    /** The Datamart with exactly [files], whose names tell the office and the hour; [failing] are the hour folders that answer 500. */
    private class Datamart(private val files: Map<String, String>, private val failing: Set<String> = emptySet()) {
        val requestedFiles = mutableListOf<String>()

        private fun page(url: String): Pair<Int, String> {
            for ((name, xml) in files) {
                val (office, stamp) = name.split("_").let { it[3] to it[4] }
                val day = stamp.take(8)
                val hour = stamp.substring(8, 10)
                val folder = "https://dd.weather.gc.ca/$day/WXO-DD/alerts/cap/$day/$office/"
                if (url == "$folder$hour/$name") return 200 to xml.also { requestedFiles.add(name) }
                if (url == "$folder$hour/") {
                    return if (hour in failing) 500 to "" else 200 to files.keys.filter { "_$office" in it && it.contains("_$day$hour") }.joinToString("\n") { "<a href=\"$it\">$it</a>" }
                }
                if (url == folder) return 200 to files.keys.filter { "_$office" in it }.map { it.split("_")[4].substring(8, 10) }.distinct().joinToString("\n") { "<a href=\"$it/\">$it/</a>" }
            }
            return 404 to ""
        }

        val client: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val (code, body) = page(chain.request().url.toString())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("Status $code").body(body.toResponseBody()).build()
        }.build()
    }

    private fun provider(
        datamart: Datamart,
        now: String,
        verdicts: EcccMemoStore = InMemoryEcccMemoStore(),
        folders: EcccFolderMemo = EcccFolderMemo()
    ) = EcccProvider(datamart.client, verdicts, Clock.fixed(Instant.parse(now), ZoneOffset.UTC), folders)

    private fun alertsOf(result: AlertFetchResult): List<UnifiedAlert> {
        assertTrue("Expected a Success but was $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts
    }

    /** What a phone set to [language] finds at [place] when only [files] are filed. */
    private fun found(language: Locale, place: LocationItem, now: String, vararg files: Pair<String, String>): List<UnifiedAlert> {
        Locale.setDefault(language)
        return runBlocking { alertsOf(provider(Datamart(files.toMap()), now).fetchAlertsForLocation(place)) }
    }

    /** The recorded [file] at [place], on a French and on an English phone. */
    private fun both(file: String, place: LocationItem, now: String): Pair<UnifiedAlert, UnifiedAlert> =
        found(Locale.CANADA_FRENCH, place, now, file to real(file)).single() to found(Locale.CANADA, place, now, file to real(file)).single()

    private fun UnifiedAlert.withoutTexts() = copy(eventNative = "", headline = null, description = null, instruction = null, areaDesc = null)

    @Test
    fun aFrenchPhoneInGatineauReadsTheFrenchPartOfTheFile() {
        val (french, english) = both(freezingRain, gatineau, "2026-11-27T06:00:00Z")

        assertEquals("pluie verglaçante", french.eventNative)
        assertEquals("avertissement jaune - pluie verglaçante - en vigueur", french.headline)
        assertTrue("${french.description}", french.description!!.startsWith("La pluie verglaçante se poursuit"))
        assertEquals("Prenez garde aux chutes de glace et de branches.", french.instruction)
        assertEquals("freezing rain", english.eventNative)
        assertEquals("yellow warning - freezing rain - in effect", english.headline)
        assertTrue("${english.description}", english.description!!.startsWith("Ice build-up"))
    }

    @Test
    fun theAreaIsNamedInThePhonesLanguageToo() {
        val (french, english) = both(statement, edmonton, "2026-12-11T11:30:00Z")

        assertEquals("ville d'Edmonton - St. Albert - Sherwood Park", french.areaDesc)
        assertEquals("City of Edmonton - St. Albert - Sherwood Park", english.areaDesc)
        assertEquals("météo", french.eventNative)
    }

    @Test
    fun severityMatchAndEndingAreTheSameInBothLanguages() {
        val cases = listOf(
            Triple(statement, edmonton, "2026-12-11T11:30:00Z"),
            Triple(statementEnded, edmonton, "2026-12-11T12:30:00Z"),
            Triple(blizzard, york, "2026-12-06T21:00:00Z"),
            Triple(blizzard, churchill, "2026-12-06T21:00:00Z"),
            Triple(freezingRain, gatineau, "2026-11-27T06:00:00Z"),
            Triple(wind, capAuxMeules, "2026-12-01T10:00:00Z")
        )
        for ((file, place, now) in cases) {
            val (french, english) = both(file, place, now)

            assertEquals("$file at ${place.name}", english.withoutTexts(), french.withoutTexts())
            assertNotEquals("The headline of $file at ${place.name}", english.headline, french.headline)
        }
        assertEquals("Churchill's part has ended", "Cancel", both(blizzard, churchill, "2026-12-06T21:00:00Z").first.msgType)
        assertEquals("York's part has not", "Update" to AlertSeverity.YELLOW, both(blizzard, york, "2026-12-06T21:00:00Z").first.let { it.msgType to it.severity })
        assertEquals("avertissement jaune - blizzard - terminé", both(blizzard, churchill, "2026-12-06T21:00:00Z").first.headline)
    }

    private val infoBlock = Regex("\\s*<info>.*?</info>", RegexOption.DOT_MATCHES_ALL)

    /** The recorded file with its info blocks changed by [change]. */
    private fun reworked(file: String, change: (List<String>) -> List<String>): String {
        val xml = real(file)
        val blocks = infoBlock.findAll(xml).map { it.value }.toList()
        return xml.replace(infoBlock, "").replace("</alert>", change(blocks).joinToString("") + "</alert>")
    }

    @Test
    fun aFileInOneLanguageIsShownInThatOne() {
        val englishOnly = reworked(blizzard) { blocks -> blocks.filter { "en-CA" in it } }
        val frenchOnly = reworked(blizzard) { blocks -> blocks.filter { "fr-CA" in it } }
        val now = "2026-12-06T21:00:00Z"

        for (phone in listOf(Locale.CANADA_FRENCH, Locale.CANADA)) {
            assertEquals("yellow warning - blizzard - in effect", found(phone, york, now, blizzard to englishOnly).single().headline)
            assertEquals("avertissement jaune - blizzard - en vigueur", found(phone, york, now, blizzard to frenchOnly).single().headline)
            // The second block of the file: a reader that keeps only the first one would miss this ending.
            assertEquals("Cancel", found(phone, churchill, now, blizzard to frenchOnly).single().msgType)
        }
    }

    @Test
    fun theFrenchPartsMayComeInAnotherOrder() {
        val swapped = reworked(blizzard) { blocks -> blocks.filter { "en-CA" in it } + blocks.filter { "fr-CA" in it }.reversed() }

        val french = found(Locale.CANADA_FRENCH, york, "2026-12-06T21:00:00Z", blizzard to swapped).single()

        assertEquals("avertissement jaune - blizzard - en vigueur", french.headline)
    }

    @Test
    fun aFrenchPartForOtherAreasIsNotTakenForTheTranslation() {
        // The French part about York is missing: what is left in French is about Churchill, where it is over.
        val halfTranslated = reworked(blizzard) { blocks -> blocks.filterNot { "fr-CA" in it && "York" in it } }

        val french = found(Locale.CANADA_FRENCH, york, "2026-12-06T21:00:00Z", blizzard to halfTranslated).single()

        assertEquals("yellow warning - blizzard - in effect" to "Update", french.headline to french.msgType)
    }

    @Test
    fun aPhoneInAnotherLanguageGetsEnglish() {
        val german = found(Locale.GERMANY, gatineau, "2026-11-27T06:00:00Z", freezingRain to real(freezingRain)).single()

        assertEquals("freezing rain", german.eventNative)
    }

    @Test
    fun aRememberedResultBelongsToOneLanguageAndAnOldEntryIsNotUsed() {
        val verdicts = InMemoryEcccMemoStore()
        val folders = EcccFolderMemo()
        val oldKey = "eccc_memo_CWWG_${edmonton.latitude}_${edmonton.longitude}_$statement"
        verdicts.put(oldKey, EcccMemoEntry(matched = false))
        val datamart = Datamart(mapOf(statement to real(statement)))
        fun headline(language: Locale): String? {
            Locale.setDefault(language)
            return runBlocking {
                alertsOf(provider(datamart, "2026-12-11T11:30:00Z", verdicts, folders).fetchAlertsForLocation(edmonton)).singleOrNull()?.headline
            }
        }

        assertEquals("special weather statement in effect", headline(Locale.CANADA))
        assertEquals("bulletin météorologique spécial en vigueur", headline(Locale.CANADA_FRENCH))
        assertEquals("special weather statement in effect", headline(Locale.CANADA))
        assertEquals("One download serves both languages", 1, datamart.requestedFiles.size)
        assertEquals("The old entry is left to expire", false, verdicts.get(oldKey)?.matched)
        assertEquals(true, verdicts.get("eccc_memo_fr_CWWG_${edmonton.latitude}_${edmonton.longitude}_$statement")?.matched)
    }

    // ---------------------------------------------------------------------
    // A change of the phone's language, through the real worker, cache and notifications
    // ---------------------------------------------------------------------

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val notifications get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun setUpPhoneInEdmonton() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        LocationPreferences(app).apply {
            saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
            saveTabCount(1)
            saveTabLocation(0, edmonton)
        }
    }

    /** The real text with its expiry in 2099: the cache drops expired alerts by the real clock. */
    private fun lasting(file: String): String = real(file).replace("<expires>2026-", "<expires>2099-")

    private fun sync(language: Locale, provider: EcccProvider) {
        Locale.setDefault(language)
        val worker = TestListenableWorkerBuilder.from(app, AlertSyncWorker::class.java).build()
        worker.providerOverride = provider
        runBlocking { worker.doWork() }
    }

    private fun cachedHeadlines() = GlobalAlertCache.readAlertsForLocation(app, edmonton).map { it.headline }

    private fun shownTexts() = notifications.activeNotifications.map { it.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() }

    @Test
    fun afterAChangeOfLanguageTheNextSyncShowsTheNewOneWithoutASound() {
        setUpPhoneInEdmonton()
        val verdicts = InMemoryEcccMemoStore()
        val datamart = Datamart(mapOf(statement to lasting(statement)))
        sync(Locale.CANADA, provider(datamart, "2026-12-11T11:30:00Z", verdicts))
        assertEquals(listOf("special weather statement in effect"), shownTexts())

        sync(Locale.CANADA_FRENCH, provider(datamart, "2026-12-11T11:45:00Z", verdicts))

        assertEquals("Banner", listOf("bulletin météorologique spécial en vigueur"), cachedHeadlines())
        assertEquals("Notification", listOf("bulletin météorologique spécial en vigueur"), shownTexts())
        assertEquals("Sounds", 1, CountingNotificationManager.sounds)
        assertEquals("Log entries", 1, AlertLogRepository.getAllEntries(app).size)

        sync(Locale.CANADA_FRENCH, provider(datamart, "2026-12-11T12:00:00Z", verdicts))
        assertEquals("Posted again without a change", 1, CountingNotificationManager.silent)
    }

    @Test
    fun aNotificationSwipedAwayStaysAwayWhenTheLanguageChanges() {
        setUpPhoneInEdmonton()
        val datamart = Datamart(mapOf(statement to lasting(statement)))
        sync(Locale.CANADA, provider(datamart, "2026-12-11T11:30:00Z"))
        notifications.cancelAll()

        sync(Locale.CANADA_FRENCH, provider(datamart, "2026-12-11T11:45:00Z"))

        assertEquals(emptyList<String>(), shownTexts())
    }

    /** One sync that finds exactly [alert] in Edmonton. */
    private fun syncFinding(alert: UnifiedAlert) {
        val worker = TestListenableWorkerBuilder.from(app, AlertSyncWorker::class.java).build()
        worker.providerOverride = object : AlertProvider {
            override val source: AlertSource get() = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem) = AlertFetchResult.Success(listOf(alert))
        }
        runBlocking { worker.doWork() }
    }

    @Test
    fun aNewLanguageIsSeenInEachOfTheTextsAlone() {
        setUpPhoneInEdmonton()
        val english = found(Locale.CANADA, edmonton, "2026-12-11T11:30:00Z", statement to lasting(statement)).single()
            .copy(instruction = "Take care.")
        val changes = mapOf<String, (UnifiedAlert) -> UnifiedAlert>(
            "event" to { it.copy(eventNative = "météo") },
            "headline" to { it.copy(headline = "bulletin météorologique spécial en vigueur") },
            "description" to { it.copy(description = "De la neige") },
            "instruction" to { it.copy(instruction = "Prenez garde.") },
            "area" to { it.copy(areaDesc = "ville d'Edmonton") }
        )
        for ((text, change) in changes) {
            syncFinding(english)
            CountingNotificationManager.silent = 0
            CountingNotificationManager.sounds = 0

            syncFinding(change(english))

            assertEquals("Posts (silent, with sound) for another $text", 1 to 0, CountingNotificationManager.silent to CountingNotificationManager.sounds)
        }
    }

    // ---------------------------------------------------------------------
    // The first sync after the update from 0.9.0, whose memo has no language in its keys
    // ---------------------------------------------------------------------

    /** What 0.9.0 remembered of [file] in Edmonton. */
    private fun rememberedBy090(file: String, now: String, isTest: Boolean = false): Pair<String, EcccMemoEntry> {
        val alert = found(Locale.CANADA, edmonton, now, file to lasting(file)).single()
        return "eccc_memo_CWWG_${edmonton.latitude}_${edmonton.longitude}_$file" to EcccMemoEntry(matched = true, alert = alert.copy(isTest = isTest))
    }

    /** The headlines after the update, when both files are filed and the folder with the ending answers 500. */
    private fun shownAfterTheUpdate(vararg memo: Pair<String, EcccMemoEntry>): List<String> {
        setUpPhoneInEdmonton()
        val verdicts = InMemoryEcccMemoStore().apply { memo.forEach { (key, entry) -> put(key, entry) } }
        val files = mapOf(statement to lasting(statement), statementEnded to lasting(statementEnded))
        sync(Locale.CANADA, provider(Datamart(files, failing = setOf("12")), "2026-12-11T12:45:00Z", verdicts))
        return shownTexts()
    }

    @Test
    fun anEndingThat090KnewStillCountsWhenItsFolderFailsAfterTheUpdate() {
        val memo = arrayOf(rememberedBy090(statement, "2026-12-11T11:30:00Z"), rememberedBy090(statementEnded, "2026-12-11T12:30:00Z"))

        assertEquals(emptyList<String>(), shownAfterTheUpdate(*memo))
        assertEquals("Sounds", 0, CountingNotificationManager.sounds)
    }

    @Test
    fun aTestThat090RememberedEndsNothing() {
        val memo = rememberedBy090(statementEnded, "2026-12-11T12:30:00Z", isTest = true)

        assertEquals(listOf("special weather statement in effect"), shownAfterTheUpdate(memo))
    }

    @Test
    fun anEndedWarningStaysAwayWhenTheLanguageChangesAndItsEndCannotBeRead() {
        setUpPhoneInEdmonton()
        val verdicts = InMemoryEcccMemoStore()
        val files = mapOf(statement to lasting(statement), statementEnded to lasting(statementEnded))
        sync(Locale.CANADA, provider(Datamart(mapOf(statement to files.getValue(statement))), "2026-12-11T11:30:00Z", verdicts))
        sync(Locale.CANADA, provider(Datamart(files), "2026-12-11T12:30:00Z", verdicts))
        assertEquals("Ended", emptyList<String>(), shownTexts())

        sync(Locale.CANADA_FRENCH, provider(Datamart(files, failing = setOf("12")), "2026-12-11T12:45:00Z", verdicts))

        assertEquals(emptyList<String>(), shownTexts())
        assertEquals("Sounds", 1, CountingNotificationManager.sounds)
    }

    // ---------------------------------------------------------------------
    // The status of a message (audit L2)
    // ---------------------------------------------------------------------

    private fun idsWithStatus(element: String): Int {
        val xml = real(statement)
        val changed = xml.replace(Regex("<status>Actual</status>"), element)
        assertTrue("No status in the file", "<status>Actual</status>" in xml)
        return found(Locale.CANADA, edmonton, "2026-12-11T11:30:00Z", statement to changed).size
    }

    @Test
    fun onlyAnActualMessageIsShownAndAMissingStatusCountsAsActual() {
        for (status in listOf("Test", "Exercise", "System", "Draft", "test", "Unheard-of")) {
            assertEquals("Status $status", 0, idsWithStatus("<status>$status</status>"))
        }
        for (element in listOf("<status>Actual</status>", "<status>ACTUAL</status>", "<status> Actual </status>", "<status></status>", "<status/>", "")) {
            assertEquals("Element '$element'", 1, idsWithStatus(element))
        }
    }

    @Test
    fun aTestThatEndsARealWarningDoesNotEndIt() {
        val end = real(statementEnded).replace("<status>Actual</status>", "<status>Test</status>")

        val alerts = found(Locale.CANADA, edmonton, "2026-12-11T12:30:00Z", statement to real(statement), statementEnded to end)

        assertEquals(listOf("special weather statement in effect"), alerts.map { it.headline })
    }
}
