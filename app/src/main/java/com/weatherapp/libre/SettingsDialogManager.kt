package com.weatherapp.libre

import android.app.Dialog
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import android.view.KeyEvent
import androidx.core.view.GravityCompat
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.settings.AlertLogScreen
import com.weatherapp.libre.settings.AlertSettingsScreen
import com.weatherapp.libre.settings.BehaviourScreen
import com.weatherapp.libre.settings.CacheInspectorScreen
import com.weatherapp.libre.settings.CacheSettingsScreen
import com.weatherapp.libre.settings.InfoScreen
import com.weatherapp.libre.settings.LocationTabsScreen
import com.weatherapp.libre.settings.MenuOrganizationScreen
import com.weatherapp.libre.settings.ModelsScreen
import com.weatherapp.libre.settings.ProjectLinks
import com.weatherapp.libre.settings.SystemScreen
import com.weatherapp.libre.settings.WidgetSettingsScreen
import com.weatherapp.libre.settings.WidgetThemePickerScreen

class SettingsDialogManager(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val locationPreferences: LocationPreferences
) {

    private val menuStack = mutableListOf<Dialog>()
    private var wasPopped = false

    private val cacheInspectorScreen = CacheInspectorScreen(activity, locationPreferences, ::trackDialog)
    private val alertLogScreen = AlertLogScreen(activity, locationPreferences, ::trackDialog)
    private val cacheSettingsScreen =
        CacheSettingsScreen(activity, locationPreferences, ::trackDialog, cacheInspectorScreen, alertLogScreen)
    private val widgetThemePickerScreen = WidgetThemePickerScreen(activity, locationPreferences, ::trackDialog)
    private val widgetSettingsScreen =
        WidgetSettingsScreen(activity, locationPreferences, ::trackDialog, widgetThemePickerScreen)
    private val locationTabsScreen =
        LocationTabsScreen(activity, locationPreferences, ::trackDialog, ::onTabCountChosen)
    private val modelsScreen = ModelsScreen(activity, locationPreferences, ::trackDialog)
    private val alertSettingsScreen = AlertSettingsScreen(activity, locationPreferences, ::trackDialog)
    private val behaviourScreen = BehaviourScreen(activity, locationPreferences, ::trackDialog)
    private val menuOrganizationScreen = MenuOrganizationScreen(activity, locationPreferences, ::trackDialog)
    private val systemScreen = SystemScreen(
        activity, locationPreferences, ::trackDialog, behaviourScreen, menuOrganizationScreen, cacheSettingsScreen,
        locationTabsScreen, alertSettingsScreen, modelsScreen, widgetSettingsScreen
    )
    private val infoScreen = InfoScreen(activity, locationPreferences, ::trackDialog)
    private val projectLinks = ProjectLinks(activity)

    fun trackDialog(dialog: Dialog) {
        SystemBarContrastHelper.applyDialogEdgeToEdge(dialog)
        menuStack.add(dialog)
        dialog.setOnDismissListener {
            menuStack.remove(dialog)
            if (menuStack.isEmpty() && wasPopped) {
                openDrawer()
            }
        }
        dialog.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) {
                    popTopMenu()
                }
                true
            } else {
                false
            }
        }
    }

    fun popTopMenu() {
        if (menuStack.isNotEmpty()) {
            wasPopped = true
            menuStack.last().dismiss()
            wasPopped = false
        }
    }

    fun getMenuStackDepth() = menuStack.size

    fun cleanup() {
        menuStack.toList().forEach { dialog ->
            if (dialog.isShowing) {
                try {
                    dialog.dismiss()
                } catch (e: Exception) {
                    // Window may already be detached
                }
            }
        }
        menuStack.clear()
    }

    fun openDrawer() {
        (activity as? MainActivity)?.binding?.drawerLayout?.openDrawer(GravityCompat.START)
    }

    fun showLocationTabsSettingsScreen() = locationTabsScreen.show()

    /** The location tabs screen saves through here, next to the follow-up that `TabSaveFollowUpTest` checks. */
    private fun onTabCountChosen(count: Int) {
        locationPreferences.saveTabCount(count)
        afterTabsChanged(activity.applicationContext)
    }

    fun showModelsSettingsScreen(weatherDisplayManager: WeatherDisplayManager) = modelsScreen.show(weatherDisplayManager)

    fun showWeatherAlertsSettingsScreen() = alertSettingsScreen.show()

    fun showCacheSettingsScreen() = cacheSettingsScreen.show()

    fun showCachedDataInspectorScreen() = cacheInspectorScreen.show()

    fun showAlertLogScreen() = alertLogScreen.show()

    fun showLicensesSettingsScreen() = infoScreen.showLicenses()

    fun showPrivacySettingsScreen() = infoScreen.showPrivacy()

    fun showAboutSettingsScreen() = infoScreen.showAbout()

    fun showDonateSettingsScreen() = projectLinks.openDonationPage()

    fun showRoadmapSettingsScreen() = infoScreen.showRoadmap()

    fun showChangelogSettingsScreen() = infoScreen.showChangelog()

    fun showUserManualSettingsScreen() = infoScreen.showUserManual()

    fun showLunarAlmanacSettingsScreen() = infoScreen.showLunarAlmanac()

    fun showDefaultLocationSettingsScreen(locationDialogManager: LocationDialogManager) {
        locationDialogManager.showRecentLocationsDialog(isSettingDefaultLocation = true) {
            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_default_location_updated), Toast.LENGTH_SHORT).show()
        }
    }

    fun showSystemSettingsScreen(weatherDisplayManager: WeatherDisplayManager, locationDialogManager: LocationDialogManager) =
        systemScreen.show(weatherDisplayManager)

    fun showWidgetsSettingsScreen() = widgetSettingsScreen.show()

    fun showWidgetCustomThemePickerScreen(widgetPrefs: WidgetPreferences, onThemeSelected: () -> Unit) =
        widgetThemePickerScreen.show(widgetPrefs, onThemeSelected)

    fun showBehaviourSettingsScreen() = behaviourScreen.show()

    fun showMenuOrganizationScreen() = menuOrganizationScreen.show()

    fun showInfoSettingsScreen() = infoScreen.show()

    fun shareProject() = projectLinks.shareProject()

    companion object {
        const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.weatherapp.libre"
        const val WEBSITE_URL = "https://www.weatherapplibre.ca"
    }
}
