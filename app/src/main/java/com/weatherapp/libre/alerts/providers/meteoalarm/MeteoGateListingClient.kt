// Asks MeteoGate for the warnings of a country that were sent in given windows of time.
package com.weatherapp.libre.alerts.providers.meteoalarm

import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant

/** A window of sending times, from [fromMillis] to [toMillis]; the service takes less than 24 hours. */
data class MeteoGateWindow(val fromMillis: Long, val toMillis: Long, val filter: MeteoGateFilterUse)

class MeteoGateListingClient(private val api: MeteoGateApi) {

    /**
     * What was listed; [failure] is null when the listing is complete, else the first thing that went wrong.
     * [gotAnswer] is false when no request was answered at all. [levelsAreKnown] is false when the level filter
     * did not name every feature of a checked window. [hasSeveralPages] is true when a window had more than one page.
     */
    class Answer(
        val features: List<MeteoGateFeature>,
        val failure: Exception?,
        val gotAnswer: Boolean,
        val levelsAreKnown: Boolean,
        val hasSeveralPages: Boolean
    )

    /**
     * The features of [country] sent in [windows] and in force between [nowMillis] and 23 hours later. A window
     * that fails is given up with what it had, and the next one is still asked; only HTTP 429 stops them all.
     */
    suspend fun list(country: String, windows: List<MeteoGateWindow>, nowMillis: Long): Answer {
        val active = interval(nowMillis, nowMillis + ACTIVE_MILLIS)
        val found = mutableListOf<MeteoGateFeature>()
        var levelsAreKnown = true
        var failure: Exception? = null
        var gotAnswer = false
        var hasSeveralPages = false
        for (window in windows) {
            val reader = MeteoGateWindowReader(api, country, interval(window.fromMillis, window.toMillis), active, found)
            try {
                reader.read(window.filter)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (failure == null) failure = withoutContent(e)
                if (e is HttpException) gotAnswer = true
                if (e is HttpException && e.code() == HTTP_TOO_MANY_REQUESTS) break
            } finally {
                if (reader.gotAnswer) gotAnswer = true
                if (reader.hasSeveralPages) hasSeveralPages = true
                if (reader.filterFits == false) levelsAreKnown = false
            }
        }
        return Answer(found, failure, gotAnswer, levelsAreKnown, hasSeveralPages)
    }

    /** "start/end" in UTC, cut to whole seconds. */
    private fun interval(fromMillis: Long, toMillis: Long): String =
        "${Instant.ofEpochSecond(fromMillis.floorDiv(1000L))}/${Instant.ofEpochSecond(toMillis.floorDiv(1000L))}"

    companion object {
        /** Just under the 24 hours that the service refuses. */
        const val WINDOW_MILLIS: Long = (24 * 60 - 1) * 60_000L

        /** How far a request looks ahead of the phone's clock, which can be slow; the service accepts an end in the future. */
        const val AHEAD_MILLIS: Long = 5 * 60_000L
        private const val WINDOW_COUNT = 5
        private const val ACTIVE_MILLIS = 23 * 60 * 60_000L
        private const val HTTP_TOO_MANY_REQUESTS = 429

        /** The windows of a full listing, back to back, newest first: warnings up to 5 days old can still be in force. */
        fun fullWindows(nowMillis: Long, kept: MeteoGateListing?): List<MeteoGateWindow> = (0 until WINDOW_COUNT).map { index ->
            val to = nowMillis + AHEAD_MILLIS - index * WINDOW_MILLIS
            MeteoGateWindow(to - WINDOW_MILLIS, to, MeteoGateLevelFilter.forUnknownWarnings(kept, nowMillis))
        }

        /**
         * [e] in a form that may be logged. The sync logs the cause of a failure, and only errors of the
         * connection and HTTP codes are sure to quote neither a link nor a coordinate.
         */
        fun withoutContent(e: Exception): Exception =
            if (e is IOException || e is HttpException) e
            else IOException("MeteoGate answer could not be read (${e.javaClass.simpleName})")
    }
}
