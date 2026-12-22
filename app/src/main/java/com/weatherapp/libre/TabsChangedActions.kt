// What must follow when the places on the location tabs, or the number of tabs, change.
package com.weatherapp.libre

import android.content.Context
import com.weatherapp.libre.alerts.workers.AlertSyncWorker

/** Call after the changed tabs are saved: redraws the widgets and, with the user's consent, fetches the tabs' alerts at once (N-7). */
fun afterTabsChanged(context: Context) {
    WidgetSyncWorker.notifyWidgetsInvalidated(context)
    if (LocationPreferences(context).getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN) {
        AlertSyncWorker.runImmediateSync(context)
    }
}
