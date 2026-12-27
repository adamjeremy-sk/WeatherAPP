// Tests the weather alerts screen: the consent switch, the lead times, the debug test alerts and Back.
package com.weatherapp.libre.settings

import android.Manifest
import android.app.Dialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.provider.Settings
import android.view.View
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.alerts.GlobalAlertTestHarness
import com.weatherapp.libre.alerts.NwsTestHarness
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.withDescendants
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertSettingsScreenTest : MainScreenSettingsTestBase() {

    private val eccc = GlobalAlertTestHarness.EcccTestFixture.entries
    private val global = GlobalAlertTestHarness.GlobalTestFixture.entries
    private val nws = NwsTestHarness.Fixture.entries

    private fun openScreen() = open { showWeatherAlertsSettingsScreen() }

    private fun periodicSync(): List<WorkInfo.State> =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(AlertSyncWorker.WORK_NAME).get().map { it.state }

    private fun Dialog.field(id: Int): EditText = findViewById(id)

    private fun Dialog.testMenu(): ListView {
        press(R.id.btnSendTestAlert)
        val popup = checkNotNull(shadowOf(app).latestPopupWindow) { "No menu" }
        return popup.contentView.withDescendants().filterIsInstance<ListView>().single()
    }

    /**
     * Picks a row of the test menu and waits for the toast [expected], which the injection ends with. The main screen's
     * own "Failed to load weather data" may come at any moment, so the latest toast says nothing.
     */
    private fun Dialog.pickAndAwait(position: Int, expected: String) {
        val menu = testMenu()
        ShadowToast.reset()
        menu.performItemClick(menu, position, menu.adapter.getItemId(position))
        val deadline = System.currentTimeMillis() + 10_000
        while (!ShadowToast.showedToast(expected) && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            idle()
        }
        assertTrue("'$expected' was not shown", ShadowToast.showedToast(expected))
    }

    @Test
    fun opensWithItsRowsTheSavedValuesAndColours() {
        preferences.saveLunarReminderLeadTimeMinutes(90)
        preferences.saveSolarAlarmLeadMinutes(25)

        val dialog = openScreen()

        assertFalse(dialog.check(R.id.switchAlerts).isChecked)
        assertEquals("90", dialog.field(R.id.etLunarLeadMins).text.toString())
        assertEquals("25", dialog.field(R.id.etSolarLeadMins).text.toString())
        assertShows(dialog, "Notifications", "Severe Weather Notifications")
        assertHeaderColours(dialog)
        for (id in listOf(R.id.tvAlertsSwitchTitle, R.id.tvSolarLeadTitle, R.id.tvLunarLeadTitle, R.id.tvTestAlertTitle)) {
            assertEquals(palette().textPrimary, dialog.colorOf(id))
        }
        for (id in listOf(R.id.tvAlertsHeaderDesc, R.id.tvAlertsSwitchDesc, R.id.tvSolarLeadDesc, R.id.tvLunarLeadDesc, R.id.tvTestAlertDesc)) {
            assertEquals(palette().textSecondary, dialog.colorOf(id))
        }
        for (id in listOf(R.id.cardAlertsSwitch, R.id.cardSolarLeadTime, R.id.cardLunarLeadTime, R.id.cardTestAlert)) {
            val card = dialog.findViewById<MaterialCardView>(id)
            assertEquals(palette().surfaceCard, card.cardBackgroundColor.defaultColor)
            assertEquals(palette().dividerColor, card.strokeColorStateList!!.defaultColor)
        }
        for (id in listOf(R.id.etSolarLeadMins, R.id.etLunarLeadMins)) {
            assertEquals(palette().textPrimary, dialog.field(id).currentTextColor)
            assertEquals(palette().surfaceCardSecondary, dialog.field(id).backgroundTintList!!.defaultColor)
        }
        val switch = dialog.findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.switchAlerts)
        assertEquals(palette().brandPrimary, switch.trackTintList!!.getColorForState(intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked), 0))
        assertEquals(palette().textSecondary, switch.thumbTintList!!.getColorForState(intArrayOf(android.R.attr.state_enabled), 0))
    }

    @Test
    fun theSwitchSavesConsentAndSchedulesOrCancelsTheSync() {
        val dialog = openScreen()

        dialog.check(R.id.switchAlerts).isChecked = true
        idle()
        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_IN, preferences.getAlertConsentState())
        assertEquals(listOf(WorkInfo.State.ENQUEUED), periodicSync())
        assertEquals(101, shadowOf(main).lastRequestedPermission.requestCode)
        assertTrue(shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).notificationChannels.isNotEmpty())

        dialog.check(R.id.switchAlerts).isChecked = false
        idle()
        assertEquals(LocationPreferences.ALERT_CONSENT_OPT_OUT, preferences.getAlertConsentState())
        assertEquals(listOf(WorkInfo.State.CANCELLED), periodicSync())
    }

    private fun warning(id: String) = UnifiedAlert(
        id = id, source = AlertSource.ECCC, locationLat = 0.0, locationLon = 0.0, severity = AlertSeverity.ORANGE, eventNative = "Wind",
        headline = id, description = null, instruction = null, onset = null, expires = "2099-01-01T00:00:00Z", areaDesc = null
    )

    private val notifications get() = app.getSystemService(NotificationManager::class.java)

    private fun sync(vararg found: UnifiedAlert) {
        val worker = TestListenableWorkerBuilder.from(app, AlertSyncWorker::class.java).build()
        worker.providerOverride = object : AlertProvider {
            override val source: AlertSource get() = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem) =
                AlertFetchResult.Success(if (location.name == LocationPreferences.DEFAULT_EDMONTON.name) found.toList() else emptyList())
        }
        runBlocking { worker.doWork() }
    }

    /** Edmonton's warning on the phone, and a notification that is not an alert; alerts are on. */
    private fun warnedPhone(): Dialog {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        sync(warning("gale"))
        notifications.createNotificationChannel(NotificationChannel("other", "Other", NotificationManager.IMPORTANCE_LOW))
        notifications.notify(3, Notification.Builder(app, "other").setSmallIcon(R.drawable.ic_map_pin).build())
        assertEquals("Sanity", 2, notifications.activeNotifications.size)
        return openScreen()
    }

    @Test
    fun switchingAlertsOffTakesTheirNotificationsAwayAtOnce() {
        warnedPhone().check(R.id.switchAlerts).isChecked = false

        assertEquals("Only the one that is no alert is left", listOf(3), notifications.activeNotifications.map { it.id })
    }

    @Test
    fun switchingAlertsOnAgainBringsAWarningInForceBackSilently() {
        val switch = warnedPhone().check(R.id.switchAlerts)
        switch.isChecked = false
        switch.isChecked = true
        idle()

        sync(warning("gale"))

        val back = notifications.activeNotifications.single { it.id != 3 }.notification
        assertEquals("gale", back.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("Without sound", Notification.GROUP_ALERT_SUMMARY, back.groupAlertBehavior)
        notifications.cancelAll()
        sync(warning("gale"))
        assertEquals("Once only", 0, notifications.activeNotifications.size)
    }

    /** Alerts off takes the notifications (R5.1, L1) and an update sorts the dismissals (R5.2, L17): neither undoes a dismissal. */
    @Test
    fun aDismissalOutlivesAlertsOffAnUpdateOfTheAppAndAlertsOnAgain() {
        val switch = warnedPhone().check(R.id.switchAlerts)
        sync(warning("gale"), warning("flood"))
        val edmonton = LocationPreferences.DEFAULT_EDMONTON
        preferences.dismissAlert("gale", edmonton)

        switch.isChecked = false
        app.getSharedPreferences("weather_location_prefs", 0).edit().putInt("app_last_run_version_code", 1).commit()
        preferences.checkAndPerformVersionMigration(2)
        assertEquals("Still none after the update", listOf(3), notifications.activeNotifications.map { it.id })
        switch.isChecked = true
        idle()
        sync(warning("gale"), warning("flood"))

        assertTrue(preferences.isAlertDismissed("gale", edmonton))
        main.weatherDisplayManager.updateAlertBanner()
        assertEquals("Only the other one is on the banner", "flood", main.findViewById<android.widget.TextView>(R.id.tvAlertHeadline).text.toString())
    }

    @Test
    fun aSavedConsentIsShownWithoutSchedulingAgain() {
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)

        assertTrue(openScreen().check(R.id.switchAlerts).isChecked)
        assertEquals(emptyList<WorkInfo.State>(), periodicSync())
    }

    @Test
    fun theLunarLeadTimeIsSavedAsTyped() {
        val field = openScreen().field(R.id.etLunarLeadMins)

        field.setText("45")
        assertEquals(45, preferences.getLunarReminderLeadTimeMinutes())
        field.setText("")
        field.setText("-3")
        assertEquals(45, preferences.getLunarReminderLeadTimeMinutes())
        field.setText("0")
        assertEquals(0, preferences.getLunarReminderLeadTimeMinutes())
    }

    // The limits, 1 to 120 minutes, are those of LocationPreferences.saveSolarAlarmLeadMinutes.
    @Test
    fun theSunAlarmLeadTimeIsSavedAsTypedWithinItsLimits() {
        val field = openScreen().field(R.id.etSolarLeadMins)

        field.setText("45")
        assertEquals(45, preferences.getSolarAlarmLeadMinutes())
        field.setText("")
        field.setText("-3")
        assertEquals(45, preferences.getSolarAlarmLeadMinutes())
        field.setText("500")
        assertEquals(120, preferences.getSolarAlarmLeadMinutes())
        field.setText("0")
        assertEquals(1, preferences.getSolarAlarmLeadMinutes())
    }

    @Test
    fun aTypedSunAlarmLeadTimeIsShownWhenTheScreenOpensAgain() {
        val dialog = openScreen()
        dialog.field(R.id.etSolarLeadMins).setText("500")
        dialog.press(R.id.btnBack)

        assertEquals("120", openScreen().field(R.id.etSolarLeadMins).text.toString())
    }

    @Test
    fun theTestMenuListsTheFixtures() {
        val dialog = openScreen()

        assertEquals("Send Test Weather Alert", dialog.findViewById<Button>(R.id.btnSendTestAlert).text.toString())
        assertTrue(dialog.findViewById<View>(R.id.cardTestAlert).visibility == View.VISIBLE)
        val menu = dialog.testMenu()
        val titles = (0 until menu.adapter.count).map { (menu.adapter.getItem(it) as android.view.MenuItem).title.toString() }
        assertEquals(eccc.map { it.displayName } + global.map { it.displayName } + nws.map { it.displayName } + "──────────────", titles)
    }

    @Test
    fun aCanadianTestAlertIsInjectedAndShownOnTheBanner() {
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        preferences.savePersistentCache("old", "{}", System.currentTimeMillis())

        openScreen().pickAndAwait(0, "Injected & Dispatched: ${eccc[0].displayName}")

        assertNull(preferences.getPersistentCacheJson("old"))
        assertEquals(View.VISIBLE, main.findViewById<View>(R.id.layoutAlertBanner).visibility)
    }

    @Test
    fun aTestAlertWithNoEligibleTabSaysItFailed() {
        val dialog = openScreen()

        dialog.pickAndAwait(eccc.size, "Failed to inject ${global[0].displayName}")
    }

    @Test
    fun aEuropeanTestAlertIsInjected() {
        preferences.saveTabLocation(0, LocationPreferences.DEFAULT_EDMONTON.copy(
            name = "Paris", country = "France", countryCode = "FR", latitude = 48.8566, longitude = 2.3522
        ))

        openScreen().pickAndAwait(eccc.size, "Injected & Dispatched: ${global[0].displayName}")
    }

    @Test
    fun anAmericanTestAlertIsInjectedWhereThereIsAnAmericanTab() {
        val dialog = openScreen()
        dialog.pickAndAwait(eccc.size + global.size, "Failed to inject ${nws[0].displayName}")
        preferences.saveTabLocation(0, LocationPreferences.DEFAULT_EDMONTON.copy(
            name = "Duluth", country = "United States", countryCode = "US", latitude = 46.7867, longitude = -92.1005
        ))

        dialog.pickAndAwait(eccc.size + global.size, "Injected & Dispatched: ${nws[0].displayName}")
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showWeatherAlertsSettingsScreen() }

    @Test
    fun aClosingActivityOpensNothing() = checkNothingOpensOnAClosingActivity { manager.showWeatherAlertsSettingsScreen() }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        val dialog = openScreen()

        assertShows(dialog, "Notifications", "Notifications de météo violente", "Envoyer une alerte météo de test")
        dialog.pickAndAwait(eccc.size, "Échec de l'injection de ${global[0].displayName}")
    }
}
