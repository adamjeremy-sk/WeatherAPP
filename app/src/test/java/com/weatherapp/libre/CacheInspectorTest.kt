package com.weatherapp.libre

import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.gson.Gson
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.workers.KnownAlert
import com.weatherapp.libre.alerts.workers.KnownAlerts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class CacheInspectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestSharedPreferences : SharedPreferences {
        val map = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(map)

        override fun getString(key: String, defValue: String?): String? = (map[key] as? String) ?: defValue

        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
            @Suppress("UNCHECKED_CAST")
            return (map[key] as? MutableSet<String>) ?: defValues
        }

        override fun getInt(key: String, defValue: Int): Int = (map[key] as? Int) ?: defValue

        override fun getLong(key: String, defValue: Long): Long = (map[key] as? Long) ?: defValue

        override fun getFloat(key: String, defValue: Float): Float = (map[key] as? Float) ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue

        override fun contains(key: String): Boolean = map.containsKey(key)

        override fun edit(): SharedPreferences.Editor = Editor()

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        inner class Editor : SharedPreferences.Editor {
            private val pendingPuts = mutableMapOf<String, Any?>()
            private val pendingRemoves = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor {
                pendingPuts[key] = value
                return this
            }

            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor {
                pendingPuts[key] = values
                return this
            }

            override fun putInt(key: String, value: Int): SharedPreferences.Editor {
                pendingPuts[key] = value
                return this
            }

            override fun putLong(key: String, value: Long): SharedPreferences.Editor {
                pendingPuts[key] = value
                return this
            }

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor {
                pendingPuts[key] = value
                return this
            }

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor {
                pendingPuts[key] = value
                return this
            }

            override fun remove(key: String): SharedPreferences.Editor {
                pendingRemoves.add(key)
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clearAll = true
                return this
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) {
                    map.clear()
                }
                for (key in pendingRemoves) {
                    map.remove(key)
                }
                map.putAll(pendingPuts)
            }
        }
    }

    @Test
    fun testCacheInspectorReturnsSnippets() {
        val fakePrefs = TestSharedPreferences()
        val dummyLongValue = "X".repeat(100) // 100 characters long
        fakePrefs.edit().putString("global_alerts_loc_1.0000_1.0000", dummyLongValue).commit()

        val fakeContext = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
                return fakePrefs
            }

            override fun getCacheDir(): File {
                val tempDir = File(System.getProperty("java.io.tmpdir"), "test_cache_dir_${System.currentTimeMillis()}")
                tempDir.mkdirs()
                return tempDir
            }
        }

        val entries = CacheInspector.inspectAll(fakeContext)
        val dummyEntry = entries.firstOrNull { it.key == "global_alerts_loc_1.0000_1.0000" }

        assertTrue("Dummy long entry must be present in inspector results", dummyEntry != null)
        assertEquals(60, dummyEntry!!.snippet.length)
        assertEquals("X".repeat(60), dummyEntry.snippet)
        assertEquals(100L, dummyEntry.sizeBytes)
    }

    @Test
    fun testCacheInspectorReadFullContent() {
        val fakePrefs = TestSharedPreferences()
        val dummyLongValue = "{" + "\"test\":".repeat(10) + "\"full_content_payload\"}"
        fakePrefs.edit().putString("global_alerts_loc_1.0000_1.0000", dummyLongValue).commit()

        val tempDir = File(System.getProperty("java.io.tmpdir"), "test_cache_dir_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        val testFile = File(tempDir, "cached_file.json")
        testFile.writeText("{\"file_key\":\"file_payload_content\"}")

        val fakeContext = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
                return fakePrefs
            }

            override fun getCacheDir(): File {
                return tempDir
            }
        }

        val entries = CacheInspector.inspectAll(fakeContext)
        val prefEntry = entries.first { it.key == "global_alerts_loc_1.0000_1.0000" }
        val fileEntry = entries.first { it.key == "cached_file.json" }

        val fullPrefContent = CacheInspector.readFullContent(fakeContext, prefEntry)
        val fullFileContent = CacheInspector.readFullContent(fakeContext, fileEntry)

        assertEquals(dummyLongValue, fullPrefContent)
        assertEquals("{\"file_key\":\"file_payload_content\"}", fullFileContent)
    }

    @Test
    fun testWeatherModelMetadataStamping() {
        val response = WeatherResponse(
            latitude = 45.4215,
            longitude = -75.6972,
            elevation = 70.0,
            timezone = "America/Toronto",
            current = null,
            daily = null
        )

        val beforeStamp = System.currentTimeMillis()
        response.fetchedAtEpochMillis = beforeStamp
        response.sourceModelName = ForecastModel.GEM.idKey

        assertTrue("fetchedAtEpochMillis must be stamped with current time", response.fetchedAtEpochMillis >= beforeStamp)
        assertEquals("GEM", response.sourceModelName)
    }

    /** Keeps one prefs map per file name, as Android does, so that a wrong file name is visible. */
    private class PerFileContext(private val cache: File) : ContextWrapper(RuntimeEnvironment.getApplication()) {
        private val prefsByName = mutableMapOf<String?, TestSharedPreferences>()

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            return prefsByName.getOrPut(name) { TestSharedPreferences() }
        }

        override fun getCacheDir(): File = cache
    }

    private val alertLocation = LocationItem(
        id = 100L,
        name = "Winnipeg",
        admin1 = "MB",
        country = "Canada",
        latitude = 49.8951,
        longitude = -97.1384
    )

    /** Stores one alert the way the app does, checks which file it went to, and returns its key. */
    private fun storeAlert(context: PerFileContext): String {
        val alert = UnifiedAlert(
            id = "alert-001",
            source = AlertSource.ECCC,
            locationLat = alertLocation.latitude,
            locationLon = alertLocation.longitude,
            severity = AlertSeverity.YELLOW,
            eventNative = "Special Weather Statement",
            headline = "Special Statement",
            description = "Cached alert payload",
            instruction = null,
            onset = null,
            expires = null,
            areaDesc = "Winnipeg"
        )
        GlobalAlertCache.writeAlertsForLocation(context, alertLocation, listOf(alert))
        val key = GlobalAlertCache.cacheKey(alertLocation)
        assertTrue("The app must store alerts in global_alert_cache_prefs", context.getSharedPreferences("global_alert_cache_prefs", 0).contains(key))
        return key
    }

    @Test
    fun inspectAllListsAlertsFromTheRealAlertCache() {
        val context = PerFileContext(tempFolder.newFolder("cache"))
        val key = storeAlert(context)

        val keys = CacheInspector.inspectAll(context).map { it.key }

        assertTrue("Cached alert $key must be listed, got $keys", keys.contains(key))
    }

    @Test
    fun readFullContentReturnsTheWholeCachedAlert() {
        val context = PerFileContext(tempFolder.newFolder("cache"))
        val key = storeAlert(context)
        val stored = context.getSharedPreferences("global_alert_cache_prefs", 0).getString(key, null)

        val entry = InspectedCacheEntry(source = "Prefs", key = key, snippet = "snippet only", sizeBytes = 0L)

        assertEquals(stored, CacheInspector.readFullContent(context, entry))
    }

    @Test
    fun clearWeatherCacheRemovesForecastsAndAlertsButKeepsSettings() {
        val context = PerFileContext(tempFolder.newFolder("cache"))
        val locationPrefs = context.getSharedPreferences("weather_location_prefs", 0)
        locationPrefs.edit()
            .putInt("app_alert_consent_state", LocationPreferences.ALERT_CONSENT_OPT_IN)
            .putInt("app_location_tab_count", 3)
            .putString("disk_cache_json_key", "{}")
            .putLong("disk_cache_time_key", 1L)
            .commit()
        val alertKey = storeAlert(context)

        CacheInspector.clearWeatherCache(context, LocationPreferences(context), syncAlerts = { _, _ -> })

        assertEquals(
            "Only the forecast cache may leave weather_location_prefs",
            mapOf("app_alert_consent_state" to LocationPreferences.ALERT_CONSENT_OPT_IN, "app_location_tab_count" to 3),
            locationPrefs.all
        )
        assertFalse("Cached alerts must be gone", context.getSharedPreferences("global_alert_cache_prefs", 0).contains(alertKey))
        assertEquals(emptyList<UnifiedAlert>(), GlobalAlertCache.readAlertsForLocation(context, alertLocation))
    }

    @Test
    fun aStoredForecastIsListedAndShownAsBefore() {
        val context = PerFileContext(tempFolder.newFolder("cache"))
        val json = "{\"unit\":\"°C\",\"values\":[" + (1..50).joinToString(",") + "]}"
        ForecastCacheStore(context).save("key", json, 1_766_000_000_000L)
        ForecastCacheStore(context).save("untimed", "{}", 0L)

        val entries = CacheInspector.inspectAll(context)

        // Two rows per forecast, as when it was two entries of the settings file; no row for the folder of the files.
        assertEquals(
            listOf(
                InspectedCacheEntry("File", "disk_cache_json_key", json.take(60), json.length.toLong()),
                InspectedCacheEntry("File", "disk_cache_time_key", "1766000000000", 13L),
                InspectedCacheEntry("File", "disk_cache_json_untimed", "{}", 2L)
            ),
            entries
        )
        assertEquals(listOf(json, "1766000000000", "{}"), entries.map { CacheInspector.readFullContent(context, it) })
    }

    @Test
    fun aFileThatHoldsNothingSaysItsSize() {
        val context = PerFileContext(tempFolder.newFolder("cache"))
        File(context.cacheDir, "empty").createNewFile()
        File(context.cacheDir, "folder").mkdir()
        assertEquals(setOf("empty", "folder"), CacheInspector.inspectAll(context).map { it.key }.toSet())
        assertEquals("File size: 0 bytes", CacheInspector.inspectAll(context).single { it.key == "empty" }.snippet)
    }

    @Test
    fun clearWeatherCacheRemovesTheStoredForecasts() {
        val context = PerFileContext(tempFolder.newFolder("cache"))
        ForecastCacheStore(context).save("key", "{}", 1L)
        assertEquals("{}", ForecastCacheStore(context).json("key"))

        CacheInspector.clearWeatherCache(context, LocationPreferences(context), syncAlerts = { _, _ -> })

        assertEquals(emptyList<InspectedCacheEntry>(), CacheInspector.inspectAll(context))
        ForecastCacheStore(context).save("key", "later", 2L)
        assertEquals("The next forecast is stored again", "later", ForecastCacheStore(context).json("key"))
    }

    /** Clears a filled cache and returns one entry per alert sync it started: the keys still cached at that moment. */
    private fun syncsStartedByClearing(consent: Int?, passPreferences: Boolean = true): List<List<String>> {
        val context = PerFileContext(tempFolder.newFolder("cache"))
        File(context.cacheDir, "cached_file.json").writeText("{}")
        val editor = context.getSharedPreferences("weather_location_prefs", 0).edit().putString("disk_cache_json_key", "{}")
        if (consent != null) editor.putInt("app_alert_consent_state", consent)
        editor.commit()
        storeAlert(context)
        assertEquals("The cache must hold a file, an alert and a forecast", 3, CacheInspector.inspectAll(context).size)

        val cachedAtSync = mutableListOf<List<String>>()
        CacheInspector.clearWeatherCache(context, if (passPreferences) LocationPreferences(context) else null) { syncContext, _ ->
            cachedAtSync.add(CacheInspector.inspectAll(syncContext).map { it.key })
        }
        return cachedAtSync
    }

    @Test
    fun clearingStartsOneAlertSyncAfterTheCacheIsEmptyWhenOptedIn() {
        assertEquals(listOf(emptyList<String>()), syncsStartedByClearing(LocationPreferences.ALERT_CONSENT_OPT_IN))
    }

    @Test
    fun clearingStartsNoAlertSyncWhenOptedOut() {
        assertEquals(emptyList<List<String>>(), syncsStartedByClearing(LocationPreferences.ALERT_CONSENT_OPT_OUT))
    }

    @Test
    fun clearingStartsNoAlertSyncWhenConsentIsUnset() {
        assertEquals(emptyList<List<String>>(), syncsStartedByClearing(consent = null))
    }

    @Test
    fun clearingStartsNoAlertSyncWithoutPreferences() {
        val syncs = syncsStartedByClearing(LocationPreferences.ALERT_CONSENT_OPT_IN, passPreferences = false)
        assertEquals(emptyList<List<String>>(), syncs)
    }
}

