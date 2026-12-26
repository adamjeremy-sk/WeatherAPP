// Compares the alerts of a place after a sync with what the user was told about them before, and says which of them are news.
package com.weatherapp.libre.alerts.workers

import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.models.level

/**
 * [cached] are the alerts that the cache held before the sync, [expiredInSync] those that this sync took out of it because they had expired,
 * and [known] what the user was told before the cache was cleared (N-8). A quiet alert has no notification, so nobody was told of it.
 */
internal class ToldAlerts(cached: List<UnifiedAlert>, expiredInSync: List<UnifiedAlert>, private val known: Map<String, KnownAlert>) {

    private val previousByKey = cached.filterNot { it.isQuiet }.associateBy { GlobalAlertCache.chainKeyOf(it) }
    private val previousById = cached.filterNot { it.isQuiet }.associateBy { it.id }
    private val expired = expiredInSync.filterNot { it.isQuiet }

    /** The chains that had a notification. */
    val chainKeys: Set<String> get() = previousByKey.keys

    /** The highest level the user was told for the alert's chain at this place before the cache was cleared; null when not known (N-8). */
    private fun knownLevelOf(alert: UnifiedAlert): Int? =
        (alert.references + alert.id + GlobalAlertCache.chainKeyOf(alert)).mapNotNull { known[it]?.level }.maxOrNull()

    private fun takesOver(alert: UnifiedAlert): Boolean =
        previousByKey[GlobalAlertCache.chainKeyOf(alert)]?.let { it.id != alert.id } ?: false

    private fun hasRisen(alert: UnifiedAlert): Boolean = previousById[alert.id]?.let { alert.level > it.level } ?: false

    /**
     * Whether [alert] needs a new notification, with sound when it [isNews]. A known alert does even when a sync after the clear has cached it
     * already: the clear cancelled its notification. So does one that took over the chain of another, with whose notification it would else be
     * left, and one that is more serious now than it was cached under the same id.
     */
    fun isToPost(alert: UnifiedAlert): Boolean =
        alert.id !in previousById || takesOver(alert) || hasRisen(alert) || knownLevelOf(alert) != null

    /**
     * Whether the user has not heard of [alert], or only of something less serious. What the cache held counts more than what was known before it
     * was cleared: a sync since then has announced it, so a rise that made its sound there makes no second one.
     */
    fun isNews(alert: UnifiedAlert): Boolean {
        // An alert that was cached itself has been announced at its own level too.
        val cached = listOfNotNull(previousByKey[GlobalAlertCache.chainKeyOf(alert)], previousById[alert.id])
        // Taken out by this sync: the same alert goes on, such as with a block of the message that lasts longer. So a second period of the
        // same message comes without sound, unless it is more serious, and so does an update of the NWS, which has the chain of what it
        // follows. In this sync only: when its fetch fails, or the clean-up at its end removes the alert, the next one posts with sound.
        val told = (cached + expired.filter { goesOnIn(alert, it) }).maxOfOrNull { it.level } ?: knownLevelOf(alert)
        return told == null || alert.level > told
    }

    /** Whether [alert] is what [old] was before it expired. By the chain only for the NWS, whose provider gives an update the key of what it follows. */
    private fun goesOnIn(alert: UnifiedAlert, old: UnifiedAlert): Boolean = old.id == alert.id ||
        (alert.source == AlertSource.NWS && GlobalAlertCache.chainKeyOf(old) == GlobalAlertCache.chainKeyOf(alert))

    /** Whether the same message had another expiry, which the notification's timeout has to follow. */
    fun hasOtherExpiry(alert: UnifiedAlert): Boolean = previousById[alert.id]?.let { it.expires != alert.expires } ?: false

    /** Whether the user would read something else in the same message than before: after a change of the phone's language. */
    fun hasOtherTexts(alert: UnifiedAlert): Boolean {
        val before = previousById[alert.id] ?: return false
        return alert.eventNative != before.eventNative || alert.headline != before.headline || alert.description != before.description ||
            alert.instruction != before.instruction || alert.areaDesc != before.areaDesc
    }
}
