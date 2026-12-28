// A line of a chart as smooth paths that never go beyond the values, one for each day, so that only those in sight are drawn; where a value is missing it has a gap.
package com.weatherapp.libre.charts.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** Positions are in pixels from the first hour. */
class ChartLine private constructor(private val pieces: List<Piece>) {

    private class Piece(val left: Float, val right: Float, val path: Path)

    fun draw(canvas: Canvas, paint: Paint, left: Float, right: Float) {
        for (i in pieces.indices) {
            val piece = pieces[i]
            if (piece.right >= left && piece.left <= right) canvas.drawPath(piece.path, paint)
        }
    }

    companion object {
        private const val HOURS_A_PIECE = 24

        /** [heights] has a height for each hour, NaN for a value that is missing. A value between two gaps is a short dash. */
        fun through(heights: FloatArray, hourWidth: Float): ChartLine {
            val pieces = mutableListOf<Piece>()
            val slopes = slopes(heights)
            var i = 0
            while (i < heights.size) {
                if (heights[i].isNaN()) {
                    i++
                    continue
                }
                val first = i
                val path = Path().apply { moveTo(first * hourWidth, heights[first]) }
                while (i + 1 < heights.size && !heights[i + 1].isNaN() && i - first < HOURS_A_PIECE) {
                    val third = hourWidth / 3
                    path.cubicTo(
                        i * hourWidth + third, heights[i] + slopes[i] / 3,
                        (i + 1) * hourWidth - third, heights[i + 1] - slopes[i + 1] / 3,
                        (i + 1) * hourWidth, heights[i + 1]
                    )
                    i++
                }
                if (i == first) path.rLineTo(hourWidth / 3, 0f)
                pieces += Piece(first * hourWidth, (i + 1) * hourWidth, path)
                // A piece that ends for its length alone goes on from the same hour.
                if (i == first || i + 1 >= heights.size || heights[i + 1].isNaN()) i++
            }
            return ChartLine(pieces)
        }

        /** How steep the line is at each hour: flat where it turns and at its ends, else between the steps before and after (Fritsch and Carlson). */
        private fun slopes(heights: FloatArray) = FloatArray(heights.size) { i ->
            val before = if (i > 0) heights[i] - heights[i - 1] else Float.NaN
            val after = if (i < heights.lastIndex) heights[i + 1] - heights[i] else Float.NaN
            if (before * after > 0) 2 * before * after / (before + after) else 0f
        }
    }
}
