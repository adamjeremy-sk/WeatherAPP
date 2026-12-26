// The entries of the test alerts menu, in debug builds, that inject an alert of the U.S. National Weather Service.
package com.weatherapp.libre.settings

import android.view.Menu
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.NwsTestHarness
import kotlinx.coroutines.launch

/** Numbers and places of the entries, after those of the other services. */
private const val FIRST_ITEM = 100

internal fun addNwsTestAlertItems(menu: Menu, activity: AppCompatActivity, locationPreferences: LocationPreferences) {
    for (fixture in NwsTestHarness.Fixture.entries) {
        val number = FIRST_ITEM + fixture.ordinal
        menu.add(1, number, number, fixture.displayName).setOnMenuItemClickListener {
            inject(fixture, activity, locationPreferences)
            true
        }
    }
}

private fun inject(fixture: NwsTestHarness.Fixture, activity: AppCompatActivity, locationPreferences: LocationPreferences) {
    val screen = activity as? MainActivity
    val tabs = (0 until locationPreferences.getTabCount()).map { locationPreferences.getTabLocation(it) }
    activity.lifecycleScope.launch {
        val injected = NwsTestHarness.inject(activity.applicationContext, fixture, tabs, screen?.weatherDisplayManager?.locationTimezone)
        if (injected.isNotEmpty() && screen != null) screen.alertBannerManager.updateAlertBanner(screen.weatherDisplayManager.currentLocation)
        val message = if (injected.isNotEmpty()) R.string.toast_test_alert_injected else R.string.toast_test_alert_failed
        Toast.makeText(activity.applicationContext, activity.getString(message, fixture.displayName), Toast.LENGTH_SHORT).show()
    }
}
