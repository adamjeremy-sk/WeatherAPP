// Tells GlobalAlertCache which warnings are over, without ever costing it one that is in force.
package com.weatherapp.libre.alerts.providers.meteoalarm

import com.weatherapp.libre.alerts.models.UnifiedAlert
import java.time.Instant

/**
 * GlobalAlertCache only adds to what it has. It joins alerts through [UnifiedAlert.references] into chains and keeps
 * the latest of each chain, or nothing when that is a Cancel; the notification belongs to the chain. So a warning that
 * ended is named in the references of the one that follows it, which then takes over its notification (silently unless
 * it is more severe), and one that nothing follows here is sent as a Cancel. An id is named by one alert only: two
 * alerts that name the same one would be one chain, and the cache would drop the earlier. For the same reason a warning in
 * force does not name what a Cancel of the service names: that Cancel ends the message it names, not its update. Nor
 * does it name another warning in force: neither replaced the other.
 */
object MeteoGateEndings {

    /** A warning at the place: the service's id for it, its message, and when the service listed it and called it superseded. */
    class Entry(
        val alertId: String,
        val alert: UnifiedAlert,
        val message: MeteoGateDetailedCap,
        val listedMillis: Long?,
        val endedMillis: Long?
    )

    /**
     * The alerts to return for the warnings [current] in force and those that [ended]; [successors] leads from one to the
     * next. When not everything could be read ([isIncomplete]), what is missing may be the successor: then no Cancel is
     * made here and none is guessed, and the old warning stays until the next sync knows more. What is missing may also
     * be a warning that the cache holds and that names the same message as one here: so only ids that [ended] are named,
     * and none without an earlier listing ([hasEarlier]), which would show what is missing. An old warning may then stay
     * beside its update for a sync.
     */
    fun combine(
        current: List<Entry>,
        ended: List<Entry>,
        successors: Map<String, String>,
        isIncomplete: Boolean,
        hasEarlier: Boolean
    ): List<UnifiedAlert> {
        val warnings = current.filter { !isCancel(it) }
        val references = current.associateWith { it.alert.references.toMutableSet() }
        val cancelled = current.filter { isCancel(it) }.flatMap { it.alert.references }.toSet()
        val inForce = warnings.map { it.alert.id }.toSet()
        for (warning in warnings) references.getValue(warning).removeAll(cancelled + (inForce - warning.alert.id))

        val cancels = mutableListOf<UnifiedAlert>()
        for (old in ended) {
            // Sent again under another id of the service, it is not over; named by a Cancel, it is ended by that.
            if (old.alert.id in cancelled || current.any { it.alert.id == old.alert.id }) continue
            val heir = (namedHeirOf(old, warnings, successors) ?: if (isIncomplete) null else heirByKindOf(old, warnings))
                ?.takeIf { isLater(it, old) }
            for (warning in warnings) if (warning !== heir) references.getValue(warning).remove(old.alert.id)
            if (heir != null) references.getValue(heir).add(old.alert.id)
            // Without references of its own: it must not end anything else.
            else if (!isIncomplete) cancels.add(old.alert.copy(msgType = "Cancel", references = emptyList()))
        }
        separate(references)
        if (isIncomplete) {
            val over = if (hasEarlier) ended.map { it.alert.id }.toSet() else emptySet()
            for (named in references.values) named.retainAll(over)
        }
        return current.map { it.alert.copy(references = references.getValue(it).toList()) } + cancels
    }

    /** The warning that follows [old]: the one the service names, else one whose message names it. */
    private fun namedHeirOf(old: Entry, warnings: List<Entry>, successors: Map<String, String>): Entry? {
        val seen = mutableSetOf(old.alertId)
        var next = successors[old.alertId]
        while (next != null && seen.add(next)) {
            warnings.firstOrNull { it.alertId == next }?.let { return it }
            next = successors[next]
        }
        return warnings.filter { old.alert.id in it.alert.references }.maxWithOrNull(mostImportant)
    }

    /** The id at the end of the chain that leads on from [alertId]; null when the service named no successor. */
    fun lastSuccessorOf(alertId: String, successors: Map<String, String>): String? {
        val seen = mutableSetOf(alertId)
        var last = alertId
        while (true) last = successors[last]?.takeIf(seen::add) ?: break
        return last.takeIf { it != alertId }
    }

    /**
     * The service may name a warning that was itself replaced and is not listed any more. Then the only later warning of
     * the same kind and sender follows [old], if it was listed when [old] ended, not before, and starts by its expiry.
     */
    private fun heirByKindOf(old: Entry, warnings: List<Entry>): Entry? {
        val kind = kindOf(old) ?: return null
        val endedAt = old.endedMillis ?: return null
        val expiry = MeteoGateReplacements.instantOf(old.alert.expires) ?: Instant.MAX
        return warnings.singleOrNull { new ->
            kindOf(new) == kind && new.message.sender == old.message.sender && isLater(new, old) &&
                new.listedMillis != null && new.listedMillis >= endedAt - LISTED_TOGETHER_MILLIS &&
                (MeteoGateReplacements.instantOf(new.alert.onset) ?: Instant.MIN) <= expiry
        }
    }

    /** Leaves an id that several alerts name to the most severe of them. */
    private fun separate(references: Map<Entry, MutableSet<String>>) {
        val warnings = references.filterKeys { !isCancel(it) }
        for (id in warnings.values.flatten().toSet()) {
            val naming = warnings.filterValues { id in it }.keys
            if (naming.size < 2) continue
            val first = naming.maxWith(mostImportant)
            for (entry in naming) if (entry !== first) warnings.getValue(entry).remove(id)
        }
    }

    /** The service lists a new warning and marks the old one within seconds, in either order. */
    private const val LISTED_TOGETHER_MILLIS = 2 * 60_000L

    private val mostImportant: Comparator<Entry> =
        compareBy<Entry> { it.alert.severity.ordinal }.thenBy(nullsFirst()) { MeteoGateReplacements.sentAt(it.message) }

    private fun isLater(newer: Entry, older: Entry): Boolean = MeteoGateReplacements.isLater(newer.message, older.message)

    private fun isCancel(entry: Entry): Boolean = entry.alert.msgType.equals("Cancel", ignoreCase = true)

    /** The kind of danger, such as "9; avalanches". */
    private fun kindOf(entry: Entry): String? = entry.message.info?.firstOrNull()?.parameter
        ?.firstOrNull { it.valueName.equals("awareness_type", ignoreCase = true) }?.value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
}
