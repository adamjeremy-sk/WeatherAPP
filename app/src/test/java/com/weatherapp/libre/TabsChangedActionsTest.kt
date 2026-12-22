// Proves that a change of the location tabs asks for an alert sync, and only with the user's consent.
package com.weatherapp.libre

import android.content.Context
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabsChangedActionsTest {

    private lateinit var context: Context

    /** Replaces every worker by one that does nothing, so that no test reaches the network. */
    private object IdleWorkerFactory : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters
        ): ListenableWorker = object : Worker(appContext, workerParameters) {
            override fun doWork(): Result = Result.success()
        }
    }

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setWorkerFactory(IdleWorkerFactory).build()
        )
    }

    /** Saves [consent] (null: never asked), changes the tabs and returns how many immediate alert syncs were asked for. */
    private fun syncsAfterTabsChanged(consent: Int?): Int {
        if (consent != null) LocationPreferences(context).saveAlertConsentState(consent)
        afterTabsChanged(context)
        return WorkManager.getInstance(context).getWorkInfosForUniqueWork("GlobalAlertImmediateSyncWork").get().size
    }

    @Test
    fun withConsentAnAlertSyncIsEnqueued() {
        assertEquals(1, syncsAfterTabsChanged(LocationPreferences.ALERT_CONSENT_OPT_IN))
    }

    @Test
    fun afterOptingOutNoAlertSyncIsEnqueued() {
        assertEquals(0, syncsAfterTabsChanged(LocationPreferences.ALERT_CONSENT_OPT_OUT))
    }

    @Test
    fun beforeTheConsentQuestionNoAlertSyncIsEnqueued() {
        assertEquals(0, syncsAfterTabsChanged(consent = null))
    }
}
