// What must follow when the places on the location tabs, or the number of tabs, change.
package com.weatherapp.libre

import android.content.Context
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.charts.ChartStore

/** Call after the changed tabs are saved: syncs the widgets and, with the user's consent, fetches the tabs' alerts at once (N-7). */
fun afterTabsChanged(context: Context) {
    syncWidgetsAfterChange(context)
    val preferences = LocationPreferences(context)
    // A removed place loses the files of its charts.
    val places = (0 until preferences.getTabCount()).map(preferences::getTabLocation)
    ChartStore(context).keepOnly(places.map { it.latitude to it.longitude })
    if (preferences.getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN) {
        AlertSyncWorker.runImmediateSync(context)
    }
}
