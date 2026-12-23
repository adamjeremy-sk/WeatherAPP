// Tests that the log lines of a failed or incomplete warning sync name what went wrong, but neither an address nor an exception that may hold one (R5.1, audit L13).
package com.weatherapp.libre.alerts

import android.util.Log
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.EDMONTON
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.FILE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.LATER_FILE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.OFFICE
import com.weatherapp.libre.alerts.EcccFakeDatamart.Companion.withHours
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.providers.EcccFolderMemo
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import kotlinx.coroutines.runBlocking
import com.weatherapp.libre.LocationItem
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
class AlertLogLinesTest {

    private val now = "2026-12-11T13:30:00Z"

    @Before
    fun clearLog() = ShadowLog.clear()

    /** The warnings and errors logged so far, each with what Android prints after it: the exception and its message. */
    private fun problems(): List<String> = ShadowLog.getLogs().filter { it.type >= Log.WARN && ("Eccc" in it.tag || "Alert" in it.tag || "Cap" in it.tag) }
        .map { "${it.tag}: ${it.msg}${it.throwable?.let { e -> " | " + Log.getStackTraceString(e) }.orEmpty()}" }

    /** The office and the bulletin in an address or a file name tell the user's region. */
    private fun assertNamesNoPlace(lines: List<String>) {
        for (line in lines) for (part in listOf("http://", "https://", "dd.weather", "CWWG", "LAND", ".cap", "T_WSCN")) {
            assertTrue("'$part' in: ${line.take(300)}", part !in line)
        }
    }

    @Test
    fun aFailedSyncLogsTheClassAndTheHttpCodeOnly() {
        val app = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        LocationPreferences(app).apply {
            saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
            saveTabCount(1)
            saveTabLocation(0, EDMONTON)
        }
        val datamart = EcccFakeDatamart().apply { answer(OFFICE, "", code = 503) }
        val failure = datamart.sync(now, EcccFolderMemo()).single()
        assertTrue("Sanity: a Failure, was $failure", failure is AlertFetchResult.Failure)
        val worker = TestListenableWorkerBuilder.from(app, AlertSyncWorker::class.java).build()
        worker.providerOverride = object : AlertProvider {
            override val source: AlertSource get() = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem): AlertFetchResult = failure
        }
        runBlocking { worker.doWork() }

        val lines = problems()

        assertNamesNoPlace(lines)
        assertEquals("$lines", 1, lines.count { "tab 0" in it && "503" in it })
    }

    @Test
    fun anIncompleteSyncAndAnUnreadableFileDoTheSame() {
        val datamart = withHours("05", "13").apply {
            files("05", FILE to "warning")
            files("13", LATER_FILE to "unreadable")
            answer("${OFFICE}13/$LATER_FILE", "<alert><identifier>x</identifier><invalid>")
            answer("https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/LAND/", "", code = 500)
        }
        assertEquals(listOf("warning"), datamart.idsAt(now, EcccFolderMemo()))

        val lines = problems()

        assertNamesNoPlace(lines)
        assertEquals("$lines", 1, lines.count { "incomplete" in it && "500" in it })
        assertTrue("$lines", lines.any { "No alert could be read" in it })
    }
}
