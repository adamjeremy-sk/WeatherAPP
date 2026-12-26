// Remembers that a sync could not show notifications, and announces the cached warnings in the first sync that can (audit H2).
package com.weatherapp.libre.alerts.workers

import android.content.Context
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.NotificationPermission
import com.weatherapp.libre.alerts.cache.GlobalAlertCache

internal object MissedNotifications {

    /** In the alert cache's file, next to the boot count; clearing the cache keeps it, and it is there only while it is true. */
    private const val KEY_MISSED = "alert_notifications_missed"

    private fun preferences(context: Context) = context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)

    fun areMarked(context: Context): Boolean = preferences(context).getBoolean(KEY_MISSED, false)

    /**
     * Whether the sync that begins now can show notifications; when not, that is remembered. The answer holds for the
     * whole sync: with a permission given halfway, some warnings would sound now and all of them in the next sync.
     */
    fun canShowOrMarks(context: Context): Boolean {
        if (NotificationPermission.canShowNotifications(context)) return true
        if (!areMarked(context)) preferences(context).edit().putBoolean(KEY_MISSED, true).commit()
        // Asked again: whoever gave the permission before the mark was there started no sync for it.
        return NotificationPermission.canShowNotifications(context)
    }

    /**
     * At the end of a sync that began with the mark: posts with sound every active cached alert of the current tabs that
     * is not quiet and was not dismissed, those that are new in this sync too, which has posted them silently. They are not logged, which
     * the sync that cached them did. At the end, so that what has ended stays silent. The mark goes, unless nothing was
     * announced and [everyFetchFailed]: after a clear of the cache, the warnings may still be missing from it.
     *
     * Accepted, as one mark cannot tell the warnings apart:
     * - a warning that was heard sounds once more when the cache was cleared and the fetch of its place fails while another
     *   place succeeds;
     * - a dismissed warning comes back after the cache was cleared: silently, or with sound when the fetch of its place fails
     *   or alerts were off at the clear;
     * - when notifications are switched off and on again between two syncs, only the banner is left, as nothing was marked;
     * - a warning that was heard before notifications were switched off is heard once more.
     */
    fun announce(context: Context, prefs: LocationPreferences, everyFetchFailed: Boolean) {
        if (!areMarked(context) || !NotificationPermission.canShowNotifications(context)) return
        val places = (0 until prefs.getTabCount()).map { prefs.getTabLocation(it) }.distinctBy { GlobalAlertCache.cacheKey(it) }
        var hasAnnounced = false
        for (loc in places) {
            for (alert in GlobalAlertCache.readAlertsForLocation(context, loc)) {
                if (alert.isQuiet || prefs.isAlertDismissed(alert.id, loc)) continue
                AlertNotificationHelper.postUnifiedAlertNotification(context, alert, loc, isTestFixture = alert.isTest)
                hasAnnounced = true
            }
        }
        if (everyFetchFailed && !hasAnnounced) return
        // On the disk at once: a mark that comes back would make every warning sound a second time.
        preferences(context).edit().remove(KEY_MISSED).commit()
    }
}
