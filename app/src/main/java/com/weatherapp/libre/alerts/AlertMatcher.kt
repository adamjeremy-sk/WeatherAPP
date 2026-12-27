package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.CapArea
import com.weatherapp.libre.alerts.models.CapInfo
import java.text.Normalizer
import java.util.Locale
import kotlin.math.*

object AlertMatcher {

    enum class MatchRule {
        POLYGON,
        CIRCLE,
        GEOCODE,
        PUBLIC_CANADA,
        NONE
    }

    data class MatchResult(
        val isMatched: Boolean,
        val rule: MatchRule,
        val matchedAreaDesc: String? = null,
        val matchedInfo: CapInfo? = null,
        val matchedArea: CapArea? = null
    )

    /**
     * The block of [alert] that matters most at [location]: one in effect before one that has ended,
     * then the more severe, then the earlier in the file.
     */
    fun matchesLocation(alert: CapAlert, location: LocationItem): MatchResult {
        return alert.infoList
            .mapNotNull { info -> matchBlock(info, alert.scope, location)?.let { match -> info to match } }
            // minWith keeps the first of equal blocks, and false sorts before true
            .minWithOrNull(compareBy({ (info, _) -> info.isEnded }, { (info, _) -> severityRank(info) }))
            ?.second
            ?: MatchResult(false, MatchRule.NONE)
    }

    private fun severityRank(info: CapInfo): Int = when (info.severity.trim().lowercase(Locale.US)) {
        "extreme" -> 0
        "severe" -> 1
        "moderate" -> 2
        "minor" -> 3
        else -> 4
    }

    /** The match of one block, or null when it does not concern [location]. */
    private fun matchBlock(info: CapInfo, scope: String, location: LocationItem): MatchResult? {
        // Check areas
        if (info.areaList.isEmpty()) {
            val isCanada = location.countryCode.equals("CA", ignoreCase = true) ||
                location.country.equals("Canada", ignoreCase = true)
            return if (isCanada && scope.equals("Public", ignoreCase = true)) {
                MatchResult(true, MatchRule.PUBLIC_CANADA, "All Canada (Public Scope)", info)
            } else null
        }

        for (area in info.areaList) {
            // Rule 1: Point in polygon
            for (polygon in area.polygons) {
                if (isPointInPolygon(location.latitude, location.longitude, polygon)) {
                    return MatchResult(true, MatchRule.POLYGON, area.areaDesc, info, area)
                }
            }

            // Rule 2: Circle radius (Haversine)
            for (circle in area.circles) {
                val distKm = haversineKm(
                    location.latitude, location.longitude,
                    circle.centerLat, circle.centerLon
                )
                if (distKm <= circle.radiusKm) {
                    return MatchResult(true, MatchRule.CIRCLE, area.areaDesc, info, area)
                }
            }

            // Rule 3: by name, only for a CLC area without a shape (geometry decides otherwise)
            if (isKnownByNameOnly(area) && areaNameMatches(area.areaDesc, location.name)) {
                return MatchResult(true, MatchRule.GEOCODE, area.areaDesc, info, area)
            }
        }

        // Rule 4: the name of the place came in other letters, such as "Реджайна" for Regina, so it cannot be compared with
        // these names, which are English or French. No shape says that the warning is for elsewhere, and one too many is better
        // than one missed. This is for a file that ECCC has not been seen to send: every recorded one has a shape for each area.
        val unknown = info.areaList.firstOrNull(::isKnownByNameOnly)?.takeIf { hasOtherLetters(location.name) } ?: return null
        return MatchResult(true, MatchRule.GEOCODE, unknown.areaDesc, info, unknown)
    }

    /** A CLC area without a shape. */
    private fun isKnownByNameOnly(area: CapArea): Boolean = area.polygons.isEmpty() && area.circles.isEmpty() &&
        area.geocodes.any { it.valueName.equals("CLC", ignoreCase = true) || it.valueName.endsWith(":CLC", ignoreCase = true) }

    private fun hasOtherLetters(name: String): Boolean =
        name.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }

    private val areaNameSeparators = Regex(" - |,|;| / ")

    /** True when [name] equals the whole of [areaDesc] or one of its parts, ignoring case and accents: Regina is Régina in a French search. */
    internal fun areaNameMatches(areaDesc: String, name: String): Boolean {
        val wanted = withoutAccents(name)
        if (wanted.isEmpty()) return false
        return (areaDesc.split(areaNameSeparators) + areaDesc)
            .any { withoutAccents(it).equals(wanted, ignoreCase = true) }
    }

    private val accents = Regex("""\p{Mn}+""")

    private fun withoutAccents(name: String): String = Normalizer.normalize(name.trim(), Normalizer.Form.NFD).replace(accents, "")

    /**
     * Ray-casting point-in-polygon algorithm
     */
    fun isPointInPolygon(lat: Double, lon: Double, polygon: List<Pair<Double, Double>>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i].first
            val yi = polygon[i].second
            val xj = polygon[j].first
            val yj = polygon[j].second

            // Inclusive crossing test with a 1e-9 epsilon so points exactly on the polygon
            // edge (or within floating-point ULP noise of it) count as inside, matching the
            // inclusive (<=) semantics of the circle rule.
            val intersect = ((yi > lon) != (yj > lon)) &&
                (lat <= (xj - xi) * (lon - yi) / (yj - yi) + xi + 1e-9)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Haversine distance in kilometers
     */
    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0 // Earth radius in kilometers
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
