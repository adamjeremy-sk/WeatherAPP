// Decides when a listing may leave out the green features, which are most of them and are no warnings.
package com.weatherapp.libre.alerts.providers.meteoalarm

/** CHECK: compare the filter with the unfiltered totals first. USE: filter at once. NONE: ask for everything. */
enum class MeteoGateFilterUse { CHECK, USE, NONE }

/**
 * The service's level filter takes exact spellings and leaves out a feature spelled otherwise without a word, so
 * warnings that the app does not have yet are filtered only where the totals show, in the same reading, that every feature
 * has one of the known spellings. A window of one page is not checked, because asking for all of it costs no more than
 * filtering it.
 *
 * No earlier check can vouch for a warning that was not listed then: a country's first red one, one that is listed late, or
 * one sent days before it starts, which first turns up in an older window. So a full listing checks each of its windows
 * every time, and a request for new warnings is checked too. Only warnings whose messages the app has are filtered at once.
 * One warning with a level in another spelling is enough to turn the filter off for the day.
 */
object MeteoGateLevelFilter {

    /** The levels that are warnings, as the countries spell them. */
    const val WARNINGS = "2; yellow; Moderate|2; Yellow; Moderate|3; orange; Severe|3; Orange; Severe|4; red; Extreme|4; Red; Extreme"
    const val GREEN = "1; green; Minor|1; Green; Minor"

    private val KNOWN = (WARNINGS.split('|') + GREEN.split('|')).toSet()

    private const val CHECK_AGAIN_MILLIS = 24 * 60 * 60_000L

    /** For a request that can bring a warning whose message the app does not have. */
    fun forUnknownWarnings(kept: MeteoGateListing?, nowMillis: Long): MeteoGateFilterUse =
        if (kept != null && isFresh(kept, nowMillis) && !kept.filterIsComplete) MeteoGateFilterUse.NONE else MeteoGateFilterUse.CHECK

    /** For a request of warnings whose messages the app has: their levels are known, or the filter would be off. */
    fun forKnownWarnings(kept: MeteoGateListing, nowMillis: Long): MeteoGateFilterUse =
        if (isFresh(kept, nowMillis) && kept.filterIsComplete) MeteoGateFilterUse.USE else forUnknownWarnings(kept, nowMillis)

    /** Whether the filter would have listed [message], going by every level in it. */
    fun namesLevelOf(message: MeteoGateDetailedCap): Boolean = message.info.orEmpty().all { info ->
        info.parameter?.firstOrNull { it.valueName.equals("awareness_level", ignoreCase = true) }?.value in KNOWN
    }

    /** [listing] with what a complete full listing found out: [levelsAreKnown] is false when the totals of a window did not agree. */
    fun afterFullListing(listing: MeteoGateListing, levelsAreKnown: Boolean, nowMillis: Long): MeteoGateListing {
        val isStillValid = isFresh(listing, nowMillis)
        return listing.copy(
            filterCheckedAtMillis = if (isStillValid) listing.filterCheckedAtMillis else nowMillis,
            filterIsComplete = levelsAreKnown && (listing.filterIsComplete || !isStillValid)
        )
    }

    /** [listing] after any other request: a mismatch turns the filter off at once, and nothing else is concluded. */
    fun afterPartialListing(listing: MeteoGateListing, levelsAreKnown: Boolean, nowMillis: Long): MeteoGateListing =
        if (levelsAreKnown) listing else turnedOff(listing, nowMillis)

    /** [listing] with the filter turned off until the next check. */
    fun turnedOff(listing: MeteoGateListing, nowMillis: Long): MeteoGateListing = listing.copy(
        filterCheckedAtMillis = if (isFresh(listing, nowMillis)) listing.filterCheckedAtMillis else nowMillis,
        filterIsComplete = false
    )

    private fun isFresh(kept: MeteoGateListing, nowMillis: Long): Boolean =
        nowMillis - kept.filterCheckedAtMillis in 0..CHECK_AGAIN_MILLIS
}
