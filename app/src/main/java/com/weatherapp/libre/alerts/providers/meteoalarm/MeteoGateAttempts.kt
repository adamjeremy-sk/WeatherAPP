// Remembers for a few minutes a full listing that could not be completed, so that the other tabs of the sync do not repeat it.
package com.weatherapp.libre.alerts.providers.meteoalarm

/** Memory only. A complete listing is kept in a file and needs no entry here. Thread-safe. */
class MeteoGateAttempts {

    private class Entry(val result: MeteoGateCountryListings.Current, val atMillis: Long, val validMillis: Long)

    private val entries = HashMap<String, Entry>()

    /** Remembers [result] from [atMillis] on, for [validMillis]. */
    @Synchronized
    fun remember(country: String, result: MeteoGateCountryListings.Current, atMillis: Long, validMillis: Long) {
        entries[country] = Entry(result, atMillis, validMillis)
    }

    /** Gives the last attempt for [country], if any, the [listing] with what a tab has fetched since. */
    @Synchronized
    fun update(country: String, listing: MeteoGateListing) {
        val entry = entries[country] ?: return
        val result = with(entry.result) { MeteoGateCountryListings.Current(listing, failure, isFull, hasEarlier) }
        entries[country] = Entry(result, entry.atMillis, entry.validMillis)
    }

    /** What the last attempt for [country] gave, when it is still valid. */
    @Synchronized
    fun recent(country: String, nowMillis: Long): MeteoGateCountryListings.Current? =
        entries[country]?.takeIf { nowMillis - it.atMillis in 0 until it.validMillis }?.result

    companion object {
        /** The process-wide attempts: the router makes a new provider for every tab. */
        val shared: MeteoGateAttempts = MeteoGateAttempts()
    }
}
