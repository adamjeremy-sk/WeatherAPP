// The ways of the Sun and the Moon over the Earth for some days, worked out once so that any moment of them can be drawn at once.
package com.weatherapp.libre.globe

import java.time.Instant
import kotlin.math.IEEErem
import kotlin.math.cos
import kotlin.math.sin

/**
 * The points under one body, one every [SkyTracks.STEP_MILLIS] from [startMillis] on. Between two of them latitude and longitude
 * run evenly; for the Moon, the faster one, that is right within 0.001°.
 */
class SkyTrack(private val startMillis: Long, points: List<EarthPoint>) {

    val size = points.size
    private val latitudes = DoubleArray(size) { points[it].latitudeDegrees }

    /** Without the jump from -180° to 180°: each longitude is that of the point before and the way between them. */
    private val longitudes = DoubleArray(size).also { unbroken ->
        for (i in points.indices) {
            val longitude = points[i].longitudeDegrees
            unbroken[i] = if (i == 0) longitude else unbroken[i - 1] + (longitude - unbroken[i - 1]).IEEErem(360.0)
        }
    }

    /** Writes the direction from the middle of the Earth at [epochMillis] into [into]: x to 0° E, y to 90° E, z to the North Pole. */
    fun directionAt(epochMillis: Long, into: FloatArray) {
        val steps = ((epochMillis - startMillis).toDouble() / SkyTracks.STEP_MILLIS).coerceIn(0.0, size - 1.0)
        val before = steps.toInt().coerceAtMost(size - 2)
        val part = steps - before
        writeDirection(
            latitudes[before] + (latitudes[before + 1] - latitudes[before]) * part,
            longitudes[before] + (longitudes[before + 1] - longitudes[before]) * part,
            into, 0
        )
    }
}

/** Both ways, for [REACH_MILLIS] before and after [madeForMillis] and the half days that a picture shows beyond its moment. */
class SkyTracks private constructor(private val madeForMillis: Long, val sun: SkyTrack, val moon: SkyTrack) {

    /** Whether the 24 hours around [epochMillis] can be drawn. */
    fun covers(epochMillis: Long): Boolean = Math.abs(epochMillis - madeForMillis) <= REACH_MILLIS

    /** Whether, from [epochMillis], a whole day can be played on or taken back. If not, new ways are due while these still serve. */
    fun coversDayAround(epochMillis: Long): Boolean = Math.abs(epochMillis - madeForMillis) <= REACH_MILLIS - DAY_MILLIS

    companion object {
        const val STEP_MILLIS = 600_000L
        const val DAY_MILLIS = 24 * 3_600_000L
        const val HALF_DAY_MILLIS = DAY_MILLIS / 2
        private const val REACH_MILLIS = DAY_MILLIS + 6 * 3_600_000L

        /** Some milliseconds of work: off the main thread. */
        fun around(epochMillis: Long): SkyTracks {
            val start = epochMillis - REACH_MILLIS - HALF_DAY_MILLIS
            val moments = (start..epochMillis + REACH_MILLIS + HALF_DAY_MILLIS step STEP_MILLIS).map(Instant::ofEpochMilli)
            return SkyTracks(epochMillis, SkyTrack(start, moments.map(::pointUnderSun)), SkyTrack(start, moments.map(::pointUnderMoon)))
        }
    }
}

/** The direction of a point of the Earth from its middle, as three numbers from [at] on. */
internal fun writeDirection(latitudeDegrees: Double, longitudeDegrees: Double, into: FloatArray, at: Int) {
    val latitude = Math.toRadians(latitudeDegrees)
    val longitude = Math.toRadians(longitudeDegrees)
    into[at] = (cos(latitude) * cos(longitude)).toFloat()
    into[at + 1] = (cos(latitude) * sin(longitude)).toFloat()
    into[at + 2] = sin(latitude).toFloat()
}
