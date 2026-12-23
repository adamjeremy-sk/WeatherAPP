// Finds which listed warnings hold a location, and fetches the shapes and messages that this takes.
package com.weatherapp.libre.alerts.providers.meteoalarm

import com.weatherapp.libre.alerts.models.isActualStatus
import kotlinx.coroutines.CancellationException
import java.io.IOException

/** For one location at one time; [memo] and [liveLinks] outlive it. */
class MeteoGateLocationCheck(
    private val api: MeteoGateApi,
    private val memo: MeteoGateDetailMemo,
    private val liveLinks: MeteoGateLiveLinks,
    private val latitude: Double,
    private val longitude: Double,
    private val nowMillis: Long
) {
    /** A warning that holds the location, with those of its areas that do. */
    class Hit(val alertId: String, val areas: List<MeteoGateArea>, val message: MeteoGateDetailedCap)

    /**
     * [listing] now holds the files that were fetched. [hits] are in force, [ended] are over but may still be shown;
     * [successors] leads from an ended warning to the one that followed it, by the service's ids.
     * [failure] is null when every warning could be judged. [needsFreshLinks] is true when a file is missing only
     * because its link is no longer valid.
     */
    class Result(
        val listing: MeteoGateListing,
        val hits: List<Hit>,
        val ended: List<Hit>,
        val successors: Map<String, String>,
        val failure: Exception?,
        val needsFreshLinks: Boolean
    )

    private val shapes = LinkedHashMap<String, MeteoGateGeometry>()
    private val messages = LinkedHashMap<String, MeteoGateDetailedCap>()
    private val failedLinks = mutableMapOf<String, Exception>()
    private val failedAreas = mutableSetOf<MeteoGateArea>()
    private var failure: Exception? = null
    private var needsFreshLinks = false

    /** A message whose agency marks it as a test, an exercise or a draft counts nowhere: it is no warning, and it ends none. */
    suspend fun check(listing: MeteoGateListing): Result {
        shapes.putAll(listing.shapes)
        messages.putAll(listing.messages)
        val hits = mutableListOf<Hit>()
        val ended = mutableListOf<Hit>()
        for ((alertId, areas) in listing.areas.groupBy { it.alertId }) {
            val holding = holdingAreas(areas.filter { !it.isEnded })
            if (holding.isNotEmpty()) {
                messageOf(holding.first())?.takeIf { isActualStatus(it.status) }?.let { hits.add(Hit(alertId, holding, it)) }
            } else {
                endedHit(alertId, areas.filter { it.isEnded })?.let { ended.add(it) }
            }
        }
        // The service marks a replaced warning only where it was listed, so a message that names it can be the first sign.
        // That counts at this location only, among the messages that hold it: elsewhere the older one may be in force.
        val here = (hits + ended).associateBy { it.areas.first().messageLink.orEmpty() }
        val replaced = MeteoGateReplacements.replacedLinks(here.mapValues { it.value.message })
        val checked = listing.copy(
            areas = listing.areas.map { if (it in failedAreas) it.failedAt(nowMillis) else it },
            shapes = shapes,
            messages = messages
        )
        val (over, inForce) = hits.partition { it.areas.first().messageLink in replaced }
        return Result(
            listing = if (hits.all { MeteoGateLevelFilter.namesLevelOf(it.message) }) checked else MeteoGateLevelFilter.turnedOff(checked, nowMillis),
            hits = inForce,
            ended = ended + over,
            successors = replaced.map { (older, newer) -> here.getValue(older).alertId to here.getValue(newer).alertId }.toMap() + listing.successors,
            failure = failure,
            needsFreshLinks = needsFreshLinks
        )
    }

    /** The areas that hold the location; one that adds no info block to those found is not looked at, as its shape may cost a request. */
    private suspend fun holdingAreas(areas: List<MeteoGateArea>): List<MeteoGateArea> {
        val holding = mutableListOf<MeteoGateArea>()
        for (area in areas) {
            val isCovered = holding.isNotEmpty() && holding.flatMap { it.indexInfos }.containsAll(area.indexInfos)
            if (!isCovered && holdsLocation(area)) holding.add(area)
        }
        return holding
    }

    /** An ended warning is judged with the files at hand: without its message it was never shown. */
    private fun endedHit(alertId: String, areas: List<MeteoGateArea>): Hit? {
        val holding = areas.filter { area ->
            val inListed =
                if (area.isBox) MeteoGateShapeMatcher.boxHolds(area.geometry, latitude, longitude)
                else MeteoGateShapeMatcher.holds(area.geometry, latitude, longitude)
            if (inListed == false || (inListed == true && !area.isBox)) inListed
            else area.shapeLink?.let { atHand(it, shapes, memo::getShape) }
                ?.let { MeteoGateShapeMatcher.holds(it, latitude, longitude) } == true
        }
        val message = holding.firstOrNull()?.messageLink?.let { atHand(it, messages, memo::get) }
            ?.takeIf { isActualStatus(it.status) } ?: return null
        return Hit(alertId, holding, message)
    }

    private fun <T : Any> atHand(link: String, kept: MutableMap<String, T>, remembered: (String, Long) -> T?): T? =
        kept[link] ?: remembered(link, nowMillis)?.also { kept[link] = it }

    /** False also when it cannot be told; [failure] then says so. */
    private suspend fun holdsLocation(area: MeteoGateArea): Boolean {
        val inListed =
            if (area.isBox) MeteoGateShapeMatcher.boxHolds(area.geometry, latitude, longitude)
            else MeteoGateShapeMatcher.holds(area.geometry, latitude, longitude)
        if (inListed == false || (inListed == true && !area.isBox)) return inListed
        // In the box, or a listed geometry that cannot be read: the shape decides.
        return shapeOf(area)?.let { MeteoGateShapeMatcher.holds(it, latitude, longitude) } ?: false
    }

    private suspend fun shapeOf(area: MeteoGateArea): MeteoGateGeometry? = fileOf(
        area, area.shapeLink, shapes, memo::getShape, memo::putShape,
        fetch = { link -> api.getShape(link).geometry?.takeIf { MeteoGateShapeMatcher.holds(it, latitude, longitude) != null } }
    )

    private suspend fun messageOf(area: MeteoGateArea): MeteoGateDetailedCap? = fileOf(
        area, area.messageLink, messages, memo::get, memo::put,
        fetch = { link -> api.getDetailedCapJson(link).takeIf { !it.info.isNullOrEmpty() } }
    )

    /**
     * The file behind [link]: from the listing, else from the memo, else fetched. [fetch] gives null for a file
     * that cannot be read. Null when it cannot be had, which is noted as a failure of [area].
     */
    private suspend fun <T : Any> fileOf(
        area: MeteoGateArea,
        link: String?,
        kept: MutableMap<String, T>,
        remembered: (String, Long) -> T?,
        remember: (String, T, Long) -> Unit,
        fetch: suspend (String) -> T?
    ): T? {
        if (link == null) return failed(area, IOException("MeteoGate warning without a link"))
        atHand(link, kept, remembered)?.let { return it }
        failedLinks[link]?.let { return failed(area, it) }
        val signed = liveLinks.signed(link, nowMillis)
        if (signed == null) {
            // Fresh links cost a full listing: one early retry, then one an hour at most.
            if (area.failedFetches <= 1 || nowMillis - area.failedAtMillis >= RETRY_MILLIS) needsFreshLinks = true
            if (failure == null) failure = IOException("MeteoGate link is no longer valid")
            return null
        }
        return try {
            val file = fetch(signed) ?: throw IOException("MeteoGate file could not be read")
            kept[link] = file
            remember(link, file, nowMillis)
            file
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cause = MeteoGateListingClient.withoutContent(e)
            failedLinks[link] = cause
            failed(area, cause)
        }
    }

    private fun failed(area: MeteoGateArea, cause: Exception): Nothing? {
        failedAreas.add(area)
        if (failure == null) failure = cause
        return null
    }

    private companion object {
        const val RETRY_MILLIS = 60 * 60_000L
    }
}
