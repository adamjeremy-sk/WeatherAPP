// What a finished sync takes away: alert notifications that no alert of a current tab backs, and the cache entries of places that are no longer tabs (N-18).
package com.weatherapp.libre.alerts.workers

import android.app.NotificationManager
import android.content.Context
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.UnifiedAlert

internal object StaleAlertCleanup {

    /**
     * Places are named by their [GlobalAlertCache.cacheKey]. A tab's alerts are the cached ones and this run's
     * [syncedAlerts]: when the user clears the cache just before the run posts an alert, that notification must stay.
     * When one of [failedPlaces] has no readable cache entry, its alerts are not known, and nothing is taken away.
     */
    fun run(
        context: Context,
        prefs: LocationPreferences,
        syncedAlerts: Map<String, List<UnifiedAlert>>,
        failedPlaces: Set<String>
    ) {
        if (failedPlaces.any { !GlobalAlertCache.hasReadableEntry(context, it) }) return

        val tabs = (0 until prefs.getTabCount()).map { prefs.getTabLocation(it) }.distinctBy { GlobalAlertCache.cacheKey(it) }
        val backed = tabs.flatMap { loc ->
            (GlobalAlertCache.readAlertsForLocation(context, loc) + syncedAlerts[GlobalAlertCache.cacheKey(loc)].orEmpty())
                .distinctBy { GlobalAlertCache.chainKeyOf(it) }
                .map { alert -> Triple(AlertNotificationHelper.notificationIdFor(GlobalAlertCache.chainKeyOf(alert), loc), loc, alert) }
        }

        // A former tab's alerts must be new again when the place comes back as a tab, since their notifications go below.
        // The entries go first: a process killed in between must not leave an entry without its notification.
        GlobalAlertCache.removeEntriesExcept(context, tabs.map { GlobalAlertCache.cacheKey(it) }.toSet())
        val cancelled = AlertNotificationHelper.cancelUnbackedAlertNotifications(context, backed.map { (id, _, _) -> id }.toSet())

        // 0.8.1 and older posted under the hash of the alert's id: such a notification moves to today's id, unless this
        // run has posted that one already, perhaps with sound.
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shown = notificationManager.activeNotifications.map { it.id }.toSet()
        for ((id, loc, alert) in backed) {
            if (alert.id.hashCode() in cancelled && id !in shown) {
                AlertNotificationHelper.postUnifiedAlertNotification(context, alert, loc, isTestFixture = alert.isTest, silent = true)
            }
        }
    }
}
