// Gives the cached warnings their notifications back after a restart of the phone, which drops them all (N-27).
package com.weatherapp.libre.alerts.workers

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.cache.GlobalAlertCache

internal object RestartNotifications {

    private const val TAG = "RestartNotifications"

    /**
     * The last boot count that was dealt with, in the alert cache's file. Clearing the cache keeps it: without it, the
     * first sync after a restart would count as a first run, and a warning cached since the clear would stay away.
     */
    private const val KEY_BOOT_COUNT = "alert_notifications_boot_count"

    /**
     * Once per restart, posts every active cached alert of the current tabs silently; one that was dismissed on the
     * banner too, since a dismissal leaves the notification alone. Without a stored count there is nothing to compare
     * [bootCount] with, so it is only stored. When [bootCount] is null, nothing happens. A
     * restart while notifications cannot be shown is left for the first sync after the user allows them.
     */
    fun run(context: Context, prefs: LocationPreferences, bootCount: Int? = readBootCount(context)) {
        if (bootCount == null) return
        val cachePrefs = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
        val storedCount = if (cachePrefs.contains(KEY_BOOT_COUNT)) cachePrefs.getInt(KEY_BOOT_COUNT, bootCount) else null
        if (storedCount == bootCount) return

        if (storedCount != null) {
            if (!canShowNotifications(context)) return
            val places = (0 until prefs.getTabCount()).map { prefs.getTabLocation(it) }.distinctBy { GlobalAlertCache.cacheKey(it) }
            for (loc in places) {
                for (alert in GlobalAlertCache.readAlertsForLocation(context, loc)) {
                    AlertNotificationHelper.postUnifiedAlertNotification(context, alert, loc, isTestFixture = alert.isTest, silent = true)
                }
            }
        }
        // On the disk before the sync goes on: a count that is lost would bring back what the user swipes away from here on.
        cachePrefs.edit().putInt(KEY_BOOT_COUNT, bootCount).commit()
    }

    private fun canShowNotifications(context: Context): Boolean {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return notificationManager.areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    /** How often the phone has started, or null when that cannot be read. */
    private fun readBootCount(context: Context): Int? =
        try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
        } catch (e: Exception) {
            Log.w(TAG, "Boot count not readable (${e.javaClass.simpleName})")
            null
        }
}
