// Tests the alert consent prompt: nothing is opted in before an answer, each answer is kept, and it sets or cancels the sync.
package com.weatherapp.libre.alerts

import android.Manifest
import android.app.Application
import android.app.Dialog
import android.app.NotificationManager
import android.content.Context
import android.view.View
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.ThemedTestActivity
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.viewShowing
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertConsentDialogTest {

    private lateinit var app: Application
    private lateinit var controller: ActivityController<ThemedTestActivity>
    private lateinit var activity: ThemedTestActivity
    private lateinit var preferences: LocationPreferences
    private var completed = 0

    /** Keeps enqueued workers idle: these tests ask what is scheduled, not what a sync does. */
    private object NoWorkFactory : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? = null
    }

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setWorkerFactory(NoWorkFactory).build())
        startActivity()
        preferences = LocationPreferences(activity)
    }

    @After
    fun tearDown() {
        // The prompt is held by an object that outlives a test; destroying the activity releases it.
        if (!activity.isDestroyed) controller.pause().stop().destroy()
    }

    private fun startActivity() {
        controller = Robolectric.buildActivity(ThemedTestActivity::class.java).setup()
        activity = controller.get()
    }

    private fun ask() {
        AlertConsentDialog.checkAndShowConsentPrompt(activity, preferences) { completed++ }
        shadowOf(app.mainLooper).idle()
    }

    private fun prompt(): Dialog = ShadowDialog.getLatestDialog()

    private fun tap(label: String) {
        prompt().window!!.decorView.viewShowing(label).performClick()
        shadowOf(app.mainLooper).idle()
    }

    private fun periodicSyncStates(): List<WorkInfo.State> =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(AlertSyncWorker.WORK_NAME).get().map { it.state }

    private fun channelCount(): Int = app.getSystemService(NotificationManager::class.java).notificationChannels.size

    @Test
    fun whileTheQuestionIsOpenNothingIsOptedInOrScheduled() {
        ask()

        assertTrue(prompt().isShowing)
        assertEquals(LocationPreferences.ALERT_CONSENT_UNSET, preferences.getAlertConsentState())
        assertEquals(emptyList<WorkInfo.State>(), periodicSyncStates())
        assertEquals(0, channelCount())
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertEquals(0, completed)
    }

    @Test
    fun theQuestionCannotBeClosedWithoutAnAnswer() {
        ask()

        @Suppress("DEPRECATION")
        prompt().onBackPressed()
        shadowOf(app.mainLooper).idle()

        assertTrue(prompt().isShowing)
        assertFalse(shadowOf(prompt()).isCancelableOnTouchOutside)
        assertEquals(LocationPreferences.ALERT_CONSENT_UNSET, preferences.getAlertConsentState())
    }

    @Test
    fun aSecondCallDoesNotStackASecondPrompt() {
        ask()
        val first = prompt()

        ask()

        assertEquals(1, ShadowDialog.getShownDialogs().size)
        assertTrue(first.isShowing)
    }

    @Test
    fun yesOptsInAndSchedulesTheSync() {
        ask()

        tap("Enable Alerts")

        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_IN, preferences.getAlertConsentState())
        assertEquals(listOf(WorkInfo.State.ENQUEUED), periodicSyncStates())
        assertTrue("No notification channel: a warning could not be shown", channelCount() > 0)
        assertFalse(prompt().isShowing)
        assertEquals(1, completed)
    }

    @Test
    fun yesAsksForTheNotificationPermissionWhenItIsMissing() {
        ask()

        tap("Enable Alerts")

        assertEquals(
            listOf(Manifest.permission.POST_NOTIFICATIONS),
            shadowOf(activity).lastRequestedPermission.requestedPermissions.toList()
        )
    }

    @Test
    fun yesDoesNotAskForAPermissionAlreadyGiven() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ask()

        tap("Enable Alerts")

        assertNull(shadowOf(activity).lastRequestedPermission)
    }

    @Test
    fun noOptsOutAndCancelsAScheduledSync() {
        AlertSyncWorker.schedule(app)
        assertEquals(listOf(WorkInfo.State.ENQUEUED), periodicSyncStates())
        ask()

        tap("No Thanks")

        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_OUT, preferences.getAlertConsentState())
        assertEquals(listOf(WorkInfo.State.CANCELLED), periodicSyncStates())
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertFalse(prompt().isShowing)
        assertEquals(1, completed)
    }

    @Test
    fun noStaysNoAtTheNextStart() {
        ask()
        tap("No Thanks")
        controller.pause().stop().destroy()
        ShadowDialog.reset()
        startActivity()
        preferences = LocationPreferences(activity)

        ask()

        assertNull("The question was asked again", ShadowDialog.getLatestDialog())
        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_OUT, preferences.getAlertConsentState())
        assertEquals("The caller must still be told to go on", 2, completed)
    }

    @Test
    fun yesIsNotAskedAgainAtTheNextStart() {
        ask()
        tap("Enable Alerts")
        controller.pause().stop().destroy()
        ShadowDialog.reset()
        startActivity()
        preferences = LocationPreferences(activity)

        ask()

        assertNull(ShadowDialog.getLatestDialog())
        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_IN, preferences.getAlertConsentState())
    }

    @Test
    fun anUnansweredQuestionIsClosedWithTheScreenAndAskedAgainOnTheNextOne() {
        ask()
        val first = prompt()

        controller.pause().stop().destroy()
        shadowOf(app.mainLooper).idle()
        assertFalse(first.isShowing)

        startActivity()
        preferences = LocationPreferences(activity)
        ask()

        assertNotSame(first, prompt())
        assertTrue(prompt().isShowing)
        assertEquals(LocationPreferences.ALERT_CONSENT_UNSET, preferences.getAlertConsentState())
    }

    @Test
    fun aClosingScreenShowsNoPrompt() {
        activity.finish()

        ask()

        assertNull(ShadowDialog.getLatestDialog())
    }

    @Test
    @Config(qualifiers = "fr")
    fun thePromptIsInFrench() {
        ask()

        val root: View = prompt().window!!.decorView
        assertNotNull(root.viewShowing("Alertes météo sévères"))
        assertNotNull(root.viewShowing("Activer les alertes"))
        assertNotNull(root.viewShowing("Non, merci"))
        assertNotNull(
            root.viewShowing(
                "WeatherAPP peut surveiller en arrière-plan les avertissements de temps violents officiels émis par " +
                    "Environnement et Changement climatique Canada (ECCC), MeteoAlarm (Europe), le National Weather Service des " +
                    "États-Unis (NWS) et d'autres services météorologiques régionaux, et vous notifier lorsque des conditions météorologiques dangereuses " +
                    "menacent votre emplacement.\n\nLa surveillance en arrière-plan et les notifications sont facultatives " +
                    "et strictement soumises à votre consentement. Souhaitez-vous activer les notifications d'alertes météo\u00a0?"
            )
        )
    }
}