/** Clearing the cache while a warning is active (N-8): needs real notifications, so it runs with Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CacheInspectorActiveWarningTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager

    private val winnipeg = LocationItem(
        id = 100L,
        name = "Winnipeg",
        admin1 = "MB",
        country = "Canada",
        latitude = 49.8951,
        longitude = -97.1384
    )

    /** An Update shown under the chain key of its original message. */
    private val warning = UnifiedAlert(
        id = "warning-update",
        source = AlertSource.ECCC,
        locationLat = winnipeg.latitude,
        locationLon = winnipeg.longitude,
        severity = AlertSeverity.ORANGE,
        eventNative = "Blizzard Warning",
        headline = "Blizzard Warning",
        description = null,
        instruction = null,
        onset = null,
        expires = "2099-01-01T00:00:00Z",
        areaDesc = "Winnipeg",
        msgType = "Update",
        references = listOf("warning-earlier"),
        chainKey = "warning-original"
    )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        LocationPreferences(context).saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        GlobalAlertCache.writeAlertsForLocation(context, winnipeg, listOf(warning))
        AlertNotificationHelper.postUnifiedAlertNotification(context, warning, winnipeg)
        assertEquals(
            "Sanity: the warning is shown under its chain key",
            listOf(AlertNotificationHelper.notificationIdFor("warning-original", winnipeg)),
            notificationManager.activeNotifications.map { it.id }
        )
    }

    private fun alertCache() = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)

    /** The expiry of [warning], 2099-01-01T00:00:00Z: 47,117 days after 1970-01-01, in seconds. */
    private val expiry = 4_070_908_800L

    /** What the sync must know of [warning]: at its place, its id, chain key and reference, each at its severity. */
    private val knownWarning = mapOf(
        GlobalAlertCache.cacheKey(winnipeg) to mapOf(
            "warning-update" to KnownAlert(AlertSeverity.ORANGE, expiry),
            "warning-original" to KnownAlert(AlertSeverity.ORANGE, expiry),
            "warning-earlier" to KnownAlert(AlertSeverity.ORANGE, expiry)
        )
    )

    /** Stores [alerts] as they are, without the merging and the expiry check of the app's own write. */
    private fun storeRaw(location: LocationItem, vararg alerts: UnifiedAlert) {
        val json = Gson().toJson(GlobalAlertCache.CacheEntry(alerts.toList()))
        alertCache().edit().putString(GlobalAlertCache.cacheKey(location), json).commit()
    }

    /** Clears the cache and returns the known alerts given to each sync it started. */
    private fun clearAndRecordSyncs(): List<Map<String, Map<String, KnownAlert>>> {
        val syncs = mutableListOf<Map<String, Map<String, KnownAlert>>>()
        CacheInspector.clearWeatherCache(context, LocationPreferences(context)) { _, known -> syncs.add(known) }
        return syncs
    }

    @Test
    fun clearingCancelsTheNotificationAndHandsTheKnownIdsToTheSync() {
        val syncs = clearAndRecordSyncs()

        assertEquals("The notification of the cleared alert must be gone", 0, notificationManager.activeNotifications.size)
        assertEquals(listOf(knownWarning), syncs)
        assertTrue("The alert cache must be empty", alertCache().all.isEmpty())
    }

    @Test
    fun anAlertKnownAtTwoSeveritiesIsHandedOnAtTheHigherOne() {
        // Both alerts of a place refer to "shared": the higher severity counts, but only within that place.
        val brandon = winnipeg.copy(id = 101L, name = "Brandon", latitude = 49.8485, longitude = -99.9501)
        fun referring(id: String, severity: AlertSeverity) =
            warning.copy(id = id, severity = severity, references = listOf("shared"), chainKey = null)
        storeRaw(winnipeg, referring("p", AlertSeverity.RED), referring("q", AlertSeverity.YELLOW))
        storeRaw(brandon, referring("p", AlertSeverity.INFO), referring("q", AlertSeverity.YELLOW))

        val expected = mapOf(
            GlobalAlertCache.cacheKey(winnipeg) to
                mapOf("p" to AlertSeverity.RED, "q" to AlertSeverity.YELLOW, "shared" to AlertSeverity.RED),
            GlobalAlertCache.cacheKey(brandon) to
                mapOf("p" to AlertSeverity.INFO, "q" to AlertSeverity.YELLOW, "shared" to AlertSeverity.YELLOW)
        ).mapValues { (_, alerts) -> alerts.mapValues { KnownAlert(it.value, expiry) } }
        assertEquals(listOf(expected), clearAndRecordSyncs())
    }

    @Test
    fun anAlertIsHandedOnWithTheLatestExpiryOfItsHighestSeverity() {
        fun referring(id: String, severity: AlertSeverity, expires: String?, shared: String) =
            warning.copy(id = id, severity = severity, expires = expires, references = listOf(shared), chainKey = null)
        storeRaw(
            winnipeg,
            referring("a", AlertSeverity.RED, "2098-12-31T23:59:59Z", "s1"),
            referring("b", AlertSeverity.RED, "2099-01-01T02:00:00+02:00", "s1"),
            referring("c", AlertSeverity.YELLOW, null, "s1"),
            referring("d", AlertSeverity.RED, "2099-01-01T00:00:00Z", "s2"),
            referring("e", AlertSeverity.RED, "not a time", "s2")
        )

        val known = clearAndRecordSyncs().single().getValue(GlobalAlertCache.cacheKey(winnipeg))

        assertEquals("The later of two, the lower severity left out", KnownAlert(AlertSeverity.RED, expiry), known["s1"])
        assertEquals("No readable expiry counts as the latest", KnownAlert(AlertSeverity.RED, null), known["s2"])
    }

    @Test
    fun anExpiredAlertLosesItsNotificationButIsNotHandedOnAsKnown() {
        // The notification of setUp stands for one that is still on the phone when its alert has expired.
        storeRaw(winnipeg, warning.copy(expires = "2020-01-01T00:00:00Z"))

        val syncs = clearAndRecordSyncs()

        assertEquals("The notification must be gone", 0, notificationManager.activeNotifications.size)
        assertEquals(listOf(emptyMap<String, Map<String, KnownAlert>>()), syncs)
    }

    @Test
    fun withoutAnOwnSyncTheClearHandsTheKnownAlertsToTheImmediateSync() {
        // Every worker is replaced by one that records its input and does nothing.
        val inputs = mutableListOf<Data>()
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters
            ): ListenableWorker {
                inputs.add(workerParameters.inputData)
                return object : Worker(appContext, workerParameters) {
                    override fun doWork(): Result = Result.success()
                }
            }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setWorkerFactory(factory).build())

        CacheInspector.clearWeatherCache(context, LocationPreferences(context))

        val request = WorkManager.getInstance(context).getWorkInfosForUniqueWork("GlobalAlertImmediateSyncWork").get().single()
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(request.id)
        assertEquals(
            listOf(
                "PLACE:${GlobalAlertCache.cacheKey(winnipeg)}",
                "ORANGE:$expiry:warning-update",
                "ORANGE:$expiry:warning-original",
                "ORANGE:$expiry:warning-earlier"
            ),
            inputs.single().getStringArray(KnownAlerts.KEY)!!.toList()
        )
    }

    @Test
    fun aCorruptEntryDoesNotStopTheClear() {
        alertCache().edit()
            .putString("global_alerts_loc_0.0000_0.0000", "{not json")
            .putInt("global_alerts_loc_1.0000_1.0000", 7)
            .commit()

        val syncs = clearAndRecordSyncs()

        assertTrue("The alert cache must be empty", alertCache().all.isEmpty())
        assertEquals("The readable entry's notification must be gone", 0, notificationManager.activeNotifications.size)
        assertEquals(listOf(knownWarning), syncs)
    }
}
