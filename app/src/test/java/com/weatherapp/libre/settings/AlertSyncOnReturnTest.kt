// Tests that the main screen starts a warning sync when the user allows notifications, and when it comes back after a missed one (R5.1, audit H2).
package com.weatherapp.libre.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.work.WorkManager
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertSyncOnReturnTest : MainScreenSettingsTestBase() {

    @Before
    fun optIn() {
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        assertEquals("Sanity: no sync yet", 0, syncs())
    }

    /** The syncs asked for so far, the regular one left out: nothing here schedules it. */
    private fun syncs(): Int = WorkManager.getInstance(app).getWorkInfosByTag(AlertSyncWorker::class.java.name).get().size

    private fun markAsMissed() =
        app.getSharedPreferences("global_alert_cache_prefs", Context.MODE_PRIVATE).edit().putBoolean("alert_notifications_missed", true).commit()

    private fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun answer(result: Int) {
        main.onRequestPermissionsResult(101, arrayOf(Manifest.permission.POST_NOTIFICATIONS), intArrayOf(result))
        idle()
    }

    private fun comeBack() {
        controller!!.pause().resume()
        idle()
    }

    @Test
    fun allowStartsASyncAtOnce() {
        allow()
        answer(PackageManager.PERMISSION_GRANTED)

        assertEquals(1, syncs())
    }

    @Test
    fun allowAndTheReturnToTheScreenThatFollowsStartOneSyncTogether() {
        markAsMissed()
        allow()
        answer(PackageManager.PERMISSION_GRANTED)
        comeBack()

        assertEquals(1, syncs())
    }

    @Test
    fun aRefusalStartsNothing() {
        markAsMissed()
        answer(PackageManager.PERMISSION_DENIED)
        comeBack()

        assertEquals(0, syncs())
    }

    @Test
    fun anotherQuestionsAnswerAndACancelledOneStartNothing() {
        main.onRequestPermissionsResult(101, emptyArray(), intArrayOf())
        main.onRequestPermissionsResult(7, arrayOf(Manifest.permission.INTERNET), intArrayOf(PackageManager.PERMISSION_GRANTED))
        idle()

        assertEquals(0, syncs())
    }

    @Test
    fun comingBackAfterAMissedWarningStartsOneSyncHoweverOften() {
        markAsMissed()
        allow()
        repeat(3) { comeBack() }

        assertEquals(1, syncs())
    }

    @Test
    fun comingBackWithoutAMissedWarningStartsNothing() {
        allow()
        comeBack()

        assertEquals(0, syncs())
    }

    @Test
    fun comingBackWithAlertsSwitchedOffStartsNothing() {
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        markAsMissed()
        allow()
        comeBack()
        answer(PackageManager.PERMISSION_GRANTED)

        assertEquals(0, syncs())
    }
}
