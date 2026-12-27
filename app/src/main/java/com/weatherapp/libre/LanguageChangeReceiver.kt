// Puts what the app shows outside its own screens into the new language after a change of the language: the widgets and the names of the notification channels.
package com.weatherapp.libre

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.weatherapp.libre.alerts.AlertNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Android sends ACTION_LOCALE_CHANGED after a change of the phone's language and, to the app alone, after one of the language
 * that the user chose for the app in the system settings. By then the texts and [java.util.Locale.getDefault] of the process
 * are in the new language, also when it was started for this.
 */
class LanguageChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_LOCALE_CHANGED) return
        AlertNotificationHelper.renameNotificationChannels(context)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                redrawEach(context, placedWidgetIds(context).distinct())
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
