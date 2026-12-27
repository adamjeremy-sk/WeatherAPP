// Reads the map files of assets/globe (made by docs/tools/globe-data/make.py) and joins the shapes that they cut along the 180th meridian.
package com.weatherapp.libre.globe

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.abs

/** The files count in units of 1/180 degree. */
internal const val UNITS_PER_DEGREE = 180

private const val ANTIMERIDIAN = 180 * UNITS_PER_DEGREE
private const val POLE = 90 * UNITS_PER_DEGREE

/** A closed line on the map: longitude and latitude in turn, in units of 1/180 degree; the first point is not repeated at the end. */
internal class MapRing(val coordinates: IntArray) {
    val size: Int get() = coordinates.size / 2
    fun longitude(i: Int): Int = coordinates[2 * i]
    fun latitude(i: Int): Int = coordinates[2 * i + 1]
}

/** The rings of a file. A ring that stands in it twice (Lake Volta does) comes once: filled even-odd, two would be none. */
internal fun readRings(stream: InputStream): List<MapRing> = DataInputStream(stream.buffered()).use { input ->
    List(input.readInt()) { IntArray(2 * input.readInt()) { input.readShort().toInt() } }
        .distinctBy { it.asList() }.map(::MapRing)
}

/** A city: where it is and its people in units of 10,000. */
internal class MapCity(val longitudeDegrees: Double, val latitudeDegrees: Double, val tensOfThousands: Int)

internal fun readCities(stream: InputStream): List<MapCity> = DataInputStream(stream.buffered()).use { input ->
    List(input.readInt()) {
        MapCity(input.readShort().toDouble() / UNITS_PER_DEGREE, input.readShort().toDouble() / UNITS_PER_DEGREE, input.readShort().toInt())
    }
}

/**
 * The same shapes without the cut along the 180th meridian and without the detour of Antarctica to the pole: those edges are no
 * coast, and drawn on a globe they would be a seam. What is left of the rings there is joined end to start, where both have the
 * same latitude. A piece without a partner is closed by itself, along the meridian, as it was.
 */
internal fun joinAtAntimeridian(rings: List<MapRing>): List<MapRing> {
    val (cut, whole) = rings.partition { ring -> (0 until ring.size).any { ring.isCut(it) } }
    val pieces = cut.flatMap(::piecesOf).toMutableList()
    val joined = mutableListOf<MapRing>()
    while (pieces.isNotEmpty()) {
        var line = pieces.removeAt(0)
        while (line.last() != line[1]) {
            val next = pieces.indexOfFirst { it[1] == line.last() }
            if (next < 0) break
            line += pieces.removeAt(next).drop(2)
        }
        // Where the line comes back to its first point, that point is not repeated.
        joined += MapRing((if (line.last() == line[1]) line.dropLast(2) else line).toIntArray())
    }
    return whole + joined
}

/** Whether the edge from point [i] to the next runs along the 180th meridian or on the South Pole, which this map draws as a line. */
private fun MapRing.isCut(i: Int): Boolean {
    val next = (i + 1) % size
    return (abs(longitude(i)) == ANTIMERIDIAN && abs(longitude(next)) == ANTIMERIDIAN) || (latitude(i) == -POLE && latitude(next) == -POLE)
}

/** The lines that stay when the cut edges of [ring] are taken out, each as longitude and latitude in turn. */
private fun piecesOf(ring: MapRing): List<List<Int>> {
    val afterCut = (0 until ring.size).first { ring.isCut(it) } + 1
    val pieces = mutableListOf(mutableListOf<Int>())
    for (k in 0 until ring.size) {
        val i = (afterCut + k) % ring.size
        pieces.last() += listOf(ring.longitude(i), ring.latitude(i))
        if (ring.isCut(i)) pieces += mutableListOf<Int>()
    }
    return pieces.filter { it.size > 2 }
}
