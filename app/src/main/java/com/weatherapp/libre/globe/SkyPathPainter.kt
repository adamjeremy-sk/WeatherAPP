// Draws the way of the Sun or the Moon around the globe for the 24 hours around a moment.
package com.weatherapp.libre.globe

import android.graphics.Canvas
import android.graphics.Paint

/**
 * [colours] has one colour for each light at the place in the middle: the first above the first of [limits], sines of altitudes from
 * high to low, and so on. The line is [width] radii of the globe wide, and thins out over the last [taperMillis] at both ends, for
 * the Moon, which does not come back to where it was.
 */
internal class SkyPathPainter(
    private val limits: FloatArray,
    private val colours: IntArray,
    private val width: Float,
    private val taperMillis: Long
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ribbon = PathRibbon(STEPS + 8)
    private val direction = FloatArray(3)
    private var isStart = true

    /** Draws the part before the globe or the part behind it; what the globe hides of that is painted over by the globe. */
    fun draw(canvas: Canvas, frame: GlobeFrame, track: SkyTrack, epochMillis: Long, inFront: Boolean) {
        var drawn = NOTHING
        track.directionAt(epochMillis - SkyTracks.HALF_DAY_MILLIS, direction)
        var x0 = frame.view.right(direction, 0)
        var y0 = frame.view.up(direction, 0)
        var z0 = frame.view.towardsEye(direction, 0)
        for (step in 1..STEPS) {
            track.directionAt(epochMillis - SkyTracks.HALF_DAY_MILLIS + step * SkyTracks.STEP_MILLIS, direction)
            val x1 = frame.view.right(direction, 0)
            val y1 = frame.view.up(direction, 0)
            val z1 = frame.view.towardsEye(direction, 0)
            var from = 0f
            while (from < 1f) {
                val to = nextCut(z0, z1, from)
                val middle = z0 + (z1 - z0) * (from + to) / 2
                val light = if (middle > 0 == inFront) lightAt(middle) else NOTHING
                if (light != drawn) {
                    finish(canvas, drawn, isEnd = light == NOTHING)
                    isStart = drawn == NOTHING
                    if (light != NOTHING) addPoint(frame, x0, y0, z0, x1, y1, z1, from, step)
                    drawn = light
                }
                if (light != NOTHING) addPoint(frame, x0, y0, z0, x1, y1, z1, to, step)
                from = to
            }
            x0 = x1
            y0 = y1
            z0 = z1
        }
        finish(canvas, drawn, isEnd = true)
    }

    /** Where the line goes behind the globe or comes from there it is round, so that a way seen from its side has no flat ends. */
    private fun finish(canvas: Canvas, light: Int, isEnd: Boolean) {
        if (light == NOTHING) return
        paint.color = colours[light]
        ribbon.draw(canvas, paint, isStart, isEnd)
    }

    private fun addPoint(frame: GlobeFrame, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, part: Float, step: Int) {
        val z = z0 + (z1 - z0) * part
        val millisToEnd = SkyTracks.HALF_DAY_MILLIS - Math.abs((step - 1 + part) * SkyTracks.STEP_MILLIS - SkyTracks.HALF_DAY_MILLIS)
        val taper = if (taperMillis == 0L) 1f else (millisToEnd / taperMillis).coerceAtMost(1f)
        ribbon.add(
            frame.skyX(x0 + (x1 - x0) * part), frame.skyY(y0 + (y1 - y0) * part),
            width * frame.radius * GlobeFrame.nearness(z) * strength(z) * taper
        )
    }

    /** The line of the Sun is full in the light and gets thinner from the end of the golden hour until the night. */
    private fun strength(z: Float): Float {
        if (limits.isEmpty()) return 1f
        val light = ((z - limits.last()) / (limits[1] - limits.last())).coerceIn(0f, 1f)
        return NIGHT_STRENGTH + (1 - NIGHT_STRENGTH) * light
    }

    private fun lightAt(z: Float): Int {
        for (i in limits.indices) if (z >= limits[i]) return i
        return limits.size
    }

    /** Where after [from] the line from z [z0] to z [z1] first crosses a limit or goes behind the globe, or 1. */
    private fun nextCut(z0: Float, z1: Float, from: Float): Float {
        var next = 1f
        for (i in -1 until limits.size) {
            val limit = if (i < 0) 0f else limits[i]
            if ((z0 - limit) * (z1 - limit) >= 0) continue
            val cut = (limit - z0) / (z1 - z0)
            if (cut > from + 1e-4f && cut < next) next = cut
        }
        return next
    }

    private companion object {
        const val STEPS = (2 * SkyTracks.HALF_DAY_MILLIS / SkyTracks.STEP_MILLIS).toInt()
        const val NOTHING = -1
        const val NIGHT_STRENGTH = 0.45f
    }
}
