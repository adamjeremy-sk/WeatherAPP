// A line of changing width, drawn as one filled shape so that it has smooth edges and no knots where its parts meet.
package com.weatherapp.libre.globe

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.hypot

internal class PathRibbon(mostPoints: Int) {

    private val x = FloatArray(mostPoints)
    private val y = FloatArray(mostPoints)
    private val halfWidth = FloatArray(mostPoints)
    private var count = 0
    private val shape = Path()

    fun add(x: Float, y: Float, width: Float) {
        if (count == this.x.size) return
        this.x[count] = x
        this.y[count] = y
        halfWidth[count] = width / 2
        count++
    }

    /** Draws the line through the points since the last call, with a round start and end where asked, and forgets them. */
    fun draw(canvas: Canvas, paint: Paint, roundStart: Boolean, roundEnd: Boolean) {
        if (count > 1) {
            shape.rewind()
            for (i in 0 until count) addEdge(i, 1f)
            for (i in count - 1 downTo 0) addEdge(i, -1f)
            shape.close()
            canvas.drawPath(shape, paint)
            if (roundStart) canvas.drawCircle(x[0], y[0], halfWidth[0], paint)
            if (roundEnd) canvas.drawCircle(x[count - 1], y[count - 1], halfWidth[count - 1], paint)
        }
        count = 0
    }

    /** The point beside point [i], to the left or right of the way there; the ends reach a little further, under the next line. */
    private fun addEdge(i: Int, side: Float) {
        val before = (i - 1).coerceAtLeast(0)
        val after = (i + 1).coerceAtMost(count - 1)
        val length = hypot(x[after] - x[before], y[after] - y[before]).coerceAtLeast(1e-3f)
        val alongX = (x[after] - x[before]) / length
        val alongY = (y[after] - y[before]) / length
        val further = if (i == 0) -OVERLAP else if (i == count - 1) OVERLAP else 0f
        val edgeX = x[i] + alongX * further - alongY * halfWidth[i] * side
        val edgeY = y[i] + alongY * further + alongX * halfWidth[i] * side
        if (i == 0 && side > 0) shape.moveTo(edgeX, edgeY) else shape.lineTo(edgeX, edgeY)
    }

    private companion object {
        /** In pixels: hides the fine gap between two lines that end at the same point. */
        const val OVERLAP = 0.6f
    }
}
