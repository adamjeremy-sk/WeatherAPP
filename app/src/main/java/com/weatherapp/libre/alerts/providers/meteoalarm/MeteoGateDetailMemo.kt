package com.weatherapp.libre.alerts.providers.meteoalarm

/**
 * Remembers fetched MeteoGate warning details in memory for a few hours, so that they are not
 * fetched again at every sync for every tab.
 *
 * A warning detail is a CAP message, and a CAP message does not change (an update is a new
 * message with its own identifier), so a detail can be used again; the time limit bounds the
 * damage if a link's content ever changed. Memory only: nothing is written to prefs or files.
 * Thread-safe: two syncs may use the same memo at the same time.
 * A memo built with [enabled] false stores nothing, so [get] always returns null.
 */
class MeteoGateDetailMemo(private val enabled: Boolean = true) {

    private class Entry(val detail: MeteoGateDetailedCap, val putAtMillis: Long)

    // Insertion order is put order: put() removes an existing key first, so the first entry is the oldest.
    private val entries = LinkedHashMap<String, Entry>()

    /** The detail put for [url] less than [MAX_AGE_MILLIS] before [nowMillis], or null. */
    @Synchronized
    fun get(url: String, nowMillis: Long): MeteoGateDetailedCap? {
        val entry = entries[url] ?: return null
        if (isExpired(entry, nowMillis)) {
            entries.remove(url)
            return null
        }
        return entry.detail
    }

    /** Remembers [detail] for [url]; drops expired entries, then the oldest ones beyond [MAX_ENTRIES]. */
    @Synchronized
    fun put(url: String, detail: MeteoGateDetailedCap, nowMillis: Long) {
        if (!enabled) return
        entries.remove(url)
        entries[url] = Entry(detail, nowMillis)

        val oldestFirst = entries.values.iterator()
        while (oldestFirst.hasNext()) {
            if (isExpired(oldestFirst.next(), nowMillis)) oldestFirst.remove() else break
        }

        val overflow = entries.values.iterator()
        while (entries.size > MAX_ENTRIES && overflow.hasNext()) {
            overflow.next()
            overflow.remove()
        }
    }

    private fun isExpired(entry: Entry, nowMillis: Long): Boolean =
        nowMillis - entry.putAtMillis >= MAX_AGE_MILLIS

    companion object {
        const val MAX_AGE_MILLIS: Long = 3 * 60 * 60 * 1000L
        const val MAX_ENTRIES: Int = 500

        /** The process-wide memo: every MeteoAlarmProvider shares it unless its caller passes another. */
        val shared: MeteoGateDetailMemo = MeteoGateDetailMemo()

        /** For callers that serve different content under one link: remembers nothing. */
        val NONE: MeteoGateDetailMemo = MeteoGateDetailMemo(enabled = false)
    }
}
