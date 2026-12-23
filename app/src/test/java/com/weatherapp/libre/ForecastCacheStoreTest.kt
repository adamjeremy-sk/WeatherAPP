// Tests that forecasts are kept as files, and that moving the old ones out of the settings file changes no setting.
package com.weatherapp.libre

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.google.gson.Gson
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/**
 * Uses Robolectric's real SharedPreferences, which writes the XML file as a phone does.
 * The old key names are written as literal strings on purpose: they are what is stored on the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ForecastCacheStoreTest {

    private lateinit var context: Context
    private lateinit var raw: SharedPreferences

    private val torontoKey = "cache_v2_43.6532_-79.3832_gem_global"

    private val ottawa = LocationItem(
        id = 42, name = "Ottawa", admin1 = "Ontario", country = "Canada", countryCode = "CA",
        latitude = 45.4215, longitude = -75.6972, elevationMeters = 70.0
    )
    private val calgary = LocationItem(
        id = 7, name = "Calgary", admin1 = "Alberta", country = "Canada", countryCode = "CA",
        latitude = 51.0447, longitude = -114.0719, elevationMeters = 1045.0
    )

    /** The cap of `LocationPreferences.MAX_CACHE_ENTRIES` before this store existed (dfcc482). */
    private val cap = 50

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        raw = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
        raw.edit().clear().commit()
    }

    /** A new store reads what is on disk, as after a restart of the app. */
    private fun store(context: Context = this.context) = ForecastCacheStore(context)

    private fun folder() = File(context.cacheDir, "forecasts")

    private fun putOld(cacheKey: String, json: String? = "{\"of\":\"$cacheKey\"}", time: Long? = 1L) {
        raw.edit().apply {
            if (json != null) putString("disk_cache_json_$cacheKey", json)
            if (time != null) putLong("disk_cache_time_$cacheKey", time)
        }.commit()
    }

    private fun isOldKey(key: String) =
        listOf("disk_cache_json_", "disk_cache_time_", "web_page_html_", "web_page_time_").any { key.startsWith(it) }

    /** Places and settings as the app saves them, one value of every type, and keys that only look like the old ones. */
    private fun saveSettings() {
        LocationPreferences(context).apply {
            saveTabLocation(0, ottawa)
            saveTabLocation(1, calgary)
            saveLastUsedLocation(ottawa)
            saveFixedDefaultLocation(calgary)
            saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
            saveThemeMode(2)
            saveUnitSystem(UnitSystem.US_CUSTOMARY)
        }
        raw.edit()
            .putInt("app_location_tab_count", 2)
            .putString("test_string", "é < & > \" ' \uD83C\uDF11\n second line")
            .putString("test_empty", "")
            .putStringSet("test_set", setOf("a", "b & c", ""))
            .putFloat("test_float", 45.4215f)
            .putLong("test_bits", (-75.6972).toRawBits())
            .putBoolean("test_boolean", false)
            .putString("disk_cache", "kept").putString("disk_cache_other", "kept").putString("my_disk_cache_json_x", "kept")
            .putString("web_page_", "kept").putString("web_other", "kept").putString("Disk_cache_json_x", "kept")
            .putBoolean("app_page_cache_cleared_v1", true)
            .commit()
    }

    /** The lines of the settings file on disk, sorted: Android writes the entries in no fixed order. */
    private fun settingsFileLines(): List<String> {
        raw.edit().commit() // waits for the writes of earlier apply() calls
        return File(context.dataDir, "shared_prefs/weather_location_prefs.xml").readLines().sorted()
    }

    /** Runs [action] and checks that exactly the old keys left the settings, in memory and in the file. */
    private fun assertOnlyOldKeysLeaveDuring(action: () -> Unit) {
        val expected = raw.all.filterKeys { !isOldKey(it) }
        val expectedLines = settingsFileLines().filterNot { line -> isOldKey(line.substringAfter("name=\"", "").substringBefore('"')) }
        assertTrue("The test needs settings to compare", expected.size > 30)

        action()

        assertEquals(expected, raw.all)
        assertEquals(expectedLines, settingsFileLines())
    }

    // Files

    @Test
    fun everyKeyKeepsItsOwnJsonAndTime() {
        val keys = listOf(
            torontoKey, "", ".", "..", "../../escape", "a/b\\c", "a", "A", "nul\u0000:*?\"<>|", "é\uD83C\uDF11", "line\nbreak",
            "x".repeat(70_000), "x".repeat(70_001)
        )
        keys.forEachIndexed { i, key -> store().save(key, "{\"n\":$i,\"unit\":\"°C \uD83C\uDF11\"}", 1_000L + i) }

        keys.forEachIndexed { i, key ->
            assertEquals("{\"n\":$i,\"unit\":\"°C \uD83C\uDF11\"}", store().json(key))
            assertEquals(1_000L + i, store().timeMillis(key))
        }
        assertEquals(keys.toSet(), store().forecasts().map { it.cacheKey }.toSet())
        val files = folder().listFiles()!!.toList()
        assertEquals("One file per key, all in the folder", keys.size, files.size)
        assertTrue("File names must be short and plain: $files", files.all { Regex("[a-z0-9.]{1,100}").matches(it.name) })
    }

    @Test
    fun anUnknownKeyHasNoForecast() {
        assertNull(store().json(torontoKey))
        assertEquals(0L, store().timeMillis(torontoKey))
        assertEquals(0, store().forecasts().size)
    }

    @Test
    fun savingAgainReplacesJsonAndTimeTogether() {
        store().save(torontoKey, "a long first forecast", 1L)
        store().save(torontoKey, "second", 2L)

        val only = store().forecasts().single()
        assertEquals(listOf(torontoKey, "second", 2L), listOf(only.cacheKey, only.json, only.timeMillis))
        assertEquals("second", store().json(torontoKey))
        assertEquals(2L, store().timeMillis(torontoKey))
    }

    @Test
    fun theOldestForecastsGoWhenThereAreMoreThanTheCap() {
        val store = store()
        // 7 and 53 have no common divisor, so this saves the times 1..53 once each, not in order.
        val times = (1..53).map { (it * 7L) % 53 + 1 }
        for (time in times) store.save("k$time", "json$time", time)

        val kept = store().forecasts().associate { it.cacheKey to it.timeMillis }
        assertEquals((4L..53L).associateBy { "k$it" }, kept)
        assertEquals(cap, folder().listFiles()!!.size)
    }

    @Test
    fun aCutOffOrDamagedFileReadsAsNoCache() {
        store().save(torontoKey, "{\"temperature\":20.5}", 1_000L)
        val file = store().fileFor(torontoKey)!!
        val whole = file.readBytes()
        assertTrue(whole.isNotEmpty())
        val damaged = whole.indices.map { whole.copyOf(it) } +
            listOf(whole + 0, ByteArray(whole.size), ByteArray(whole.size) { -1 }, "not a forecast at all, but some text".toByteArray())

        for (bytes in damaged) {
            file.writeBytes(bytes)
            assertNull("${bytes.size} of ${whole.size} bytes", store().json(torontoKey))
            assertEquals("${bytes.size} of ${whole.size} bytes", 0L, store().timeMillis(torontoKey))
            assertEquals(0, store().forecasts().size)
        }

        store().save(torontoKey, "again", 2L)
        assertEquals("again", store().json(torontoKey))
    }

    @Test
    fun damagedFilesGoBeforeAnyForecast() {
        val store = store()
        for (i in 1..cap) store.save("k$i", "json", i.toLong())
        store.fileFor("k50")!!.writeText("damaged")

        store.save("new", "json", 100L)

        assertEquals((1..49).map { "k$it" }.toSet() + "new", store().forecasts().map { it.cacheKey }.toSet())
    }

    @Test
    fun aLeftoverOfAnInterruptedWriteIsIgnoredAndRemoved() {
        store().save(torontoKey, "whole", 1L)
        val leftover = File(store().fileFor("other")!!.path + ".tmp").apply { writeText("half a fore") }

        assertEquals(listOf(torontoKey), store().forecasts().map { it.cacheKey })
        assertNull(store().json("other"))

        store().save(torontoKey, "newer", 2L)
        assertFalse(leftover.exists())
        assertEquals("newer", store().json(torontoKey))
    }

    @Test
    fun nothingIsThrownWithoutAUsableCacheFolder() {
        val broken = object : ContextWrapper(context) {
            override fun getCacheDir(): File = throw IllegalStateException("no storage")
        }
        folder().writeText("a file where the folder should be")

        for (store in listOf(store(broken), store())) {
            store.save(torontoKey, "json", 1L)
            assertNull(store.json(torontoKey))
            assertEquals(0L, store.timeMillis(torontoKey))
            assertEquals(0, store.forecasts().size)
            store.clear()
        }
        // clear() removed the file that was in the way
        store().save(torontoKey, "json", 1L)
        assertEquals("json", store().json(torontoKey))
    }

    @Test
    fun clearRemovesFilesAndOldEntriesAndNoSetting() {
        saveSettings()
        store().save("stored", "json", 1L)
        putOld(torontoKey)
        // As before this store existed, clearing takes everything that starts with "disk_cache_".
        raw.edit().remove("disk_cache_other").commit()

        assertOnlyOldKeysLeaveDuring { store().clear() }

        assertEquals(0, store().forecasts().size)
        assertEquals(0, folder().listFiles().orEmpty().size)
    }

    // Moving the old entries out of the settings file

    @Test
    fun oldForecastsMoveToFilesAndNoSettingChanges() {
        saveSettings()
        putOld(torontoKey, "{\"temperature\":20.5}", 1_000L)
        putOld("b", "{\"unit\":\"°C\"}", 2_000L)
        raw.edit().putString("web_page_html_about.html", "<html></html>").putLong("web_page_time_about.html", 5L).commit()

        assertOnlyOldKeysLeaveDuring { assertEquals("{\"temperature\":20.5}", store().json(torontoKey)) }

        assertEquals(1_000L, store().timeMillis(torontoKey))
        assertEquals("{\"unit\":\"°C\"}", store().json("b"))
        assertEquals(2_000L, store().timeMillis("b"))
        val after = LocationPreferences(context)
        assertEquals(listOf(ottawa, calgary), listOf(after.getTabLocation(0), after.getTabLocation(1)))
        assertEquals(ottawa, after.getLastUsedLocation())
        assertEquals(calgary, after.getFixedDefaultLocation())
        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_IN, after.getAlertConsentState())
    }

    @Test
    fun everyFirstUseOfTheStoreMovesTheOldForecasts() {
        val uses = mapOf<String, (ForecastCacheStore) -> Unit>(
            "json" to { it.json("x") },
            "time" to { it.timeMillis("x") },
            "list" to { it.forecasts() },
            "save" to { it.save("x", "json", 9L) }
        )
        for ((name, use) in uses) {
            putOld(name)
            use(store())
            assertFalse(name, raw.all.keys.any(::isOldKey))
            assertEquals(name, "{\"of\":\"$name\"}", store().json(name))
        }
    }

    @Test
    fun aSecondRunDoesNothing() {
        saveSettings()
        putOld(torontoKey)
        store().json(torontoKey)
        val file = store().fileFor(torontoKey)!!
        val bytes = file.readBytes()
        assertTrue(file.setLastModified(1_000_000_000_000L))
        val settings = raw.all

        store().json(torontoKey)
        store().forecasts()

        assertArrayEquals(bytes, file.readBytes())
        assertEquals("The file must not be written again", 1_000_000_000_000L, file.lastModified())
        assertEquals(settings, raw.all)
    }

    @Test
    fun aForecastAlreadyInAFileIsNotReplacedByAnOldEntry() {
        store().save(torontoKey, "in the file", 5L)
        putOld(torontoKey, "in the settings", 1L)

        assertEquals("in the file", store().json(torontoKey))
        assertEquals(5L, store().timeMillis(torontoKey))
        assertFalse(raw.all.keys.any(::isOldKey))
    }

    @Test
    fun aFileThatCannotBeWrittenLosesOnlyThatForecast() {
        saveSettings()
        for (key in listOf("a", torontoKey, "c")) putOld(key)
        // A folder that is not empty cannot be replaced by a file.
        File(store().fileFor(torontoKey)!!, "in the way").mkdirs()
        ShadowLog.clear()

        assertOnlyOldKeysLeaveDuring { store().forecasts() }

        assertEquals(setOf("a", "c"), store().forecasts().map { it.cacheKey }.toSet())
        assertNull(store().json(torontoKey))
        val lines = ShadowLog.getLogs().map { "${it.msg} ${it.throwable?.message}" }
        assertTrue("The failure is logged", lines.any { "forecast" in it })
        assertTrue("No coordinates in the log: $lines", lines.none { "43.65" in it || "79.38" in it })
    }

    @Test
    fun withoutAnyFileTheSettingsStillLoseOnlyTheOldForecasts() {
        saveSettings()
        putOld(torontoKey)
        folder().writeText("a file where the folder should be")

        assertOnlyOldKeysLeaveDuring { assertNull(store().json(torontoKey)) }
    }

    @Test
    fun ofMoreOldForecastsThanTheCapTheNewestMove() {
        saveSettings()
        for (i in 1..53) putOld("k$i", "json$i", i.toLong())

        assertOnlyOldKeysLeaveDuring { store().forecasts() }

        assertEquals((4..53).associate { "k$it" to "json$it" }, store().forecasts().associate { it.cacheKey to it.json })
    }

    @Test
    fun aTimeWithoutJsonGoesAndJsonWithoutATimeCountsAsTheOldest() {
        saveSettings()
        putOld("only time", json = null, time = 9L)
        putOld("only json", json = "{}", time = null)

        assertOnlyOldKeysLeaveDuring { store().forecasts() }

        val only = store().forecasts().single()
        assertEquals(listOf("only json", "{}", 0L), listOf(only.cacheKey, only.json, only.timeMillis))
        assertNull(store().json("only time"))
    }

    @Test
    fun oldEntriesOfAnotherTypeDoNotStopTheMove() {
        saveSettings()
        raw.edit().putInt("disk_cache_json_int", 7).putString("disk_cache_time_text", "x").putString("disk_cache_json_text", "{}").commit()
        putOld("good")

        assertOnlyOldKeysLeaveDuring { store().forecasts() }

        assertEquals(setOf("good", "text"), store().forecasts().map { it.cacheKey }.toSet())
    }

    /** Thrown where the process is stopped; an Error, which the store does not catch. */
    private class ProcessStopped : Error()

    /** Stops the process at the [stopAt]-th use of the cache folder, or when the settings are about to be edited. */
    private inner class StoppingContext(private val stopAt: Int) : ContextWrapper(context) {
        private var uses = 0

        override fun getCacheDir(): File = if (++uses == stopAt) throw ProcessStopped() else super.getCacheDir()

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            val real = super.getSharedPreferences(name, mode)
            return object : SharedPreferences by real {
                override fun edit(): SharedPreferences.Editor = throw ProcessStopped()
            }
        }
    }

    @Test
    fun aProcessStoppedAnywhereLosesNothingAndTheMoveRunsAgain() {
        saveSettings()
        val oldKeys = listOf("a", "b", torontoKey)
        for (stopAt in 1..12) {
            folder().deleteRecursively()
            for (key in oldKeys) putOld(key)
            val before = raw.all
            val linesBefore = settingsFileLines()

            assertThrows(ProcessStopped::class.java) { store(StoppingContext(stopAt)).forecasts() }
            assertEquals("Stopped at $stopAt", before, raw.all)
            assertEquals("Stopped at $stopAt", linesBefore, settingsFileLines())

            assertOnlyOldKeysLeaveDuring { store().forecasts() }
            assertEquals(
                "Stopped at $stopAt",
                oldKeys.associateWith { "{\"of\":\"$it\"}" },
                store().forecasts().associate { it.cacheKey to it.json }
            )
        }
    }

    @Test
    fun settingsSavedWhileTheForecastsMoveAreKept() {
        saveSettings()
        for (i in 1..cap) putOld("k$i", "x".repeat(20_000), i.toLong())
        val start = CountDownLatch(1)
        val errors = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val threads = (1..4).map { n ->
            thread {
                try {
                    start.await()
                    if (n == 1) (1..200).forEach { raw.edit().putInt("during_$it", it).apply() }
                    else assertEquals(cap, store().forecasts().size)
                } catch (e: Throwable) {
                    errors.add(e)
                }
            }
        }
        val before = raw.all.filterKeys { !isOldKey(it) }
        start.countDown()
        threads.forEach { it.join() }

        assertEquals(emptyList<Throwable>(), errors)
        assertEquals(before + (1..200).associate { "during_$it" to it }, raw.all)
    }

    // The public functions of LocationPreferences

    @Test
    fun theForecastFunctionsOfTheSettingsUseTheStoreAndLeaveTheSettingsFileAlone() {
        saveSettings()
        val settings = raw.all
        val preferences = LocationPreferences(context)

        preferences.savePersistentCache(torontoKey, "json", 5L)

        assertEquals("json", store().json(torontoKey))
        assertEquals("json", preferences.getPersistentCacheJson(torontoKey))
        assertEquals(5L, preferences.getPersistentCacheTime(torontoKey))
        assertNull(preferences.getPersistentCacheJson("unknown"))
        assertEquals(0L, preferences.getPersistentCacheTime("unknown"))
        assertEquals(settings, raw.all)

        raw.edit().remove("disk_cache_other").commit()
        preferences.clearPersistentCache()
        assertNull(preferences.getPersistentCacheJson(torontoKey))
        assertEquals(settings - "disk_cache_other", raw.all)
    }

    @Test
    fun anUpdateOfTheAppKeepsForecastsAndPlaces() {
        saveSettings()
        raw.edit().putInt("app_last_run_version_code", 31).commit()
        store().save("stored", "json", 1L)
        putOld(torontoKey)

        LocationPreferences(context).checkAndPerformVersionMigration(32)

        assertEquals("From a file, and from the settings of 0.9.0", setOf("stored", torontoKey), store().forecasts().map { it.cacheKey }.toSet())
        assertFalse(raw.all.keys.any(::isOldKey))
        assertEquals(listOf(ottawa, calgary), listOf(LocationPreferences(context).getTabLocation(0), LocationPreferences(context).getTabLocation(1)))
    }

    // Measurement

    /** A forecast with every value that the app asks for: 8 days, 192 hours. */
    private fun realSizeForecast(place: Int): String {
        fun numbers(count: Int, factor: Double) = List(count) { Math.round((it * 7 + place) % 97 * factor * 10) / 10.0 }
        fun whole(count: Int) = List(count) { (it * 7 + place) % 97 }
        val hours = List(192) { String.format(Locale.US, "2026-12-%02dT%02d:00", 21 + it / 24, it % 24) }
        val days = List(8) { "2026-12-${21 + it}" }
        val hourly = mapOf(
            "time" to hours, "temperature_2m" to numbers(192, 0.3), "apparent_temperature" to numbers(192, 0.3),
            "precipitation_probability" to whole(192), "precipitation" to numbers(192, 0.1), "weather_code" to whole(192),
            "wind_speed_10m" to numbers(192, 0.5), "wind_gusts_10m" to numbers(192, 0.9), "wind_direction_10m" to whole(192),
            "relative_humidity_2m" to whole(192), "dew_point_2m" to numbers(192, 0.2), "cloud_cover" to whole(192),
            "visibility" to numbers(192, 250.0), "uv_index" to numbers(192, 0.1)
        )
        val daily = mapOf("time" to days, "sunrise" to days.map { "${it}T08:30" }, "sunset" to days.map { "${it}T16:45" }) +
            listOf(
                "temperature_2m_max", "temperature_2m_min", "uv_index_max", "wind_speed_10m_max", "wind_gusts_10m_max",
                "wind_direction_10m_dominant", "precipitation_sum", "rain_sum", "snowfall_sum"
            ).associateWith { numbers(8, 0.3) } +
            mapOf("weather_code" to whole(8), "precipitation_probability_max" to whole(8))
        val answer = mapOf(
            "latitude" to 43.6532 + place, "longitude" to -79.3832, "elevation" to 76.0, "timezone" to "America/Toronto",
            "current" to mapOf("temperature_2m" to 20.5, "weather_code" to 2, "is_day" to 1), "daily" to daily, "hourly" to hourly
        )
        // The app stores the parsed answer, written again by Gson.
        return Gson().toJson(Gson().fromJson(Gson().toJson(answer), WeatherResponse::class.java))
    }

    /** Prints the size of the settings file with 6 forecasts, before and after; the sizes are information, not an assertion. */
    @Test
    fun printsTheSizeOfTheSettingsFile() {
        saveSettings()
        val forecasts = (1..6).associate { "cache_v2_${43 + it}.6532_-79.3832_gem_global" to realSizeForecast(it) }
        for ((key, json) in forecasts) putOld(key, json, 1L)
        val file = File(context.dataDir, "shared_prefs/weather_location_prefs.xml")
        val before = file.length()

        for ((key, json) in forecasts) assertEquals(json, store().json(key))
        raw.edit().commit()

        assertNotNull(folder().listFiles())
        println("MEASURED one forecast: ${forecasts.values.first().length} characters of JSON")
        println("MEASURED settings file with 6 forecasts: $before bytes before, ${file.length()} bytes after")
        println("MEASURED forecast files: ${folder().listFiles()!!.sumOf { it.length() }} bytes in ${folder().listFiles()!!.size} files")
    }
}
