package com.weatherapp.libre.alerts.cache

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.Keep
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.annotations.SerializedName
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.AlertTime
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import java.time.Instant
import java.util.Locale

class AlertSeverityTypeAdapter : TypeAdapter<AlertSeverity>() {
    override fun write(out: JsonWriter, value: AlertSeverity?) {
        if (value == null) {
            out.nullValue()
        } else {
            out.value(value.name)
        }
    }

    override fun read(`in`: JsonReader): AlertSeverity {
        if (`in`.peek() == JsonToken.NULL) {
            `in`.nextNull()
            return AlertSeverity.UNKNOWN
        }
        val str = `in`.nextString()
        return try {
            AlertSeverity.valueOf(str.uppercase(Locale.US))
        } catch (e: Exception) {
            AlertSeverity.UNKNOWN
        }
    }
}

object GlobalAlertCache {
    internal const val PREFS_NAME = "global_alert_cache_prefs"
    internal const val ENTRY_PREFIX = "global_alerts_loc_" // Of every alert entry's key; other keys of the file hold no alerts.
    private const val TAG = "GlobalAlertCache"

    /** Guards every read-merge-write of the cache, so that two writers never overwrite each other (C-L7). */
    private val lock = Any()

    private val gson = GsonBuilder()
        .registerTypeAdapter(AlertSeverity::class.java, AlertSeverityTypeAdapter())
        .create()

    @Keep
    data class CacheEntry(
        @SerializedName("alerts") val alerts: List<UnifiedAlert> = emptyList()
    )

    fun cacheKey(location: LocationItem): String {
        return String.format(Locale.US, "${ENTRY_PREFIX}%.4f_%.4f", location.latitude, location.longitude)
    }

    /** Stable key for a chain: the alert's own chainKey if present, else its id. */
    fun chainKeyOf(alert: UnifiedAlert): String = alert.chainKey ?: alert.id

    private fun reconcile(
        existingAlerts: List<UnifiedAlert>,
        newAlerts: List<UnifiedAlert>
    ): List<UnifiedAlert> {
        // 1. Pool = existing + new, de-duplicated by id (a duplicate id keeps the newAlerts copy,
        //    preserving any existing non-null chainKey if the new alert has none).
        val poolById = LinkedHashMap<String, UnifiedAlert>()
        for (alert in existingAlerts) poolById[alert.id] = alert
        for (alert in newAlerts) {
            val existing = poolById[alert.id]
            if (existing?.chainKey != null && alert.chainKey == null) {
                poolById[alert.id] = alert.copy(chainKey = existing.chainKey)
            } else {
                poolById[alert.id] = alert
            }
        }
        val pool = poolById.values.toList()
        if (pool.isEmpty()) return emptyList()

        // 2. Union-find over pool ids plus every referenced id. Referenced ids that are not
        //    present in the pool still act as nodes, so two messages that reference the same
        //    absent original land in the same chain.
        val parent = HashMap<String, String>()
        fun find(node: String): String {
            var root = node
            while (true) {
                val rootParent = parent[root]
                if (rootParent == null || rootParent == root) return root
                root = rootParent
            }
        }
        fun union(a: String, b: String) {
            parent.putIfAbsent(a, a)
            parent.putIfAbsent(b, b)
            val rootA = find(a)
            val rootB = find(b)
            if (rootA != rootB) parent[rootA] = rootB
        }
        val newIds = newAlerts.map { it.id }.toSet()
        for (alert in pool) {
            parent.putIfAbsent(alert.id, alert.id)
            // Two alerts of the NWS in force may name the same message, so its provider gives an update the chain key itself.
            if (alert.source == AlertSource.NWS) continue
            // MeteoGate's new alerts name what they follow, each id once. A cached copy that also names one of a message
            // that is not here would join two warnings that are both in force; ECCC's chains need those names.
            val isOldCopy = alert.source == AlertSource.METEOALARM && alert.id !in newIds
            for (refId in alert.references) if (!isOldCopy || refId in newIds) union(alert.id, refId)
        }

        val chains = HashMap<String, MutableList<UnifiedAlert>>()
        for (alert in pool) {
            chains.getOrPut(find(alert.id)) { mutableListOf() }.add(alert)
        }

        // 3-5. Pick the winner per chain; drop the whole chain when the winner is a Cancel.
        val kept = mutableListOf<UnifiedAlert>()
        for (chain in chains.values) {
            val winner = chain.maxWith { a, b -> compareChainWinners(a, b) }
            if (winner.msgType.equals("cancel", ignoreCase = true)) continue
            // Stable chain key: the smallest non-null chainKey among the chain's pool members,
            // else the winner's id. Stays constant as the winning message changes across Updates.
            val key = chain.mapNotNull { it.chainKey }.minOrNull() ?: winner.id
            kept.add(winner.copy(chainKey = key))
        }
        return kept
    }

