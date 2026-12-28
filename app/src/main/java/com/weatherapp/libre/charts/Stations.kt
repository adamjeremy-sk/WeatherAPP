// The weather stations and record areas of the bundled list, and which of them fit a place. No service is asked for this.
package com.weatherapp.libre.charts

import android.content.Context
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Canadian climate stations, airports of the world, and areas with Canadian records. */
enum class StationKind { C, A, R }

data class Station(
    val kind: StationKind,
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val elevation: Int?,
    val name: String,
    /** The last column: the French name of a record area, the country of an airport. */
    val extra: String
) {
    val isAmerican: Boolean get() = kind == StationKind.A && extra in ChartPlace.AMERICAN_CODES
}

data class NearStation(val station: Station, val distanceKm: Double)

private const val MAX_DISTANCE_KM = 50.0
private const val MAX_HEIGHT_DIFFERENCE_M = 300.0
private const val EARTH_RADIUS_KM = 6371.0
private const val TRIED_AT_MOST = 3

class Stations(private val all: List<Station>) {

    /**
     * The nearest of [kind] that fit and that [accept] takes, three at most, the nearest first. An elevation that is not
     * known rules nothing out.
     */
    fun fitting(
        kind: StationKind,
        latitude: Double,
        longitude: Double,
        elevation: Double?,
        accept: (Station) -> Boolean = { true }
    ): List<NearStation> = all.asSequence()
        .filter { it.kind == kind && accept(it) }
        .filter { elevation == null || it.elevation == null || abs(it.elevation - elevation) <= MAX_HEIGHT_DIFFERENCE_M }
        .map { NearStation(it, distanceKm(latitude, longitude, it.latitude, it.longitude)) }
        .filter { it.distanceKm <= MAX_DISTANCE_KM }
        .sortedBy { it.distanceKm }
        .take(TRIED_AT_MOST)
        .toList()

    private fun distanceKm(fromLatitude: Double, fromLongitude: Double, toLatitude: Double, toLongitude: Double): Double {
        fun halfSine(degrees: Double) = sin(Math.toRadians(degrees) / 2).let { it * it }
        val across = cos(Math.toRadians(fromLatitude)) * cos(Math.toRadians(toLatitude)) * halfSine(toLongitude - fromLongitude)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(halfSine(toLatitude - fromLatitude) + across))
    }

    companion object {
        const val ASSET = "charts/stations.tsv"

        fun parse(text: String): Stations = Stations(
            text.lineSequence().filter { it.isNotEmpty() }.map { line ->
                val cells = line.split('\t')
                Station(
                    StationKind.valueOf(cells[0]), cells[1], cells[2].toDouble(), cells[3].toDouble(),
                    cells[4].toIntOrNull(), cells[5], cells.getOrElse(6) { "" }
                )
            }.toList()
        )

        fun bundled(context: Context): Stations = context.assets.open(ASSET).use { parse(it.reader().readText()) }
    }
}
