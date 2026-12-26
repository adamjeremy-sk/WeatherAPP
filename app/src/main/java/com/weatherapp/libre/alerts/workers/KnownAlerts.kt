// What the user has already been told about, on its way from a cleared alert cache to the next sync as WorkManager input data (N-8).
package com.weatherapp.libre.alerts.workers

import androidx.work.Data
import androidx.work.workDataOf
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.levelOf
import java.time.Instant

/**
 * An alert the user was told about: its [severity], its expiry in epoch seconds, null when it has none that can be read, and whether it was
 * an emergency of the U.S. National Weather Service.
 */
data class KnownAlert(val severity: AlertSeverity, val expiresAt: Long?, val isEmergency: Boolean = false) {
    internal val level: Int get() = levelOf(severity, isEmergency)

    fun isActive(now: Instant): Boolean = expiresAt == null || expiresAt > now.epochSecond
}

internal object KnownAlerts {

    const val KEY = "known_alerts"

    /** WorkManager refuses input data over 10,240 bytes (Data.MAX_DATA_BYTES); the rest is room for its own overhead. */
    private const val MAX_BYTES = 8_000

    private const val PLACE = "PLACE:"

    /** Follows the severity of an emergency, as in "RED!:expiry:id". */
    private const val EMERGENCY = "!"

    /**
     * [known], by place and then by alert id, as input data: "PLACE:cacheKey", then a "SEVERITY:expiry:id" for each
     * alert known there, and so on. When not all fit in [MAX_BYTES], the last alerts of every place are dropped.
     */
    fun toInput(known: Map<String, Map<String, KnownAlert>>): Data {
        val placesCounted = mutableSetOf<String>()
        var bytes = 0
        val entries = known
            .flatMap { (place, alerts) ->
                alerts.entries.mapIndexed { i, (id, alert) ->
                    Triple(i, place, "${alert.severity.name}${if (alert.isEmergency) EMERGENCY else ""}:${alert.expiresAt ?: ""}:$id")
                }
            }
            .sortedBy { (i, _, _) -> i }
            .takeWhile { (_, place, entry) ->
                if (placesCounted.add(place)) bytes += serializedSize(PLACE + place)
                bytes += serializedSize(entry)
                bytes <= MAX_BYTES
            }
            .groupBy({ (_, place, _) -> place }, { (_, _, entry) -> entry })
            .flatMap { (place, alerts) -> listOf(PLACE + place) + alerts }
        return workDataOf(KEY to entries.toTypedArray())
    }

    /** Bytes of [text] in WorkManager's input data: Java's modified UTF-8, a type byte and two length bytes. */
    private fun serializedSize(text: String): Int =
        3 + text.count() + text.count { it == '\u0000' || it > '\u007F' } + text.count { it > '\u07FF' }

    /** Reads what [toInput] wrote; an entry that is malformed or has no place before it is skipped. */
    fun fromInput(input: Data): Map<String, Map<String, KnownAlert>> {
        val entries: Array<out String?> = input.getStringArray(KEY) ?: return emptyMap()
        val known = mutableMapOf<String, MutableMap<String, KnownAlert>>()
        var place = ""
        for (entry in entries.filterNotNull()) {
            if (entry.startsWith(PLACE)) {
                place = entry.removePrefix(PLACE)
            } else if (place.isNotEmpty()) {
                parse(entry)?.let { (id, alert) -> known.getOrPut(place) { mutableMapOf() }[id] = alert }
            }
        }
        return known
    }

    private fun parse(entry: String): Pair<String, KnownAlert>? {
        // At most three parts, so an id keeps its own colons.
        val parts = entry.split(':', limit = 3)
        if (parts.size < 3 || parts[2].isEmpty()) return null
        val severity = AlertSeverity.entries.find { it.name == parts[0].removeSuffix(EMERGENCY) } ?: return null
        val expiresAt = if (parts[1].isEmpty()) null else parts[1].toLongOrNull() ?: return null
        return parts[2] to KnownAlert(severity, expiresAt, isEmergency = parts[0].endsWith(EMERGENCY))
    }
}
