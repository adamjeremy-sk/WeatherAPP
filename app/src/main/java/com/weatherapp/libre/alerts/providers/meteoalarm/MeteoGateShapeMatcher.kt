// Decides whether a GeoJSON Polygon or MultiPolygon holds a location.
package com.weatherapp.libre.alerts.providers.meteoalarm

import com.google.gson.JsonArray
import com.weatherapp.libre.alerts.AlertMatcher

/** Every answer is null when the geometry cannot be read, which is not the same as "outside". */
object MeteoGateShapeMatcher {

    /** True when the location is in one of the polygons and in none of that polygon's holes. */
    fun holds(geometry: MeteoGateGeometry?, latitude: Double, longitude: Double): Boolean? =
        polygonsOf(geometry)?.any { rings ->
            AlertMatcher.isPointInPolygon(latitude, longitude, rings.first()) &&
                rings.drop(1).none { hole -> AlertMatcher.isPointInPolygon(latitude, longitude, hole) }
        }

    /** True when the location is in the smallest box around the geometry, or on its edge. */
    fun boxHolds(geometry: MeteoGateGeometry?, latitude: Double, longitude: Double): Boolean? {
        val points = polygonsOf(geometry)?.flatMap { rings -> rings.first() } ?: return null
        return latitude in points.minOf { it.first }..points.maxOf { it.first } &&
            longitude in points.minOf { it.second }..points.maxOf { it.second }
    }

    /** The polygons, each an outer ring and then its holes, as (latitude, longitude) pairs; null when unreadable. */
    private fun polygonsOf(geometry: MeteoGateGeometry?): List<List<List<Pair<Double, Double>>>>? {
        return try {
            val coordinates = geometry?.coordinates?.asJsonArray ?: return null
            val polygons = when (geometry.type) {
                "Polygon" -> listOf(ringsOf(coordinates))
                "MultiPolygon" -> coordinates.map { ringsOf(it.asJsonArray) }
                else -> return null
            }
            polygons.takeIf { it.isNotEmpty() && it.all { rings -> rings.isNotEmpty() && rings.first().size >= 3 } }
        } catch (e: RuntimeException) {
            // Gson's answer to an element of another kind than expected; the caller turns null into a failure.
            null
        }
    }

    // GeoJSON gives longitude first, AlertMatcher takes latitude first.
    private fun ringsOf(polygon: JsonArray): List<List<Pair<Double, Double>>> = polygon.map { ring ->
        ring.asJsonArray.map { position -> position.asJsonArray.let { it[1].asDouble to it[0].asDouble } }
    }
}
