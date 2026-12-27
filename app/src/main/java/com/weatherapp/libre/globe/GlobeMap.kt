// The map as the globe needs it: land, lakes and cities as directions from the middle of the Earth, worked out once.
package com.weatherapp.libre.globe

import android.content.res.AssetManager
import kotlin.math.IEEErem
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Closed lines on the unit sphere. Ring `r` has the points [starts]`[r]` until [starts]`[r + 1]`, three numbers each in [points].
 * [caps] has four numbers for each ring: the direction of its middle, and the sine of the angle from there to its farthest point.
 */
internal class SphereShapes(val points: FloatArray, val starts: IntArray, val caps: FloatArray) {

    val ringCount: Int get() = starts.size - 1

    companion object {
        /** An edge of the map is straight in longitude and latitude; on the sphere it follows that line in steps of at most this. */
        private const val LONGEST_EDGE_DEGREES = 2.0

        fun of(rings: List<MapRing>): SphereShapes {
            val directions = rings.map(::directionsOf)
            val starts = directions.runningFold(0) { sum, ring -> sum + ring.size / 3 }.toIntArray()
            val points = FloatArray(3 * starts.last())
            val caps = FloatArray(4 * rings.size)
            directions.forEachIndexed { r, ring ->
                ring.copyInto(points, 3 * starts[r])
                capOf(ring).copyInto(caps, 4 * r)
            }
            return SphereShapes(points, starts, caps)
        }

        private fun directionsOf(ring: MapRing): FloatArray {
            val degrees = mutableListOf<Double>()
            for (i in 0 until ring.size) {
                val next = (i + 1) % ring.size
                val longitude = ring.longitude(i).toDouble() / UNITS_PER_DEGREE
                val latitude = ring.latitude(i).toDouble() / UNITS_PER_DEGREE
                val east = (ring.longitude(next).toDouble() / UNITS_PER_DEGREE - longitude).IEEErem(360.0)
                val north = ring.latitude(next).toDouble() / UNITS_PER_DEGREE - latitude
                val steps = ceil(maxOf(abs(east), abs(north)) / LONGEST_EDGE_DEGREES).toInt().coerceAtLeast(1)
                for (step in 0 until steps) degrees += listOf(latitude + north * step / steps, longitude + east * step / steps)
            }
            return FloatArray(degrees.size / 2 * 3).also { for (i in 0 until degrees.size / 2) writeDirection(degrees[2 * i], degrees[2 * i + 1], it, 3 * i) }
        }

        private fun capOf(ring: FloatArray): FloatArray {
            val middle = DoubleArray(3)
            for (i in ring.indices) middle[i % 3] += ring[i].toDouble()
            val length = sqrt(middle.sumOf { it * it }).coerceAtLeast(1e-9)
            for (k in 0..2) middle[k] /= length
            val widest = (ring.indices step 3).maxOf { i ->
                // From the length of the straight line between the two: exact for small shapes too.
                val chord = sqrt((0..2).sumOf { k -> (ring[i + k] - middle[k]).let { it * it } })
                2 * asin((chord / 2).coerceAtMost(1.0))
            }
            val sine = if (widest >= Math.PI / 2) 2.0 else sin(widest) + 1e-4 // 2: never wholly on the far side
            return floatArrayOf(middle[0].toFloat(), middle[1].toFloat(), middle[2].toFloat(), sine.toFloat())
        }
    }
}

/** The cities: their directions, and from 0 to 1 how large each is among them. */
internal class SphereCities(val points: FloatArray, val sizes: FloatArray) {
    companion object {
        /** The file begins at 300,000 people; the largest has 37 million. By the logarithm, as the eye takes it. */
        private const val SMALLEST = 30.0
        private const val LARGEST = 3700.0

        fun of(cities: List<MapCity>): SphereCities {
            val points = FloatArray(3 * cities.size)
            cities.forEachIndexed { i, city -> writeDirection(city.latitudeDegrees, city.longitudeDegrees, points, 3 * i) }
            val sizes = FloatArray(cities.size) { (log10(cities[it].tensOfThousands / SMALLEST) / log10(LARGEST / SMALLEST)).coerceIn(0.0, 1.0).toFloat() }
            return SphereCities(points, sizes)
        }
    }
}

class GlobeMap internal constructor(internal val land: SphereShapes, internal val lakes: SphereShapes, internal val cities: SphereCities) {
    companion object {
        /** Reads and works out the map. Some ten milliseconds: off the main thread. */
        fun read(assets: AssetManager): GlobeMap = GlobeMap(
            land = SphereShapes.of(joinAtAntimeridian(readRings(assets.open("globe/land.bin")))),
            lakes = SphereShapes.of(readRings(assets.open("globe/lakes.bin"))),
            cities = SphereCities.of(readCities(assets.open("globe/cities.bin")))
        )
    }
}
