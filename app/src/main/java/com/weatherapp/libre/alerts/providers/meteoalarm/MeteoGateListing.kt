// The warnings of one country as they are kept between syncs, in memory and in a file.
package com.weatherapp.libre.alerts.providers.meteoalarm

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

/**
 * Written as JSON by [MeteoGateListingStore], which also checks what it reads: Gson can leave any field null.
 * [fullAtMillis] is the time of the last full listing, 0 when none was complete yet, [requestedAtMillis] that of the last
 * request that succeeded, [longReachAtMillis] that of the last one that looked back far enough for warnings listed late.
 *
 * [filterCheckedAtMillis] and [filterIsComplete] belong to [MeteoGateLevelFilter]: since when its verdict counts, for a day,
 * and whether no level in another spelling was found since.
 *
 * [recheckBeforeMillis], [recheckedMillis], [recheckAgainMillis], [recheckedAtMillis] and [recheckWindows] belong to
 * [MeteoGateCountryListings.recheck]: when the last request brought a new warning, older ones may have been superseded
 * without a sign. The first is the sending time before which that request did not look (0 when nothing new came), then
 * the sending times asked again since, those that got no answer and are due at the next sync, when the last sync asked,
 * and in how many windows.
 *
 * [shapes] and [messages] hold the files of the warnings near the saved places, by link without query. [successors]
 * leads from an ended warning to the one that superseded it, by the service's ids.
 */
@Keep
data class MeteoGateListing(
    @SerializedName("version") val version: Int = VERSION,
    @SerializedName("fullAtMillis") val fullAtMillis: Long = 0L,
    @SerializedName("requestedAtMillis") val requestedAtMillis: Long = 0L,
    @SerializedName("longReachAtMillis") val longReachAtMillis: Long = 0L,
    @SerializedName("filterCheckedAtMillis") val filterCheckedAtMillis: Long = 0L,
    @SerializedName("filterIsComplete") val filterIsComplete: Boolean = false,
    @SerializedName("recheckBeforeMillis") val recheckBeforeMillis: Long = 0L,
    @SerializedName("recheckedMillis") val recheckedMillis: List<Long> = emptyList(),
    @SerializedName("recheckAgainMillis") val recheckAgainMillis: List<Long> = emptyList(),
    @SerializedName("recheckedAtMillis") val recheckedAtMillis: Long = 0L,
    @SerializedName("recheckWindows") val recheckWindows: Int = 0,
    @SerializedName("areas") val areas: List<MeteoGateArea> = emptyList(),
    @SerializedName("shapes") val shapes: Map<String, MeteoGateGeometry> = emptyMap(),
    @SerializedName("messages") val messages: Map<String, MeteoGateDetailedCap> = emptyMap(),
    @SerializedName("successors") val successors: Map<String, String> = emptyMap()
) {
    companion object {
        /** Raise it when a field changes its meaning: a file of another version is ignored. */
        const val VERSION = 4
    }
}

/**
 * One area of one warning, once for all its languages. [indexInfos] are the info blocks of the message that were listed
 * for it: one per language read, or more when the message has several levels for one area. The links have no query.
 * [listedMillis] is when the service listed it. [isEnded] marks a warning that the service calls superseded, since
 * [endedMillis]. [failedFetches] counts the syncs in which its shape or
 * message could not be fetched, the last one at [failedAtMillis].
 */
@Keep
data class MeteoGateArea(
    @SerializedName("alertId") val alertId: String = "",
    @SerializedName("indexArea") val indexArea: Int? = null,
    @SerializedName("indexFeature") val indexFeature: Int? = null,
    @SerializedName("indexInfos") val indexInfos: List<Int> = emptyList(),
    @SerializedName("isBox") val isBox: Boolean = false,
    @SerializedName("geometry") val geometry: MeteoGateGeometry? = null,
    @SerializedName("messageLink") val messageLink: String? = null,
    @SerializedName("shapeLink") val shapeLink: String? = null,
    @SerializedName("listedMillis") val listedMillis: Long? = null,
    @SerializedName("isEnded") val isEnded: Boolean = false,
    @SerializedName("endedMillis") val endedMillis: Long? = null,
    @SerializedName("failedFetches") val failedFetches: Int = 0,
    @SerializedName("failedAtMillis") val failedAtMillis: Long = 0L
) {
    /** What makes two listed features the same area of the same warning: the numbers start again in every info block. */
    fun key(): List<Any?> = listOf(alertId, indexArea, indexFeature, shapeLink ?: geometry)

    /** With one more failed sync; the tabs of one sync count once. */
    fun failedAt(nowMillis: Long): MeteoGateArea =
        if (nowMillis - failedAtMillis in 0 until MeteoGateCountryListings.SHARED_MILLIS) this
        else copy(failedFetches = failedFetches + 1, failedAtMillis = nowMillis)
}
