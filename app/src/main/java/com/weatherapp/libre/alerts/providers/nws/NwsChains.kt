// Works out what a listing of the U.S. National Weather Service means for the alerts that the phone holds for the place: which end, and which go on in an update.
package com.weatherapp.libre.alerts.providers.nws

import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.models.isEmergency
import com.weatherapp.libre.alerts.models.level

/**
 * A listing is the whole truth for the place, so an alert that the phone holds and that is not in it is over. GlobalAlertCache
 * only adds, so such a one is returned as a Cancel. The notification belongs to the chain, whose key is given here: an update
 * gets the key of the alert that it follows, and with it the notification, which the sync replaces silently unless the update
 * is more serious. The cache joins no alerts of this service by their references, because two in force may name the same one.
 */
internal object NwsChains {

    /**
     * The alerts to return for those [inForce] by the listing and those that the phone [held] before it. When the listing
     * could not be read in full ([isComplete] is false), what is missing may be in force: then only what an update follows ends.
     */
    fun combine(inForce: List<NwsAlert>, held: List<UnifiedAlert>, isComplete: Boolean): List<UnifiedAlert> {
        val idsInForce = inForce.map { it.alert.id }.toSet()
        val (goingOn, gone) = held.partition { it.id in idsInForce }
        // By the id of an alert in force, what the phone holds of it: the same message, or the one that it follows.
        val before = goingOn.associateBy { it.id }.toMutableMap()
        val followed = mutableSetOf<String>()
        // What the user was told of comes first, then what was most serious: an update follows one, and the others end.
        for (old in gone.sortedWith(compareBy<UnifiedAlert> { it.isQuiet }.thenByDescending { it.level })) {
            val heir = inForce.filter { it.alert.id !in before && follows(it, old) }
                .minWithOrNull(compareBy<NwsAlert> { it.alert.isQuiet }.thenByDescending { it.alert.level }) ?: continue
            before[heir.alert.id] = old
            followed += old.id
        }
        return inForce.map { goingOnFrom(it, before[it.alert.id]) } +
            gone.filter { isComplete || it.id in followed }.map { it.copy(msgType = "Cancel") }
    }

    /**
     * [new] with the chain of [old]. One that is running out is quiet when the phone holds nothing of it that was announced: its own text says that
     * the danger has passed. That holds while the same message is listed; a later one that says that the warning goes on is announced. An
     * emergency is never quiet: the sync knows whether the user was told of it before the cache was cleared.
     */
    private fun goingOnFrom(new: NwsAlert, old: UnifiedAlert?): UnifiedAlert = new.alert.copy(
        chainKey = GlobalAlertCache.chainKeyOf(old ?: new.alert),
        isQuiet = new.alert.isQuiet || (new.isRunningOut && !new.alert.isEmergency && (old == null || old.isQuiet))
    )

    /** Whether [new] is an update of [old]. A warning is never one of a watch: it is news, and has to be heard. */
    private fun follows(new: NwsAlert, old: UnifiedAlert): Boolean =
        old.id in new.alert.references && !(new.isWarning && NwsAlertReader.isWatch(old.eventNative))
}
