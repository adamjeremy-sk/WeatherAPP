// Reads all pages of one window of a country's listing with as few requests as the totals allow.
package com.weatherapp.libre.alerts.providers.meteoalarm

import retrofit2.HttpException
import java.io.IOException

/**
 * For one window. [sent] and [active] are the intervals of the request. The features go to [found] page by page, so
 * that those read before a failure count.
 */
class MeteoGateWindowReader(
    private val api: MeteoGateApi,
    private val country: String,
    private val sent: String,
    private val active: String,
    private val found: MutableList<MeteoGateFeature>
) {
    /** A page with the totals of all pages. */
    private class Page(val features: List<MeteoGateFeature>, val totalCount: Int?, val totalPages: Int)

    private var requests = 0

    /** Whether the level filter named every feature of the window; null when that was not checked. */
    var filterFits: Boolean? = null
        private set

    /** Whether the service answered at least once, with whatever code. */
    var gotAnswer = false
        private set

    /** Whether an answer named more than one page. */
    var hasSeveralPages = false
        private set

    suspend fun read(filter: MeteoGateFilterUse) {
        when (filter) {
            MeteoGateFilterUse.CHECK -> readChecked()
            MeteoGateFilterUse.USE -> readAll(page(MeteoGateLevelFilter.WARNINGS, null, 1), MeteoGateLevelFilter.WARNINGS)
            MeteoGateFilterUse.NONE -> readAll(page(null, null, 1), null)
        }
    }

    /** Leaves the green features out when warnings and green ones together are all there is. */
    private suspend fun readChecked() {
        val everything = page(null, null, 1) ?: return
        if (everything.totalPages <= 1) {
            readAll(everything, null)
            return
        }
        val warnings: Page?
        val fits: Boolean
        try {
            warnings = page(MeteoGateLevelFilter.WARNINGS, null, 1)
            val green = page(MeteoGateLevelFilter.GREEN, null, 1)
            fits = agrees(everything.totalCount, warnings, green)
        } catch (e: Exception) {
            // The page that was read still counts; the caller decides what the failure means.
            found += everything.features
            throw e
        }
        filterFits = fits
        if (fits) readAll(warnings, MeteoGateLevelFilter.WARNINGS) else readAll(everything, null)
    }

    /** No page is a total of 0; a page that does not name its total agrees with nothing. */
    private fun agrees(total: Int?, warnings: Page?, green: Page?): Boolean {
        val warningCount = if (warnings == null) 0 else warnings.totalCount ?: return false
        val greenCount = if (green == null) 0 else green.totalCount ?: return false
        return total != null && warningCount.toLong() + greenCount == total.toLong()
    }

    /** Adds [first] and the pages after it, all of [level]. */
    private suspend fun readAll(first: Page?, level: String?) {
        if (first == null) return
        found += first.features
        if (first.totalPages <= 1) {
            requireComplete(first, first.features)
            return
        }
        // A feature is listed once per language. One language is read alone only when its total, times the languages seen,
        // is the whole total, as when every warning is in every language; any other total means that some are not.
        val languages = languagesByFrequency(first.features)
        val language = languages.getOrNull(0)
        val inLanguage = language?.let { page(level, it, 1) }
        if (inLanguage?.totalCount != null && first.totalCount != null &&
            inLanguage.totalCount.toLong() * languages.size == first.totalCount.toLong()
        ) {
            found += inLanguage.features
            // A language that page 1 does not show can make up the total by coincidence, so the next one must have as many.
            // Not noticed is when as many warnings are in the one language only as in the other only, all after page 1:
            // that would take reading a second language in full.
            val next = languages.getOrNull(1)
            if (next == null || page(level, next, 1)?.totalCount == inLanguage.totalCount) {
                val alone = readRest(inLanguage, level, language).map(::areaOf).toSet()
                // The totals can agree by coincidence; the mixed page shows whether they did.
                if (first.features.all { areaOf(it) in alone }) return
            }
        }
        readRest(first, level, null)
    }

    /** Adds the pages after [first] of the same query to [found]; returns all its features when they are complete. */
    private suspend fun readRest(first: Page, level: String?, language: String?): List<MeteoGateFeature> {
        val features = first.features.toMutableList()
        for (number in 2..first.totalPages) {
            val page = page(level, language, number) ?: throw IOException("MeteoGate listing ended before its last page")
            found += page.features
            features += page.features
            if (page.totalCount != first.totalCount) throw IOException("MeteoGate listing changed while it was read")
        }
        requireComplete(first, features)
        return features
    }

    /** The service counts features by these five values. A listing that shifted between two pages repeats some and lacks others. */
    private fun requireComplete(first: Page, features: List<MeteoGateFeature>) {
        // Only a single page may lack its total: its number of features says that there is no second one.
        if (first.totalCount == null && first.totalPages <= 1) return
        val distinct = features.map { feature ->
            val properties = feature.properties
            listOf(properties?.alertId, properties?.indexInfo, properties?.indexArea, properties?.indexFeature, properties?.hubLanguage)
        }.toSet().size
        if (distinct != first.totalCount) throw IOException("MeteoGate listing is not complete")
    }

    /** The same for an area in every language. */
    private fun areaOf(feature: MeteoGateFeature): Pair<String, Any?> =
        MeteoGateListingMerge.alertIdOf(feature) to MeteoGateListingMerge.shapeOf(feature)

    /** The languages, the one with the most features first; none when a feature does not name its language. */
    private fun languagesByFrequency(features: List<MeteoGateFeature>): List<String> {
        val languages = features.map { it.properties?.hubLanguage ?: return emptyList() }
        return languages.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }

    /** One page, or null when there is nothing (HTTP 204 or an empty body). */
    private suspend fun page(level: String?, language: String?, number: Int): Page? {
        if (requests >= MAX_REQUESTS) throw IOException("MeteoGate listing has too many pages")
        requests++
        val response = api.getWarningsForCountry(country, sent, active, language, level, number)
        gotAnswer = true
        if (!response.isSuccessful) throw HttpException(response)
        val collection = response.body() ?: return null
        val features = collection.features ?: throw IOException("MeteoGate listing without features")
        val totalPages = collection.metadata?.totalPages
        if (totalPages == null && features.size >= PAGE_SIZE) throw IOException("MeteoGate listing without a page count")
        if (totalPages != null && totalPages > 1) hasSeveralPages = true
        return Page(features, collection.metadata?.totalCount, totalPages ?: 1)
    }

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_REQUESTS = 60
    }
}
