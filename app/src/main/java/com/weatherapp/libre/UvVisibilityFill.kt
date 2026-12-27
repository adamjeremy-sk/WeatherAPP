// The UV index and the visibility that a forecast model does not give, taken from Open-Meteo's best match.
package com.weatherapp.libre

import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.google.gson.annotations.SerializedName

/** What of a forecast came from best match; [noteRes] says so to the user. */
@Keep
enum class FilledFromBestMatch(@param:StringRes val noteRes: Int) {
    @SerializedName("uv_index")
    UV_INDEX(R.string.note_uv_from_best_match),

    @SerializedName("visibility")
    VISIBILITY(R.string.note_visibility_from_best_match),

    @SerializedName("both")
    BOTH(R.string.note_uv_visibility_from_best_match)
}

/** The request of best match for these two values alone. */
fun uvAndVisibilityUrl(latitude: Double, longitude: Double): String = "https://api.open-meteo.com/v1/forecast?" +
    "latitude=$latitude" +
    "&longitude=$longitude" +
    "&current=visibility,uv_index" +
    "&hourly=visibility,uv_index" +
    "&daily=uv_index_max" +
    "&forecast_days=8" +
    "&timeformat=iso8601" +
    "&timezone=auto"

/**
 * Fills the UV index and visibility that are missing here with those of [other], hours and days of the same time. Times
 * are local ones, so with another offset than this answer's nothing is taken.
 */
fun WeatherResponse.fillUvAndVisibility(other: WeatherResponse) {
    if (utcOffsetSeconds != other.utcOffsetSeconds) return
    var uv = false
    var visibility = false

    val now = current
    val otherNow = other.current
    if (now != null && otherNow != null) {
        if (now.uvIndex == null && otherNow.uvIndex != null) {
            now.uvIndex = otherNow.uvIndex
            uv = true
        }
        if (now.visibilityMeters == null && otherNow.visibilityMeters != null) {
            now.visibilityMeters = otherNow.visibilityMeters
            visibility = true
        }
    }
    daily?.let { days ->
        days.uvIndexMax = filled(days.time, days.uvIndexMax, other.daily?.time, other.daily?.uvIndexMax) { uv = true }
    }
    hourly?.let { hours ->
        val others = other.hourly
        hours.uvIndex = filled(hours.time, hours.uvIndex, others?.time, others?.uvIndex) { uv = true }
        hours.visibility = filled(hours.time, hours.visibility, others?.time, others?.visibility) { visibility = true }
    }
    noteFilled(uv, visibility)
}

/** Adds to what this forecast says about its values from best match. */
fun WeatherResponse.noteFilled(uv: Boolean, visibility: Boolean) {
    val hasUv = uv || filledFromBestMatch == FilledFromBestMatch.UV_INDEX || filledFromBestMatch == FilledFromBestMatch.BOTH
    val hasVisibility = visibility ||
        filledFromBestMatch == FilledFromBestMatch.VISIBILITY || filledFromBestMatch == FilledFromBestMatch.BOTH
    filledFromBestMatch = when {
        hasUv && hasVisibility -> FilledFromBestMatch.BOTH
        hasUv -> FilledFromBestMatch.UV_INDEX
        hasVisibility -> FilledFromBestMatch.VISIBILITY
        else -> null
    }
}

/** [own] with its gaps filled by the value that [other] has for the same time; [onFill] hears of each one filled. */
private fun filled(
    times: List<String>?,
    own: List<Double?>?,
    otherTimes: List<String>?,
    other: List<Double?>?,
    onFill: () -> Unit
): List<Double?>? {
    if (times == null || otherTimes == null || other == null) return own
    val byTime = otherTimes.indices.associate { otherTimes[it] to other.getOrNull(it) }
    return times.indices.map { i -> own?.getOrNull(i) ?: byTime[times[i]]?.also { onFill() } }
}
