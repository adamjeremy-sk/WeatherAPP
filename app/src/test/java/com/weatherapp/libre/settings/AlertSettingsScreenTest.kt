// Tests the weather alerts screen: the consent switch, the lead times, the debug test alerts and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.LinearLayout
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.alerts.GlobalAlertTestHarness
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.withDescendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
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
        assertEquals(palette().brandPrimary, switch.thumbTintList!!.getColorForState(intArrayOf(android.R.attr.state_checked), 0))
        assertEquals(palette().dividerColor, switch.thumbTintList!!.defaultColor)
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
        assertEquals((eccc.map { it.displayName } + global.map { it.displayName }) + "──────────────", titles)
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
