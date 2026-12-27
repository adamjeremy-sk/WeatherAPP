// The map files read and asked on their own, without the app's code: what the globe is held against.
package com.weatherapp.libre.globe

import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

/** Rings as in the files: longitude and latitude in degrees in turn. */
class RawMap {

    val land = read("land")
    val lakes = read("lakes")
    val cities: List<EarthPoint> = bytesOf("cities").let { bytes ->
        List(bytes.int) { (bytes.short / 180.0).let { longitude -> EarthPoint(bytes.short / 180.0, longitude) }.also { bytes.short } }
    }

    private fun bytesOf(name: String): ByteBuffer {
        val file = listOf("src/main/assets/globe", "app/src/main/assets/globe").map { File(it, "$name.bin") }.first { it.isFile }
        return ByteBuffer.wrap(file.readBytes())
    }

    private fun read(name: String): List<DoubleArray> {
        val bytes = bytesOf(name)
        return List(bytes.int) { DoubleArray(2 * bytes.int) { bytes.short / 180.0 } }.also { check(!bytes.hasRemaining()) }
    }

    fun isLand(point: EarthPoint): Boolean =
        land.count { contains(it, point) } % 2 == 1 && lakes.none { contains(it, point) }

    private fun contains(ring: DoubleArray, point: EarthPoint): Boolean {
        val x = point.longitudeDegrees
        val y = point.latitudeDegrees
        var inside = false
        for (i in ring.indices step 2) {
            val j = (i + 2) % ring.size
            if ((ring[i + 1] > y) != (ring[j + 1] > y) && x < ring[i] + (ring[j] - ring[i]) * (y - ring[i + 1]) / (ring[j + 1] - ring[i + 1])) inside = !inside
        }
        return inside
    }

    /** Points on all coasts, at most [stepDegrees] apart. The cuts along the 180th meridian and at the South Pole are no coast. */
    fun coast(stepDegrees: Double): List<EarthPoint> = buildList {
        for (ring in land + lakes) for (i in ring.indices step 2) {
            val j = (i + 2) % ring.size
            val isCut = (abs(ring[i]) == 180.0 && abs(ring[j]) == 180.0) || (ring[i + 1] == -90.0 && ring[j + 1] == -90.0)
            if (isCut) continue
            val steps = Math.ceil(maxOf(abs(ring[j] - ring[i]), abs(ring[j + 1] - ring[i + 1])) / stepDegrees).toInt().coerceAtLeast(1)
            for (k in 0 until steps) {
                val part = k.toDouble() / steps
                add(EarthPoint(ring[i + 1] + (ring[j + 1] - ring[i + 1]) * part, ring[i] + (ring[j] - ring[i]) * part))
            }
        }
    }
}
