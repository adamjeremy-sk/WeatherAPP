// Works out what a listing of the U.S. National Weather Service means for the alerts that the phone holds for the place: which end, and which go on in an update.
package com.weatherapp.libre.alerts.providers.nws

import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.UnifiedAlert

/**
 * A listing is the whole truth for the place, so an alert that the phone holds and that is not in it is over. GlobalAlertCache
 * only adds, so such a one is returned as a Cancel. The notification belongs to the chain, whose key is given here: an update
 * gets the key of the alert that it follows, and with it the notification, which the sync replaces silently unless the update
 * is more severe. The cache joins no alerts of this service by their references, because two in force may name the same one.
 */
internal object NwsChains {

    /**
     * At the end of the key of a chain that has come to the highest damage threat. The rise to it begins a chain, so it sounds: a Tornado Warning
     * is of the highest severity from the start. The key says it, because the cache keeps no damage threat; it stays when the threat falls.
     */
    private const val HIGHEST_THREAT = "#highest-threat"

    /**
     * The alerts to return for those [inForce] by the listing and those that the phone [held] before it. When the listing
     * could not be read in full ([isComplete] is false), what is missing may be in force: then only what an update follows ends.
     */
    fun combine(inForce: List<NwsAlert>, held: List<UnifiedAlert>, isComplete: Boolean): List<UnifiedAlert> {
        val idsInForce = inForce.map { it.alert.id }.toSet()
        val (goingOn, gone) = held.partition { it.id in idsInForce }
        val keys = goingOn.associate { it.id to GlobalAlertCache.chainKeyOf(it) }.toMutableMap()
        val followed = mutableSetOf<String>()
        // What the user was told of comes first, then what was most severe: an update follows one, and the others end.
        for (old in gone.sortedWith(compareBy<UnifiedAlert> { it.isQuiet }.thenByDescending { it.severity })) {
            val heir = inForce.filter { it.alert.id !in keys && follows(it, old) }
                .minWithOrNull(compareBy<NwsAlert> { it.alert.isQuiet }.thenByDescending { it.alert.severity }) ?: continue
            keys[heir.alert.id] = keyFor(heir, GlobalAlertCache.chainKeyOf(old))
            followed += old.id
        }
        return inForce.map { it.alert.copy(chainKey = keys[it.alert.id] ?: keyFor(it, it.alert.id)) } +
            gone.filter { isComplete || it.id in followed }.map { it.copy(msgType = "Cancel") }
    }

    private fun keyFor(alert: NwsAlert, key: String): String =
        if (alert.isHighestThreat && !key.endsWith(HIGHEST_THREAT)) key + HIGHEST_THREAT else key

    /** Whether [new] is an update of [old]. A warning is never one of a watch: it is news, and has to be heard. */
    private fun follows(new: NwsAlert, old: UnifiedAlert): Boolean =
        old.id in new.alert.references && !(new.isWarning && NwsAlertReader.isWatch(old.eventNative))
}