    private fun sentEpochMillis(alert: UnifiedAlert): Long? = try {
        AlertTime.parseOrNull(alert.sent)?.toEpochMilli()
    } catch (_: ArithmeticException) {
        null // A year too far away for milliseconds in a Long counts as unreadable.
    }

    private fun msgTypeRank(alert: UnifiedAlert): Int {
        return when (alert.msgType.lowercase(Locale.US)) {
            "cancel" -> 2
            "update" -> 1
            else -> 0
        }
    }

    private fun compareChainWinners(a: UnifiedAlert, b: UnifiedAlert): Int {
        val aSent = sentEpochMillis(a)
        val bSent = sentEpochMillis(b)
        if (aSent != null && bSent != null && aSent != bSent) {
            return aSent.compareTo(bSent)
        }
        return msgTypeRank(a).compareTo(msgTypeRank(b))
    }

    internal fun isAlertActive(expiresStr: String?, now: Instant): Boolean =
        AlertTime.parseOrNull(expiresStr)?.isAfter(now) ?: true // Keep alert if it has no expiry or parsing fails

    /** A location's alerts around one write: all those stored [before] it, and the active ones stored [after] it. */
    data class WriteResult(val before: List<UnifiedAlert>, val after: List<UnifiedAlert>)

    /** Merges [alerts] into [location]'s entry. The result is read under the lock, so no clear or other write comes between. */
    fun writeAlertsForLocation(context: Context, location: LocationItem, alerts: List<UnifiedAlert>): WriteResult = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = cacheKey(location)

        // Read existing alerts for this location (expired ones too, as before; a corrupt entry counts as none)
        val existingAlerts = readEntry(prefs, key) ?: emptyList()

        // Reconcile new alerts with existing ones
        val reconciledAlerts = reconcile(existingAlerts, alerts)

        // Filter out expired alerts using AlertTime.parseOrNull
        val now = Instant.now()
        val activeAlerts = reconciledAlerts.filter { alert ->
            isAlertActive(alert.expires, now)
        }

