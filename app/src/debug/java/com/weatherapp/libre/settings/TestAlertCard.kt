// The test alerts card of the weather alerts screen, in debug builds: a menu that injects a made-up alert.
package com.weatherapp.libre.settings

import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.lifecycle.lifecycleScope
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.breakableAtHyphens
import com.weatherapp.libre.databinding.DialogAlertsSettingsBinding
import kotlinx.coroutines.launch
import java.util.Locale

// Kept whole, over 50 lines: moved unchanged from AlertSettingsScreen (ACTION_PLAN R4.5).
internal fun setUpTestAlertCard(
    activity: AppCompatActivity,
    locationPreferences: LocationPreferences,
    dialogBinding: DialogAlertsSettingsBinding
) {
    // Test notification system harness
    dialogBinding.cardTestAlert.alpha = 1.0f
    dialogBinding.cardTestAlert.isEnabled = true
    dialogBinding.btnSendTestAlert.isEnabled = true
    dialogBinding.btnSendTestAlert.text = breakableAtHyphens(activity.getString(R.string.btn_send_test_alert))
    dialogBinding.btnSendTestAlert.setOnClickListener { v ->
        val popup = PopupMenu(activity, v)
        val ecccFixtures = com.weatherapp.libre.alerts.GlobalAlertTestHarness.EcccTestFixture.entries
        val globalFixtures = com.weatherapp.libre.alerts.GlobalAlertTestHarness.GlobalTestFixture.entries

        for (i in ecccFixtures.indices) {
            popup.menu.add(0, i, i, ecccFixtures[i].displayName)
        }
        val dividerItem = popup.menu.add(1, 999, 999, "──────────────")
        dividerItem.isEnabled = false

        for (i in globalFixtures.indices) {
            val itemId = ecccFixtures.size + i
            popup.menu.add(1, itemId, itemId, globalFixtures[i].displayName)
        }

        addNwsTestAlertItems(popup.menu, activity, locationPreferences)

        popup.setOnMenuItemClickListener { menuItem ->
            val itemId = menuItem.itemId
            val currentLoc = if (activity is MainActivity) activity.weatherDisplayManager.currentLocation else locationPreferences.getSavedLocation()
            val tz = if (activity is MainActivity) activity.weatherDisplayManager.locationTimezone else null

            val savedTabs = (0 until locationPreferences.getTabCount()).map { locationPreferences.getTabLocation(it) }

            if (itemId < ecccFixtures.size) {
                val selectedFixture = ecccFixtures[itemId]
                locationPreferences.clearPersistentCache()

                val eligibleEcccTabs = savedTabs.filter { tab ->
                    tab.countryCode.equals("CA", ignoreCase = true) || tab.country.equals("Canada", ignoreCase = true)
                }

                activity.lifecycleScope.launch {
                    val injectedList = com.weatherapp.libre.alerts.GlobalAlertTestHarness.injectEcccTestFixture(
                        context = activity.applicationContext,
                        fixture = selectedFixture,
                        locations = eligibleEcccTabs,
                        timezoneStr = tz
                    )

                    if (injectedList.isNotEmpty()) {
                        if (activity is MainActivity) {
                            activity.alertBannerManager.updateAlertBanner(currentLoc)
                        }
                        Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_injected, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_failed, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                    }
                }
            } else if (itemId >= ecccFixtures.size && itemId < ecccFixtures.size + globalFixtures.size) {
                val globalIdx = itemId - ecccFixtures.size
                val selectedFixture = globalFixtures[globalIdx]
                locationPreferences.clearPersistentCache()

                val eligibleGlobalTabs = savedTabs.filter { tab ->
                    val countryCode = tab.countryCode?.uppercase(Locale.US) ?: ""
                    com.weatherapp.libre.alerts.routing.AlertProviderRouter.METEOALARM_COUNTRY_CODES.contains(countryCode)
                }

                activity.lifecycleScope.launch {
                    val injectedList = com.weatherapp.libre.alerts.GlobalAlertTestHarness.injectGlobalTestFixture(
                        context = activity.applicationContext,
                        fixture = selectedFixture,
                        locations = eligibleGlobalTabs,
                        timezoneStr = tz
                    )

                    if (injectedList.isNotEmpty()) {
                        if (activity is MainActivity) {
                            activity.alertBannerManager.updateAlertBanner(currentLoc)
                        }
                        Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_injected, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_test_alert_failed, selectedFixture.displayName), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            true
        }
        popup.show()
    }
}
