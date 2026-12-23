// Merges what a request brought into the kept listing of a country, and remembers which known warnings have ended.
package com.weatherapp.libre.alerts.providers.meteoalarm

/**
 * A warning that the service marks as superseded, and whose message the app has, stays in the listing as ended until
 * its message expires: every tab that may show it has to learn that it is over, also after a restart. One whose
 * message the app never had was never shown, and just goes.
 *
 * Two ends are learned late. When Android empties the cache folder and the memo has lost the message too, what was shown
 * before is forgotten here, and a warning that was superseded meanwhile stays on screen until it expires: to know it again would
 * take the messages of all superseded warnings around the place. And in a country whose green features are
 * filtered out, a warning that turned green has no visible successor: it may take until the next full listing, 3 hours.
 */
class MeteoGateListingMerge(
    private val liveLinks: MeteoGateLiveLinks,
    private val memo: MeteoGateDetailMemo
) {
    /**
     * [previous] with [features]. Its warnings in force stay only with [keepCurrent]; the ended ones, the files and the
     * failure counts go along in any case. The links of the added areas can be opened for a few minutes. [isComplete] says
     * that the request brought all it asked for; without [keepCurrent] that is the whole country.
     *
     * An area that ended stays so when it is listed again, with one exception: a full listing that names other areas of the
     * same warning as superseded, and this one as in force, tells them apart, so this one was ended by mistake. If the
     * service lists the whole warning again, that says less than its earlier mark. A later message that names the warning
     * still replaces it at a place that both hold ([MeteoGateLocationCheck]).
     */
    fun merge(
        previous: MeteoGateListing?,
        features: List<MeteoGateFeature>,
        keepCurrent: Boolean,
        isComplete: Boolean,
        nowMillis: Long
    ): MeteoGateListing {
        val before = previous ?: MeteoGateListing()
        val known = before.areas.associateBy { it.key() }
        val merged = before.areas.filter { keepCurrent || it.isEnded }.associateByTo(LinkedHashMap()) { it.key() }
        val (gone, current) = features.partition { it.properties?.supersededAt != null }
        val partlyGone = if (isComplete && !keepCurrent) gone.map { alertIdOf(it) }.toSet() else emptySet()
        for (feature in current) {
            val area = areaOf(feature)
            val same = merged[area.key()] ?: known[area.key()]
            val staysEnded = same != null && same.isEnded && area.alertId !in partlyGone
            merged[area.key()] = if (same == null) area else area.copy(
                indexInfos = (same.indexInfos + area.indexInfos).distinct(),
                isEnded = staysEnded,
                endedMillis = if (staysEnded) same.endedMillis else null,
                failedFetches = same.failedFetches,
                failedAtMillis = same.failedAtMillis
            )
        }
        liveLinks.remember(current.flatMap { listOfNotNull(messageLinkOf(it), shapeLinkOf(it)) }, nowMillis)
        endSuperseded(merged, known, gone, current, isComplete, nowMillis) { link -> link in before.messages || memo.get(link, nowMillis) != null }
        // One that names a warning not marked itself yet is the only sign that it was replaced, and stays as long as that one.
        val unmarked = merged.values.filter { !it.isEnded }.mapNotNull { before.messages[it.messageLink]?.identifier }.toSet()
        merged.values.removeAll { area ->
            val message = before.messages[area.messageLink]
            area.isEnded && isForgotten(area, message, nowMillis) && MeteoGateReplacements.referencedIds(message?.references).none { it in unmarked }
        }

        val shapeLinks = merged.values.mapNotNull { it.shapeLink }.toSet()
        val messageLinks = merged.values.mapNotNull { it.messageLink }.toSet()
        val successors = before.successors +
            gone.mapNotNull { feature -> feature.properties?.supersededByAlertId?.let { alertIdOf(feature) to it } }
        return before.copy(
            areas = merged.values.toList(),
            shapes = before.shapes.filterKeys { it in shapeLinks },
            messages = before.messages.filterKeys { it in messageLinks },
            // A partial answer can name the second successor of a warning before the first is known; a full one has them all.
            successors = if (keepCurrent) successors else reachable(successors, merged.values.filter { it.isEnded }.map { it.alertId })
        )
    }

    /** True when no alert can be left of the ended [area]: its [message] has expired, or names no expiry and ended 5 days ago. */
    private fun isForgotten(area: MeteoGateArea, message: MeteoGateDetailedCap?, nowMillis: Long): Boolean {
        val infos = message?.info ?: return false
        if (infos.all { MeteoGateInfoChoice.hasExpired(it, nowMillis) }) return true
        return infos.all { MeteoGateReplacements.instantOf(it.expires) == null } &&
            nowMillis - (area.endedMillis ?: nowMillis) > KEPT_WITHOUT_EXPIRY_MILLIS
    }

    /** Ends the areas of [gone]; all areas of a warning when a complete answer has none of it in force. */
    private fun endSuperseded(
        merged: MutableMap<List<Any?>, MeteoGateArea>,
        known: Map<List<Any?>, MeteoGateArea>,
        gone: List<MeteoGateFeature>,
        current: List<MeteoGateFeature>,
        isComplete: Boolean,
        nowMillis: Long,
        isKnown: (String) -> Boolean
    ) {
        val endedAt = gone.associate { alertIdOf(it) to MeteoGateReplacements.instantOf(it.properties?.supersededAt)?.toEpochMilli() }
        val goneKeys = gone.map { areaOf(it).key() }.toSet()
        // Without the missing part of an answer nobody knows whether the rest of the warning is in force.
        val goneAlerts = if (isComplete) gone.map { alertIdOf(it) }.toSet() - current.map { alertIdOf(it) }.toSet() else emptySet()
        // Also what was not listed before, when the memo has its message: the kept listing was lost after it was shown.
        for ((key, area) in gone.map(::areaOf).associateBy { it.key() } + known + merged) {
            if (key !in goneKeys && area.alertId !in goneAlerts) continue
            if (area.messageLink != null && isKnown(area.messageLink)) {
                merged[key] = area.copy(isEnded = true, endedMillis = area.endedMillis ?: endedAt[area.alertId] ?: nowMillis)
            }
            else merged.remove(key)
        }
    }

    /** The part of [successors] that leads on from [alertIds]. */
    private fun reachable(successors: Map<String, String>, alertIds: List<String>): Map<String, String> {
        val used = LinkedHashMap<String, String>()
        for (alertId in alertIds) {
            var from = alertId
            while (from !in used) {
                val to = successors[from] ?: break
                used[from] = to
                from = to
            }
        }
        return used
    }

    private fun areaOf(feature: MeteoGateFeature): MeteoGateArea {
        val properties = feature.properties
        return MeteoGateArea(
            alertId = alertIdOf(feature),
            indexArea = properties?.indexArea,
            indexFeature = properties?.indexFeature,
            indexInfos = listOfNotNull(properties?.indexInfo),
            isBox = properties?.geometryType.equals("bbox", ignoreCase = true),
            geometry = feature.geometry,
            messageLink = messageLinkOf(feature)?.let(MeteoGateLiveLinks::pathOf),
            shapeLink = shapeLinkOf(feature)?.let(MeteoGateLiveLinks::pathOf),
            listedMillis = MeteoGateReplacements.instantOf(properties?.hubTime)?.toEpochMilli()
        )
    }

    companion object {
        private const val KEPT_WITHOUT_EXPIRY_MILLIS = 5 * 24 * 60 * 60_000L

        /** The service's id of the feature's warning; a feature without one is known by its message. */
        fun alertIdOf(feature: MeteoGateFeature): String =
            feature.properties?.alertId ?: messageLinkOf(feature)?.let(MeteoGateLiveLinks::pathOf) ?: feature.id ?: ""

        /** What names the file with the exact shape of the feature; without a link its geometry is the shape. */
        fun shapeOf(feature: MeteoGateFeature): Any? = shapeLinkOf(feature)?.let(MeteoGateLiveLinks::pathOf) ?: feature.geometry

        private fun messageLinkOf(feature: MeteoGateFeature): String? =
            feature.links?.firstOrNull { it.type == "application/json" }?.href

        private fun shapeLinkOf(feature: MeteoGateFeature): String? =
            feature.links?.firstOrNull { it.rel == "geometry" }?.href
    }
}
