// Android's permission to show notifications: asks for it, tells whether they can be shown, and has missed warnings announced once they can.
package com.weatherapp.libre.alerts

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.workers.AlertSyncWorker
import com.weatherapp.libre.alerts.workers.MissedNotifications

object NotificationPermission {

    private const val REQUEST_CODE = 101

    /** Whether a notification of the app would be shown: the permission is given and the app's notifications are not switched off. */
    fun canShowNotifications(context: Context): Boolean {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return notificationManager.areNotificationsEnabled() && isGranted(context)
    }

    private fun isGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Shows Android's question, unless the permission is given; the main screen hands the answer to [onAnswer]. */
    fun askIfMissing(activity: Activity) {
        if (!isGranted(activity)) activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_CODE)
    }

    /** Starts a sync when the answer is Allow: one that ran behind the question could not show what it found. */
    fun onAnswer(context: Context, permissions: Array<out String>, grantResults: IntArray) {
        val answer = grantResults.getOrNull(permissions.indexOf(Manifest.permission.POST_NOTIFICATIONS))
        if (answer == PackageManager.PERMISSION_GRANTED && areAlertsOn(context)) AlertSyncWorker.runCatchUpSync(context)
    }

    /** For the app coming to the front, such as from Android's settings: starts a sync when a warning may have been missed. */
    fun onAppInFront(context: Context) {
        if (MissedNotifications.areMarked(context) && canShowNotifications(context) && areAlertsOn(context)) {
            AlertSyncWorker.runCatchUpSync(context)
        }
    }

    private fun areAlertsOn(context: Context): Boolean =
        LocationPreferences(context).getAlertConsentState() == LocationPreferences.ALERT_CONSENT_OPT_IN
}
