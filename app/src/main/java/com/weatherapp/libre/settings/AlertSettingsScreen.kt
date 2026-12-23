// The weather alerts screen: the consent to alerts, the reminder lead times and, in debug builds, the test alerts.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import com.weatherapp.libre.BuildConfig
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.databinding.DialogAlertsSettingsBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.launch
import java.util.Locale

class AlertSettingsScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogAlertsSettingsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)

        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }

        styleCards(dialogBinding, palette)
        setUpSolarLeadTime(dialogBinding)
        setUpLunarLeadTime(dialogBinding)
        setUpTestAlertCard(dialogBinding)
        styleAlertSwitch(dialogBinding, palette)
        setUpAlertSwitch(dialogBinding)

        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    private fun styleHeader(dialogBinding: DialogAlertsSettingsBinding, palette: ColorPalette) {
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvAlertsHeaderDesc.setTextColor(palette.textSecondary)
    }

    private fun styleCards(dialogBinding: DialogAlertsSettingsBinding, palette: ColorPalette) {
        dialogBinding.cardAlertsSwitch.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardAlertsSwitch.strokeColor = palette.dividerColor
        dialogBinding.tvAlertsSwitchTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvAlertsSwitchDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardSolarLeadTime.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSolarLeadTime.strokeColor = palette.dividerColor
        dialogBinding.tvSolarLeadTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSolarLeadDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardLunarLeadTime.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardLunarLeadTime.strokeColor = palette.dividerColor
        dialogBinding.tvLunarLeadTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvLunarLeadDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardTestAlert.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardTestAlert.strokeColor = palette.dividerColor
        dialogBinding.tvTestAlertTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvTestAlertDesc.setTextColor(palette.textSecondary)

        dialogBinding.etSolarLeadMins.setTextColor(palette.textPrimary)
        dialogBinding.etSolarLeadMins.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)

        dialogBinding.etLunarLeadMins.setTextColor(palette.textPrimary)
        dialogBinding.etLunarLeadMins.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
    }

    private fun setUpSolarLeadTime(dialogBinding: DialogAlertsSettingsBinding) {
        dialogBinding.etSolarLeadMins.setText(locationPreferences.getSolarAlarmLeadMinutes().toString())

        dialogBinding.etSolarLeadMins.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val mins = s?.toString()?.toIntOrNull()
                if (mins != null && mins >= 0) {
                    locationPreferences.saveSolarAlarmLeadMinutes(mins)
                }
            }
        })
    }

    private fun setUpLunarLeadTime(dialogBinding: DialogAlertsSettingsBinding) {
        dialogBinding.etLunarLeadMins.setText(locationPreferences.getLunarReminderLeadTimeMinutes().toString())

        dialogBinding.etLunarLeadMins.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val mins = s?.toString()?.toIntOrNull()
                if (mins != null && mins >= 0) {
                    locationPreferences.saveLunarReminderLeadTimeMinutes(mins)
                }
            }
        })
    }

    // Kept whole, over 50 lines: the debug-only test alerts move out together (ACTION_PLAN R4.5).
    private fun setUpTestAlertCard(dialogBinding: DialogAlertsSettingsBinding) {
        if (BuildConfig.DEBUG) {
            // Test notification system harness
            dialogBinding.cardTestAlert.alpha = 1.0f
            dialogBinding.cardTestAlert.isEnabled = true
            dialogBinding.btnSendTestAlert.isEnabled = true
            dialogBinding.btnSendTestAlert.text = activity.getString(R.string.btn_send_test_alert)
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
        } else {
            dialogBinding.cardTestAlert.visibility = View.GONE
        }
    }

    private fun styleAlertSwitch(dialogBinding: DialogAlertsSettingsBinding, palette: ColorPalette) {
        val thumbStates = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbColors = intArrayOf(palette.brandPrimary, palette.dividerColor)
        dialogBinding.switchAlerts.thumbTintList = ColorStateList(thumbStates, thumbColors)

        val trackStates = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val trackColors = intArrayOf(
            ColorUtils.setAlphaComponent(palette.brandPrimary, 128),
            ColorUtils.setAlphaComponent(palette.dividerColor, 128)
        )
        dialogBinding.switchAlerts.trackTintList = ColorStateList(trackStates, trackColors)
    }

    private fun setUpAlertSwitch(dialogBinding: DialogAlertsSettingsBinding) {
        var isBindingSwitchState = true
        val isAlertsOn = locationPreferences.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN
        dialogBinding.switchAlerts.isChecked = isAlertsOn
        isBindingSwitchState = false

        dialogBinding.switchAlerts.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingSwitchState) return@setOnCheckedChangeListener

            if (isChecked) {
                locationPreferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
                AlertNotificationHelper.createNotificationChannels(activity)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(activity, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
                    }
                }
                com.weatherapp.libre.alerts.workers.AlertSyncWorker.schedule(activity.applicationContext)
            } else {
                locationPreferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
                com.weatherapp.libre.alerts.workers.AlertSyncWorker.cancel(activity.applicationContext)
            }
        }
    }
}
