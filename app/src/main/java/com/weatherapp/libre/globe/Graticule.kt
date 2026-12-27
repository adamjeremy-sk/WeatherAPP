// The net of meridians and parallels on the globe, one every 30 degrees: it gives an open sea its roundness.
package com.weatherapp.libre.globe

import android.graphics.Path

internal class Graticule {

    private val path = Path()

    /** The net for a globe of radius 1 around (0, 0), y down as on a canvas. */
    fun turnTo(view: GlobeOrientation): Path {
        path.rewind()
        var drawing = false
        for (i in 0 until POINTS.size / 3) {
            val isNear = view.towardsEye(POINTS, 3 * i) >= 0
            if (isNear) {
                val x = view.right(POINTS, 3 * i)
                val y = -view.up(POINTS, 3 * i)
                if (drawing && i % LINE_POINTS != 0) path.lineTo(x, y) else path.moveTo(x, y)
            }
            drawing = isNear
        }
        return path
    }

    private companion object {
        const val STEP_DEGREES = 2.5
        const val EVERY_DEGREES = 30

        /** A meridian has 60 steps, from 75° south to 75° north, so that they do not crowd at the poles; a parallel is cut in pieces like it. */
        const val LINE_POINTS = 61

        val POINTS: FloatArray = buildList {
            for (longitude in -180 until 180 step EVERY_DEGREES) {
                for (step in 0 until LINE_POINTS) add(EarthPoint(-75 + step * STEP_DEGREES, longitude.toDouble()))
            }
            for (latitude in -60..60 step EVERY_DEGREES) for (piece in 0 until 3) {
                for (step in 0 until LINE_POINTS) add(EarthPoint(latitude.toDouble(), -180 + 120.0 * piece + step * 2))
            }
        }.let { points ->
            FloatArray(3 * points.size).also { points.forEachIndexed { i, point -> writeDirection(point.latitudeDegrees, point.longitudeDegrees, it, 3 * i) } }
        }
    }
}
