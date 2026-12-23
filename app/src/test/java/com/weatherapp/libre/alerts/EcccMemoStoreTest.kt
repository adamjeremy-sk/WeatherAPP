// Tests the stored ECCC memo: a new file does not read all of it again, and what is too old or damaged leaves the disk (R5.1, audit L15).
package com.weatherapp.libre.alerts

import android.content.Context
import android.content.SharedPreferences
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.withHours
import com.weatherapp.libre.alerts.providers.DefaultEcccMemoStore
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.providers.EcccMemoEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EcccMemoStoreTest {

    /** Counts how often the whole file is read. */
    private class CountingPreferences(private val real: SharedPreferences) : SharedPreferences by real {
        var wholeReads = 0
        override fun getAll(): MutableMap<String, *> {
            wholeReads++
            return real.all
        }
    }

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val disk get() = context.getSharedPreferences("eccc_memo_prefs", Context.MODE_PRIVATE)
    private val prefsField = DefaultEcccMemoStore::class.java.getDeclaredField("prefs").apply { isAccessible = true }

    @Before
    @After
    fun emptyTheStore() = DefaultEcccMemoStore.clear()

    /** As in a new process: the store is read from the disk when the preferences are first opened. */
    private fun restartProcess() {
        prefsField.set(null, null)
        LocationPreferences(context)
    }

    private fun hoursAgo(hours: Long) = System.currentTimeMillis() - hours * 3_600_000L

    @Test
    fun newFilesOfASyncDoNotReadTheWholeMemoAgain() {
        restartProcess()
        val counting = CountingPreferences(disk)
        prefsField.set(null, counting)
        val datamart = withHours("05").apply { files("05", *(1..5).map { "T_WSCN16_C_CWWG_202612110512_000000000$it.cap" to "id$it" }.toTypedArray()) }

        val found = datamart.sync("2026-12-11T13:00:00Z", EcccFolderMemo(), verdicts = DefaultEcccMemoStore).single()

        assertEquals(5, EcccFakeDatamart.idsOf(found).size)
        assertEquals("Verdicts on the disk", 5, disk.all.size)
        assertEquals("Reads of the whole memo", 0, counting.wholeReads)
    }

    @Test
    fun theMemoSurvivesARestartWithoutWhatIsTooOldOrDamaged() {
        restartProcess()
        DefaultEcccMemoStore.put("eccc_memo_young", EcccMemoEntry(matched = true, timestamp = hoursAgo(47)))
        disk.edit()
            .putString("eccc_memo_old", """{"matched":true,"timestamp":${hoursAgo(49)}}""")
            .putString("eccc_memo_damaged", "{broken")
            .putInt("eccc_memo_number", 7)
            .putString("eccc_memo_null", "null")
            .commit()

        restartProcess()
        DefaultEcccMemoStore.put("eccc_memo_new", EcccMemoEntry(matched = false))

        assertEquals(true, DefaultEcccMemoStore.get("eccc_memo_young")?.matched)
        assertNull(DefaultEcccMemoStore.get("eccc_memo_old"))
        assertEquals(setOf("eccc_memo_young", "eccc_memo_new"), disk.all.keys)
    }

    @Test
    fun anEntryThatGrowsTooOldWhileTheAppRunsLeavesTheDiskWithTheNextNewOne() {
        restartProcess()
        val almostOver = EcccMemoEntry(matched = true, timestamp = hoursAgo(48) + 300)
        DefaultEcccMemoStore.put("eccc_memo_ageing", almostOver)
        Thread.sleep(400)
        // Asked for in between: the store must not forget that it is still on the disk.
        assertNull(DefaultEcccMemoStore.get("eccc_memo_ageing"))

        DefaultEcccMemoStore.put("eccc_memo_new", EcccMemoEntry(matched = false))

        assertEquals(setOf("eccc_memo_new"), disk.all.keys)
    }
}
