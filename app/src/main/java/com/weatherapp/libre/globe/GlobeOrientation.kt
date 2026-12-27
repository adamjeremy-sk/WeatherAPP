// How the globe is turned: which point of the Earth is in the middle, and the smooth turn from one such view to another.
package com.weatherapp.libre.globe

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns a direction from the middle of the Earth into the view: x to the right, y up, z towards the eye. The view is orthographic:
 * x and y are what is drawn, in radii of the globe, and z tells front from back. With a place in the middle and north up, z is also
 * the sine of the altitude at which something in that direction stands in the sky of the place.
 */
class GlobeOrientation private constructor(private val rows: FloatArray) {

    constructor() : this(FloatArray(9)) { centerOn(EarthPoint(0.0, 0.0)) }

    /** Puts [place] in the middle, north up. At a pole, up is the direction that its longitude gives. */
    fun centerOn(place: EarthPoint) {
        val latitude = Math.toRadians(place.latitudeDegrees)
        val longitude = Math.toRadians(place.longitudeDegrees)
        set(0, -sin(longitude), cos(longitude), 0.0)
        set(3, -sin(latitude) * cos(longitude), -sin(latitude) * sin(longitude), cos(latitude))
        set(6, cos(latitude) * cos(longitude), cos(latitude) * sin(longitude), sin(latitude))
    }

    private fun set(at: Int, x: Double, y: Double, z: Double) {
        rows[at] = x.toFloat()
        rows[at + 1] = y.toFloat()
        rows[at + 2] = z.toFloat()
    }

    fun right(points: FloatArray, at: Int): Float = along(0, points, at)
    fun up(points: FloatArray, at: Int): Float = along(3, points, at)
    fun towardsEye(points: FloatArray, at: Int): Float = along(6, points, at)

    private fun along(row: Int, points: FloatArray, at: Int): Float =
        rows[row] * points[at] + rows[row + 1] * points[at + 1] + rows[row + 2] * points[at + 2]

    fun copyFrom(other: GlobeOrientation) {
        other.rows.copyInto(rows)
    }

    fun isSameAs(other: GlobeOrientation): Boolean = rows.contentEquals(other.rows)

    /** The turn as a unit quaternion (w, x, y, z), by way of its largest part, so that no turn is lost to rounding. */
    internal fun writeQuaternion(into: DoubleArray) {
        val r = rows
        fun m(row: Int, column: Int) = r[3 * row + column].toDouble()
        val trace = m(0, 0) + m(1, 1) + m(2, 2)
        if (trace > 0) {
            val s = 2 * sqrt(1 + trace)
            into[0] = s / 4
            into[1] = (m(2, 1) - m(1, 2)) / s
            into[2] = (m(0, 2) - m(2, 0)) / s
            into[3] = (m(1, 0) - m(0, 1)) / s
        } else {
            val i = if (m(0, 0) >= m(1, 1) && m(0, 0) >= m(2, 2)) 0 else if (m(1, 1) >= m(2, 2)) 1 else 2
            val j = (i + 1) % 3
            val k = (i + 2) % 3
            val s = 2 * sqrt((1 + m(i, i) - m(j, j) - m(k, k)).coerceAtLeast(0.0))
            into[0] = (m(k, j) - m(j, k)) / s
            into[1 + i] = s / 4
            into[1 + j] = (m(j, i) + m(i, j)) / s
            into[1 + k] = (m(k, i) + m(i, k)) / s
        }
    }

    internal fun setQuaternion(w: Double, x: Double, y: Double, z: Double) {
        set(0, 1 - 2 * (y * y + z * z), 2 * (x * y - w * z), 2 * (x * z + w * y))
        set(3, 2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x))
        set(6, 2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y))
    }
}

/**
 * The shortest turn of the ball from one view to another, about one fixed axis. It is even everywhere, also over a pole, where a
 * way that kept north up would spin the globe round.
 */
class GlobeTurn {
    private val from = DoubleArray(4)
    private val to = DoubleArray(4)
    private var halfAngle = 0.0

    fun set(start: GlobeOrientation, end: GlobeOrientation) {
        start.writeQuaternion(from)
        end.writeQuaternion(to)
        var cosine = 0.0
        for (i in 0..3) cosine += from[i] * to[i]
        // A quaternion and its negative are the same turn; the pair that is closer gives the shorter way.
        if (cosine < 0) for (i in 0..3) to[i] = -to[i]
        halfAngle = acos(abs(cosine).coerceAtMost(1.0))
    }

    /** Writes the view at [part] of the way, 0 to 1, into [into]. */
    fun at(part: Double, into: GlobeOrientation) {
        val sine = sin(halfAngle)
        val a = if (sine < 1e-6) 1 - part else sin((1 - part) * halfAngle) / sine
        val b = if (sine < 1e-6) part else sin(part * halfAngle) / sine
        into.setQuaternion(
            a * from[0] + b * to[0], a * from[1] + b * to[1], a * from[2] + b * to[2], a * from[3] + b * to[3]
        )
    }
}