        val cacheEntry = CacheEntry(activeAlerts)
        prefs.edit().putString(key, gson.toJson(cacheEntry)).apply()
        WriteResult(existingAlerts, activeAlerts)
    }

    /** The alerts cached for [location] that are active at [now]; a corrupt entry reads as no alerts. */
    fun readAlertsForLocation(context: Context, location: LocationItem, now: Instant = Instant.now()): List<UnifiedAlert> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alerts = readEntry(prefs, cacheKey(location)) ?: emptyList()
        return alerts.filter { alert -> isAlertActive(alert.expires, now) }
    }

    /** The earliest expiry after [now] among [location]'s cached alerts, or null; an alert without a readable expiry has none. */
    fun nextExpiry(context: Context, location: LocationItem, now: Instant = Instant.now()): Instant? =
        readAlertsForLocation(context, location, now).mapNotNull { alert -> AlertTime.parseOrNull(alert.expires) }.minOrNull()

    /** Whether [key] has an entry that can be read, so that what it holds is known. */
    fun hasReadableEntry(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.contains(key) && readEntry(prefs, key) != null
    }

    /** The ids of the alerts stored under every location's key, expired ones too; null for an entry that is corrupt. */
    fun storedIds(context: Context): Map<String, Set<String>?> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.all.keys.filter { it.startsWith(ENTRY_PREFIX) }.associateWith { key -> readEntry(prefs, key)?.map { it.id }?.toSet() }
    }

    /** Removes every location's entry whose key is not in [keepKeys]; they are gone from the disk too when this returns. */
    fun removeEntriesExcept(context: Context, keepKeys: Set<String>): Unit = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(ENTRY_PREFIX) && it !in keepKeys }.forEach { editor.remove(it) }
        editor.commit()
    }

    /** Every alert stored under [key], expired or not: empty when there is no entry, null when the entry is corrupt. */
    private fun readEntry(prefs: SharedPreferences, key: String): List<UnifiedAlert>? {
        return try {
            val json = prefs.getString(key, null)
            if (json != null) {
                val cacheEntry = gson.fromJson(json, CacheEntry::class.java)
                val alerts = cacheEntry?.alerts ?: emptyList()
                alerts.map { alert ->
                    alert.copy(
                        msgType = (alert.msgType as String?) ?: "Alert", // Gson: null in JSON written before the field
                        references = (alert.references as List<String>?) ?: emptyList() // Gson: the same
                    )
                }
            } else emptyList()
        } catch (e: Exception) {
            // The key holds the coordinates, so the log names neither the key nor anything from the entry.
            Log.w(TAG, "Corrupt alert cache entry read as no alerts (${e.javaClass.simpleName})")
            null
        }
    }

    /**
     * Removes from [location]'s entry the alerts expired at [now], writes the rest back (or removes the key when none
     * is left) and returns the removed alerts. A missing or corrupt entry returns an empty list; a corrupt one is removed.
     */
    fun removeExpiredForLocation(context: Context, location: LocationItem, now: Instant = Instant.now()): List<UnifiedAlert> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = cacheKey(location)
        synchronized(lock) {
            if (!prefs.contains(key)) return emptyList()
            val stored = readEntry(prefs, key) ?: emptyList()
            val (active, expired) = stored.partition { alert -> isAlertActive(alert.expires, now) }
            if (active.isEmpty()) {
                prefs.edit().remove(key).apply()
            } else if (expired.isNotEmpty()) {
                prefs.edit().putString(key, gson.toJson(CacheEntry(active))).apply()
            }
            return expired
        }
    }

    fun clearExpiredAlerts(context: Context) = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val allKeys = prefs.all.keys
        val now = Instant.now()

        val expiredKeys = allKeys.filter { key ->
            key.startsWith(ENTRY_PREFIX)
        }

        for (key in expiredKeys) {
            // Each key on its own: a corrupt entry reads as null, is removed below, and the other keys are still cleaned.
            val filteredAlerts = readEntry(prefs, key)?.filter { alert ->
                isAlertActive(alert.expires, now)
            } ?: emptyList()

            if (filteredAlerts.isEmpty()) {
                prefs.edit().remove(key).apply()
            } else {
                prefs.edit().putString(key, gson.toJson(CacheEntry(filteredAlerts))).apply()
            }
        }
    }

    /**
     * Removes every alert entry; other keys stay. Before that, [beforeClear] gets its key with its alerts, expired ones
     * too, unless it is corrupt. All under the lock, so that no alert is written between the reading and the clearing.
     */
    fun clearAll(context: Context, beforeClear: (key: String, alerts: List<UnifiedAlert>) -> Unit = { _, _ -> }) = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val entryKeys = prefs.all.keys.filter { it.startsWith(ENTRY_PREFIX) }
        for (key in entryKeys) {
            readEntry(prefs, key)?.let { alerts -> beforeClear(key, alerts) }
        }
        val editor = prefs.edit()
        entryKeys.forEach { editor.remove(it) }
        editor.apply()
    }
}
