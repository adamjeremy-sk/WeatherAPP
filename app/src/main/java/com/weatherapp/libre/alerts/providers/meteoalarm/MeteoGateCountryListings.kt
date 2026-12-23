// Keeps the listing of each country up to date with as few requests as possible.
package com.weatherapp.libre.alerts.providers.meteoalarm

/**
 * A full listing is made when none is kept, when the kept one is older than [FULL_LISTING_MILLIS], or when its
 * clock is in the future. Otherwise only the warnings sent since the last request are asked for and added.
 */
class MeteoGateCountryListings(
    private val client: MeteoGateListingClient,
    private val store: MeteoGateListingStore,
    private val merge: MeteoGateListingMerge,
    private val attempts: MeteoGateAttempts,
    private val clock: () -> Long
) {
    /**
     * [failure] is null when [listing] is complete. [isFull] says that it was listed in full just now, so that
     * asking again gives nothing new. [hasEarlier] is false when there was no complete listing to build on, however old, so
     * that a warning missing here is not known at all.
     */
    class Current(
        val listing: MeteoGateListing,
        val failure: Exception?,
        val isFull: Boolean,
        val hasEarlier: Boolean = true
    )

    /** The listing of [country] at [nowMillis]. A listing requested in the last minutes, by another tab, is used as it is. */
    suspend fun current(country: String, nowMillis: Long): Current {
        val kept = store.read(country)
        if (kept == null || !isUsable(kept, nowMillis)) return listInFull(country, nowMillis, kept)
        if (nowMillis - kept.requestedAtMillis < SHARED_MILLIS) return Current(kept, null, isFull = false)

        val isLongReach = nowMillis - kept.longReachAtMillis >= LONG_OVERLAP_MILLIS
        return askForNew(country, kept.copy(recheckBeforeMillis = 0L, recheckedMillis = emptyList()), isLongReach, nowMillis)
    }

    /**
     * Makes the request with the long reach at once when a warning that ended at the place names a successor that the listing
     * does not have, or the place would be without either until the next such request. Null when there is none, or when a
     * request reached back that far since the end: so one that is never listed, such as a green update that is over when it
     * is sent, is asked for once, also after a restart. After a failure the next sync asks again.
     */
    suspend fun seekSuccessors(country: String, checked: MeteoGateLocationCheck.Result, nowMillis: Long): Current? {
        val listing = checked.listing
        val listed = listing.areas.map { it.alertId }.toSet()
        val isOneMissing = checked.ended.any { old ->
            val endedAt = old.areas.mapNotNull { it.endedMillis }.maxOrNull()
            val successor = MeteoGateEndings.lastSuccessorOf(old.alertId, checked.successors)
            endedAt != null && endedAt > listing.longReachAtMillis && successor != null && successor !in listed
        }
        return if (isOneMissing) askForNew(country, listing, isLongReach = true, nowMillis) else null
    }

    /** Adds to [kept] what was sent since the last request, and with [isLongReach] what was listed late; what [recheck] did in this sync still counts. */
    private suspend fun askForNew(country: String, kept: MeteoGateListing, isLongReach: Boolean, nowMillis: Long): Current {
        val since =
            if (isLongReach) minOf(kept.longReachAtMillis, kept.requestedAtMillis) - LONG_OVERLAP_MILLIS
            else kept.requestedAtMillis - OVERLAP_MILLIS
        val filter = MeteoGateLevelFilter.forUnknownWarnings(kept, nowMillis)
        val window = MeteoGateWindow(since, nowMillis + MeteoGateListingClient.AHEAD_MILLIS, filter)
        val answer = client.list(country, listOf(window), nowMillis)
        val merged = mergePartly(kept, answer, nowMillis).copy(
            recheckBeforeMillis = if (hasNewWarning(kept, answer.features)) since else kept.recheckBeforeMillis,
            // After a burst, reading it costs enough: what is due from an earlier sync counts as asked in this one, and stays due.
            recheckedMillis = kept.recheckedMillis + if (answer.hasSeveralPages) kept.recheckAgainMillis else emptyList()
        )
        // After a failure the time of the request stays, so the next sync asks for the same warnings again.
        val listing = if (answer.failure != null) merged else merged.copy(
            requestedAtMillis = nowMillis,
            longReachAtMillis = if (isLongReach) nowMillis else kept.longReachAtMillis
        )
        store.write(country, listing)
        return Current(listing, answer.failure, isFull = false)
    }

    /**
     * Lists [country] in full. [previous] gives the files already fetched, and its warnings too if the listing is
     * incomplete. An attempt that failed in the last minutes, for another tab, is not repeated: [previous] has what it
     * brought, and what a later request brought too.
     */
    suspend fun listInFull(country: String, nowMillis: Long, previous: MeteoGateListing?): Current {
        val hasEarlier = previous != null && previous.fullAtMillis > 0L
        attempts.recent(country, nowMillis)?.let { attempt ->
            return if (previous == null) attempt else Current(previous, attempt.failure, isFull = true, hasEarlier = hasEarlier)
        }
        val answer = client.list(country, MeteoGateListingClient.fullWindows(nowMillis, previous), nowMillis)
        if (answer.failure == null) {
            val merged = merge.merge(previous, answer.features, keepCurrent = false, isComplete = true, nowMillis)
            val listing = MeteoGateLevelFilter.afterFullListing(merged, answer.levelsAreKnown, nowMillis).copy(
                fullAtMillis = nowMillis,
                requestedAtMillis = nowMillis,
                longReachAtMillis = nowMillis,
                recheckBeforeMillis = 0L,
                recheckAgainMillis = emptyList()
            )
            store.write(country, listing)
            return Current(listing, null, isFull = true, hasEarlier = hasEarlier)
        }
        // Also from a listing that is too old to go on with: a warning missing here would be dropped by GlobalAlertCache as
        // soon as another one names the same message. It is not returned after its expiry.
        val merged = merge.merge(previous, answer.features, keepCurrent = true, isComplete = false, nowMillis)
        val listing = MeteoGateLevelFilter.afterPartialListing(merged, answer.levelsAreKnown, nowMillis)
        // Kept, or the next listing would not know the end of a warning that this one has shown, or would bring back one whose
        // end it has shown. Its times stay those of the listing before, or 0, so the next sync still lists in full when that is due.
        store.write(country, listing)
        return Current(listing, answer.failure, isFull = true, hasEarlier = hasEarlier)
            .also {
                // Waiting for no answer can take a while, so that attempt counts from its end, and only for this sync.
                if (answer.gotAnswer) attempts.remember(country, it, nowMillis, SHARED_MILLIS)
                else attempts.remember(country, it, clock(), NO_ANSWER_MILLIS)
            }
    }

    /**
     * Asks again for the warnings sent at [sentMillis], those that hold a place, when the last request brought a new
     * warning: a superseded one is marked only where it was listed, not in the listing of what is new. Null when there
     * is nothing to ask. At most [RECHECK_WINDOWS] windows a sync; the rest waits for the next full listing. After a
     * failure the same ones are asked again at the next sync whose request for new warnings had one page.
     */
    suspend fun recheck(country: String, listing: MeteoGateListing, sentMillis: List<Long>, nowMillis: Long): MeteoGateListing? {
        val due = sentMillis
            .filter { (it < listing.recheckBeforeMillis || it in listing.recheckAgainMillis) && it !in listing.recheckedMillis }
            .distinct().sortedDescending()
        val groups = mutableListOf<MutableList<Long>>()
        for (sent in due) {
            val group = groups.lastOrNull()?.takeIf { it.first() - sent <= RECHECK_TOGETHER_MILLIS }
            if (group != null) group.add(sent) else groups.add(mutableListOf(sent))
        }
        val windowsOfThisSync = if (nowMillis - listing.recheckedAtMillis in 0 until SHARED_MILLIS) listing.recheckWindows else 0
        val asked = groups.take((RECHECK_WINDOWS - windowsOfThisSync).coerceAtLeast(0))
        if (asked.isEmpty()) return null

        val filter = MeteoGateLevelFilter.forKnownWarnings(listing, nowMillis)
        val windows = asked.map { MeteoGateWindow(it.last() - 1000L, it.first() + 1000L, filter) }
        val answer = client.list(country, windows, nowMillis)
        val sent = asked.flatten()
        val updated = mergePartly(listing, answer, nowMillis).copy(
            recheckedMillis = listing.recheckedMillis + sent,
            recheckAgainMillis = listing.recheckAgainMillis - sent.toSet() + if (answer.failure == null) emptyList() else sent,
            recheckedAtMillis = nowMillis,
            recheckWindows = windowsOfThisSync + asked.size
        )
        store.write(country, updated)
        return updated
    }

    /** Keeps [listing] with the files fetched since it was listed, also for the other tabs that use the same failed attempt. */
    suspend fun keep(country: String, listing: MeteoGateListing) {
        attempts.update(country, listing)
        store.write(country, listing)
    }

    private fun mergePartly(kept: MeteoGateListing, answer: MeteoGateListingClient.Answer, nowMillis: Long): MeteoGateListing =
        MeteoGateLevelFilter.afterPartialListing(
            merge.merge(kept, answer.features, keepCurrent = true, isComplete = answer.failure == null, nowMillis), answer.levelsAreKnown, nowMillis
        )

    /** One that is over itself by now counts too: it may have superseded an older one. */
    private fun hasNewWarning(kept: MeteoGateListing, features: List<MeteoGateFeature>): Boolean {
        val known = kept.areas.map { it.alertId }.toSet()
        return features.any { MeteoGateListingMerge.alertIdOf(it) !in known }
    }

    private fun isUsable(kept: MeteoGateListing, nowMillis: Long): Boolean =
        nowMillis - kept.fullAtMillis in 0..FULL_LISTING_MILLIS && nowMillis >= kept.requestedAtMillis

    companion object {
        /** Bounds two delays: a warning that starts more than 23 hours ahead is not listed before, and a superseded one may stay. */
        const val FULL_LISTING_MILLIS: Long = 3 * 60 * 60_000L

        /** How far a request reaches back before the last one. */
        const val OVERLAP_MILLIS: Long = 10 * 60_000L

        /**
         * The service goes by the time in the message, and a warning was seen to be listed 41 minutes after it. So once in
         * this time a request reaches back by this time before the last such request: in between nothing that is listed
         * that late is missed for longer. Not every time, because after a burst it reads the whole burst again.
         */
        const val LONG_OVERLAP_MILLIS: Long = 60 * 60_000L

        /** The tabs of one sync come within this time of each other; the next sync comes after 15 minutes. */
        const val SHARED_MILLIS: Long = 5 * 60_000L

        /** The tabs of a sync follow each other at once; a new sync asks again. */
        private const val NO_ANSWER_MILLIS = 30_000L

        private const val RECHECK_WINDOWS = 4
        private const val RECHECK_TOGETHER_MILLIS = 2 * 60_000L
    }
}
