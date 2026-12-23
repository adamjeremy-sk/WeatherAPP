// Tests that a damaged alert log is reported and kept, not silently overwritten (R5.1, audit L16).
package com.weatherapp.libre.alerts

import android.content.Context
import android.util.Log
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertLogRepositoryTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("alert_log_prefs", Context.MODE_PRIVATE)
    private val damaged = """[{"id":1,"timestampUtc":2,"locationName":"Alma","alertEv"""

    private fun entry(id: Long) = AlertLogEntry(id, id, "Alma", "Frost", "YELLOW", false)
    private fun save(id: Long) = runBlocking { AlertLogRepository.saveEntry(context, entry(id)) }
    private fun ids() = AlertLogRepository.getAllEntries(context).map { it.id }
    private fun store(json: String) = prefs.edit().putString("alert_log_entries_v1", json).commit()

    @Before
    fun clearLog() = ShadowLog.clear()

    @Test
    fun aDamagedLogIsReportedWithoutItsContent() {
        store(damaged)

        assertEquals(emptyList<Long>(), ids())

        val lines = ShadowLog.getLogs().filter { it.type >= Log.WARN && "Alert" in it.tag }
        assertEquals("$lines", 1, lines.size)
        assertTrue(lines.single().msg, "JsonSyntaxException" in lines.single().msg && "Alma" !in lines.single().msg)
        assertEquals(null, lines.single().throwable)
    }

    @Test
    fun theNextEntryStartsANewLogAndKeepsTheDamagedOneBesideIt() {
        store(damaged)

        save(5)
        save(6)

        assertEquals(listOf(6L, 5L), ids())
        assertEquals(damaged, prefs.getString("alert_log_entries_v1_damaged", null))
    }

    @Test
    fun clearingTheLogRemovesBoth() {
        store(damaged)
        save(5)

        runBlocking { AlertLogRepository.clearAll(context) }

        assertEquals(emptySet<String>(), prefs.all.keys)
    }

    @Test
    fun aReadableOrEmptyLogLeavesNothingBeside() {
        save(1)
        save(2)

        assertEquals(listOf(2L, 1L), ids())
        assertEquals(setOf("alert_log_entries_v1"), prefs.all.keys)
    }
}
