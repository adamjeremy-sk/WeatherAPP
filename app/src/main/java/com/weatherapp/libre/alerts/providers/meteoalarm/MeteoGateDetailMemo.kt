package com.weatherapp.libre.alerts.providers.meteoalarm

/**
 * Remembers fetched MeteoGate files, warning details and area shapes, in memory for a few hours, so
 * that they are not fetched again at every sync for every tab.
 *
 * A warning detail is a CAP message, and a CAP message does not change (an update is a new
 * message with its own identifier), so a detail can be used again; the time limit bounds the
 * damage if a link's content ever changed. Memory only: nothing is written to prefs or files.
 * A file is known by its link without the query: the query is a signature, new at every request.
 * Thread-safe: two syncs may use the same memo at the same time.
 * A memo built with [enabled] false stores nothing, so [get] and [getShape] always return null.
 */
class MeteoGateDetailMemo(private val enabled: Boolean = true) {

    private val details = AgedFiles<MeteoGateDetailedCap>()
    private val shapes = AgedFiles<MeteoGateGeometry>()

    /** The detail put for [url] less than [MAX_AGE_MILLIS] before [nowMillis], or null. */
    @Synchronized
    fun get(url: String, nowMillis: Long): MeteoGateDetailedCap? = details.get(url, nowMillis)

    /** Remembers [detail] for [url]; drops expired entries, then the oldest ones beyond [MAX_ENTRIES]. */
    @Synchronized
    fun put(url: String, detail: MeteoGateDetailedCap, nowMillis: Long) {
        if (enabled) details.put(url, detail, nowMillis)
    }

    /** The shape put for [url], under the rules of [get]. */
    @Synchronized
    fun getShape(url: String, nowMillis: Long): MeteoGateGeometry? = shapes.get(url, nowMillis)

    /** Remembers [shape] for [url], under the rules of [put]; shapes and details are counted apart. */
    @Synchronized
    fun putShape(url: String, shape: MeteoGateGeometry, nowMillis: Long) {
        if (enabled) shapes.put(url, shape, nowMillis)
    }

    /** Files of one kind by link, with the time and size limits of the memo. */
    private class AgedFiles<T> {

        private inner class Entry(val file: T, val putAtMillis: Long)

        // Insertion order is put order: put() removes an existing key first, so the first entry is the oldest.
        private val entries = LinkedHashMap<String, Entry>()

        fun get(url: String, nowMillis: Long): T? {
            val path = MeteoGateLiveLinks.pathOf(url)
            val entry = entries[path] ?: return null
            if (isExpired(entry, nowMillis)) {
                entries.remove(path)
                return null
            }
            return entry.file
        }

        fun put(url: String, file: T, nowMillis: Long) {
            val path = MeteoGateLiveLinks.pathOf(url)
            entries.remove(path)
            entries[path] = Entry(file, nowMillis)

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
    }

    companion object {
        const val MAX_AGE_MILLIS: Long = 3 * 60 * 60 * 1000L
        const val MAX_ENTRIES: Int = 500

        /** The process-wide memo: every MeteoAlarmProvider shares it unless its caller passes another. */
        val shared: MeteoGateDetailMemo = MeteoGateDetailMemo()

        /** For callers that serve different content under one link: remembers nothing. */
        val NONE: MeteoGateDetailMemo = MeteoGateDetailMemo(enabled = false)
    }
}
