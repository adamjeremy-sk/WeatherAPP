// Tests that no forecast is lost or mixed up by parallel use, by a stopped process, or by going back to an older version.
package com.weatherapp.libre

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** The old key names are literal strings on purpose: they are what is stored on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ForecastCacheStoreSafetyTest {

    private lateinit var context: Context
    private lateinit var raw: SharedPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        raw = context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
        raw.edit().clear().putString("a_setting", "kept").commit()
    }

    /** A new store reads what is on disk, as after a restart of the app. */
    private fun store(context: Context = this.context) = ForecastCacheStore(context)

    private fun putOld(cacheKey: String, json: String, time: Long) {
        raw.edit().putString("disk_cache_json_$cacheKey", json).putLong("disk_cache_time_$cacheKey", time).commit()
    }

    /** The lines of the settings file on disk, sorted: Android writes the entries in no fixed order. */
    private fun settingsFileLines(): List<String> {
        raw.edit().commit() // waits for the writes of earlier apply() calls
        return File(context.dataDir, "shared_prefs/weather_location_prefs.xml").readLines().sorted()
    }

    // A forecast both in a file and in the settings: 0.9.0 was installed again for a while

    private fun assertMoveKeeps(json: String, time: Long, oldTime: Long) {
        store().save("k", "in the file", 5L)
        putOld("k", "in the settings", oldTime)

        val only = store().forecasts().single()

        assertEquals(listOf("k", json, time), listOf(only.cacheKey, only.json, only.timeMillis))
        assertEquals(mapOf("a_setting" to "kept"), raw.all)
    }

    @Test
    fun aNewerForecastInTheSettingsReplacesTheFile() = assertMoveKeeps("in the settings", 6L, oldTime = 6L)

    @Test
    fun aNewerForecastInAFileStays() = assertMoveKeeps("in the file", 5L, oldTime = 4L)

    @Test
    fun atTheSameTimeTheFileStays() = assertMoveKeeps("in the file", 5L, oldTime = 5L)

    // Parallel use

    /** Runs all [actions] at once, each on a thread of its own, and fails with what they threw. */
    private fun runTogether(actions: List<() -> Unit>) {
        val start = CountDownLatch(1)
        val errors = Collections.synchronizedList(mutableListOf<Throwable>())
        val threads = actions.map { action ->
            thread {
                try {
                    start.await()
                    action()
                } catch (e: Throwable) {
                    errors.add(e)
                }
            }
        }
        start.countDown()
        threads.forEach { it.join() }
        assertEquals(emptyList<Throwable>(), errors)
    }

    /** About as long as a real forecast, and different in every part for another key or time. */
    private fun jsonOf(cacheKey: String, time: Long) = "$time|" + "$cacheKey $time,".repeat(3_000)

    @Test
    fun storesUsedInParallelNeverMixLoseOrFailAForecast() {
        val keys = listOf("a", "b")
        for (key in keys) store().save(key, jsonOf(key, 1L), 1L)
        ShadowLog.clear()
        val savers = (1..3).map { n ->
            {
                for (round in 1..SAVE_ROUNDS) {
                    val store = store()
                    val time = round * 10L + n
                    for (key in keys) store.save(key, jsonOf(key, time), time)
                }
            }
        }
        val readers = (1..4).map {
            {
                repeat(READ_ROUNDS) {
                    val store = store()
                    val all = store.forecasts()
                    assertEquals("A forecast is missing", keys.toSet(), all.map { it.cacheKey }.toSet())
                    for (one in all) assertTrue("The JSON is not that of its time", one.json == jsonOf(one.cacheKey, one.timeMillis))
                    for (key in keys) {
                        val json = store.json(key) ?: throw AssertionError("A forecast is missing")
                        assertTrue("The JSON is not whole", json == jsonOf(key, json.substringBefore('|').toLong()))
                        assertTrue("A time is missing", store.timeMillis(key) > 0L)
                    }
                }
            }
        }

        runTogether(savers + readers)

        val problems = ShadowLog.getLogsForTag("ForecastCacheStore").map { it.msg }
        assertEquals("Every write and read must succeed", emptyList<String>(), problems)
    }

    /** Holds whoever asks for the cache folder until [go]. */
    private class HoldingContext(base: Context) : ContextWrapper(base) {
        val isHolding = CountDownLatch(1)
        val go = CountDownLatch(1)

        override fun getCacheDir(): File {
            isHolding.countDown()
            go.await(WAIT_SECONDS, TimeUnit.SECONDS)
            return super.getCacheDir()
        }
    }

    /** Without the wait, the save would bring a forecast back after the user cleared them, or fail for want of its folder. */
    @Test
    fun clearWaitsForASaveThatIsRunning() {
        store().clear() // loads the classes, so that the thread below can wait for nothing but the save
        val holding = HoldingContext(context)
        val saver = thread { store(holding).save("k", "json", 1L) }
        assertTrue("The save must be in the middle", holding.isHolding.await(WAIT_SECONDS, TimeUnit.SECONDS))
        val clearer = thread { store().clear() }
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS / 2)
        while (clearer.state != Thread.State.BLOCKED && clearer.isAlive && System.nanoTime() < end) Thread.sleep(1)
        holding.go.countDown()
        saver.join()
        clearer.join()

        assertEquals("The clear came last, so nothing is left", 0, store().forecasts().size)
    }

    // The order of the move

    /** Thrown where the process is stopped; an Error, which the store does not catch. */
    private class ProcessStopped : Error()

    /** Stops the process at the [stopAt]-th use of the cache folder; the settings can be edited as always. */
    private class StoppingContext(base: Context, private val stopAt: Int) : ContextWrapper(base) {
        var uses = 0
            private set

        override fun getCacheDir(): File = if (++uses == stopAt) throw ProcessStopped() else super.getCacheDir()
    }

    @Test
    fun aProcessStoppedBeforeAllFilesAreWrittenLeavesEveryOldKey() {
        val old = listOf("a", "b", "c").associateWith { "json of $it" }
        fun startAgain() {
            File(context.cacheDir, "forecasts").deleteRecursively()
            for ((key, json) in old) putOld(key, json, 1L)
        }
        startAgain()
        val whole = StoppingContext(context, stopAt = 0).also { store(it).json("x") }
        assertTrue("Every forecast needs the folder: ${whole.uses}", whole.uses > old.size)

        // The last use is the reading of "x" itself, after the move.
        for (stopAt in 1 until whole.uses) {
            startAgain()
            val before = raw.all
            val linesBefore = settingsFileLines()

            assertThrows(ProcessStopped::class.java) { store(StoppingContext(context, stopAt)).json("x") }

            assertEquals("Stopped at $stopAt", before, raw.all)
            assertEquals("Stopped at $stopAt", linesBefore, settingsFileLines())
        }

        startAgain()
        assertThrows(ProcessStopped::class.java) { store(StoppingContext(context, whole.uses)).json("x") }
        assertEquals("The move was complete", mapOf("a_setting" to "kept"), raw.all)
        assertEquals(old, store().forecasts().associate { it.cacheKey to it.json })
    }

    /** Notes the keys that are left after each edit of the settings. */
    private class EditNotingContext(base: Context) : ContextWrapper(base) {
        val keysAfterEdits = mutableListOf<Set<String>>()

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            val real = super.getSharedPreferences(name, mode)
            return object : SharedPreferences by real {
                override fun edit(): SharedPreferences.Editor {
                    val editor = real.edit()
                    return object : SharedPreferences.Editor by editor {
                        override fun remove(key: String?): SharedPreferences.Editor {
                            editor.remove(key)
                            return this // not the real editor, whose apply() would go unnoticed
                        }

                        override fun apply() = editor.apply().also { keysAfterEdits.add(real.all.keys.toSet()) }
                        override fun commit() = editor.commit().also { keysAfterEdits.add(real.all.keys.toSet()) }
                    }
                }
            }
        }
    }

    @Test
    fun oneEditRemovesAllOldKeys() {
        for (key in listOf("a", "b", "c")) putOld(key, "json", 1L)
        raw.edit().putString("web_page_html_about.html", "<html></html>").putLong("web_page_time_about.html", 5L).commit()
        val noting = EditNotingContext(context)

        store(noting).json("a")

        assertEquals(listOf(setOf("a_setting")), noting.keysAfterEdits)
        assertFalse(raw.all.keys.any { it.startsWith("disk_cache_") })
    }

    private companion object {
        const val SAVE_ROUNDS = 100
        const val READ_ROUNDS = 100
        const val WAIT_SECONDS = 10L
    }
}
