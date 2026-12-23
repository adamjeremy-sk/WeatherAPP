// Remembers for a few minutes the signed form of the links that a listing gave.
package com.weatherapp.libre.alerts.providers.meteoalarm

/**
 * MeteoGate signs its links: the query changes at every request and stops working after a time, the path stays.
 * A listing is kept without the queries, so this is the only place that has them. Memory only, and only for
 * [MAX_AGE_MILLIS]: long enough for every tab of the sync that made the listing, too short for the next sync
 * to use an old signature. Thread-safe.
 */
class MeteoGateLiveLinks {

    private class Entry(val signed: String, val receivedAtMillis: Long)

    private val entries = HashMap<String, Entry>()

    /** Remembers [signedLinks], received at [nowMillis], and forgets the links that are too old. */
    @Synchronized
    fun remember(signedLinks: Collection<String>, nowMillis: Long) {
        entries.values.removeAll { !isLive(it, nowMillis) }
        for (link in signedLinks) entries[pathOf(link)] = Entry(link, nowMillis)
    }

    /** The signed form of the link with this [path], or null when it was not received in the last minutes. */
    @Synchronized
    fun signed(path: String, nowMillis: Long): String? =
        entries[path]?.takeIf { isLive(it, nowMillis) }?.signed

    private fun isLive(entry: Entry, nowMillis: Long): Boolean =
        nowMillis - entry.receivedAtMillis in 0 until MAX_AGE_MILLIS

    companion object {
        const val MAX_AGE_MILLIS: Long = 10 * 60 * 1000L

        /** The process-wide links: the router makes a new provider for every tab. */
        val shared: MeteoGateLiveLinks = MeteoGateLiveLinks()

        /** A link without its query, which is what names the file behind it. */
        fun pathOf(link: String): String = link.substringBefore('?')
    }
}
