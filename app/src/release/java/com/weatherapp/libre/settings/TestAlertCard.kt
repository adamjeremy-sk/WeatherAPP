// The test alerts card of the weather alerts screen, in release builds: there are no test alerts, so it stays hidden.
package com.weatherapp.libre.settings

import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.databinding.DialogAlertsSettingsBinding

@Suppress("UNUSED_PARAMETER") // The signature is the debug build's.
internal fun setUpTestAlertCard(
    activity: AppCompatActivity,
    locationPreferences: LocationPreferences,
    dialogBinding: DialogAlertsSettingsBinding
) {
    dialogBinding.cardTestAlert.visibility = View.GONE
}
