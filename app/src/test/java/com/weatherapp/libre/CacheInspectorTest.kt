package com.weatherapp.libre

import android.content.ContextWrapper
import android.content.SharedPreferences
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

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
        fakePrefs.edit().putString("alert_long_key", dummyLongValue).commit()

        val fakeContext = object : ContextWrapper(null) {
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
        val dummyEntry = entries.firstOrNull { it.key == "alert_long_key" }

        assertTrue("Dummy long entry must be present in inspector results", dummyEntry != null)
        assertEquals(60, dummyEntry!!.snippet.length)
        assertEquals("X".repeat(60), dummyEntry.snippet)
        assertEquals(100L, dummyEntry.sizeBytes)
    }

    @Test
    fun testCacheInspectorReadFullContent() {
        val fakePrefs = TestSharedPreferences()
        val dummyLongValue = "{" + "\"test\":".repeat(10) + "\"full_content_payload\"}"
        fakePrefs.edit().putString("alert_full_key", dummyLongValue).commit()

        val tempDir = File(System.getProperty("java.io.tmpdir"), "test_cache_dir_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        val testFile = File(tempDir, "cached_file.json")
        testFile.writeText("{\"file_key\":\"file_payload_content\"}")

        val fakeContext = object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
                return fakePrefs
            }

            override fun getCacheDir(): File {
                return tempDir
            }
        }

        val entries = CacheInspector.inspectAll(fakeContext)
        val prefEntry = entries.first { it.key == "alert_full_key" }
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
    private class PerFileContext(private val cache: File) : ContextWrapper(null) {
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

        val entry = CacheEntry(source = "Prefs", key = key, snippet = "snippet only", sizeBytes = 0L)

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

        CacheInspector.clearWeatherCache(context, LocationPreferences(context), syncAlerts = {})

        assertEquals(
            "Only the forecast cache may leave weather_location_prefs",
            mapOf("app_alert_consent_state" to LocationPreferences.ALERT_CONSENT_OPT_IN, "app_location_tab_count" to 3),
            locationPrefs.all
        )
        assertFalse("Cached alerts must be gone", context.getSharedPreferences("global_alert_cache_prefs", 0).contains(alertKey))
        assertEquals(emptyList<UnifiedAlert>(), GlobalAlertCache.readAlertsForLocation(context, alertLocation))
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
        CacheInspector.clearWeatherCache(context, if (passPreferences) LocationPreferences(context) else null) { syncContext ->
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
