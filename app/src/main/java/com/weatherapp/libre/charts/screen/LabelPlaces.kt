// Finds the height at which a number stands beside its line, so that it lies on neither of the two lines where there is room.
package com.weatherapp.libre.charts.screen

import kotlin.math.ceil
import kotlin.math.floor

/** [own] is the line the numbers belong to, [other] the second one; both in pixels from the top, NaN where nothing is known. */
class LabelPlaces(
    private val own: FloatArray,
    private val other: FloatArray,
    private val area: PlotArea,
    private val textSize: Float,
    /** Rain: each value fills its hour down to the ground, and nothing is drawn between two hours. */
    private val isBars: Boolean
) {
    /**
     * The base line of a text of this [width] whose middle is [x], for a value at [height]. Close to the value on its own
     * side; else a little farther out; else on the other side; where every one lies on a line, the first after all.
     */
    fun baseLine(x: Float, width: Float, height: Float, isAbove: Boolean): Float {
        fun above(steps: Float) = height - textSize * (0.6f + steps)
        fun below(steps: Float) = height + textSize * (1.35f + steps)
        val highest = area.top + textSize
        val lowest = area.bottom - textSize * 0.3f
        val nearest = if (isAbove) above(0f) else below(0f)
        val wanted = buildList {
            add(nearest)
            for (step in STEPS) add(if (isAbove) above(step) else below(step))
            if (!isBars) for (step in floatArrayOf(0f) + STEPS) add(if (isAbove) below(step) else above(step))
        }
        return wanted.firstOrNull { it in highest..lowest && !liesOnALine(x, width, it) } ?: nearest.coerceIn(highest, lowest)
    }

    private fun liesOnALine(x: Float, width: Float, baseLine: Float): Boolean {
        val left = (x - width / 2) / area.hourWidth
        val right = (x + width / 2) / area.hourWidth
        // Figures are 0.75 of the letters' size high; the rest is air, so that a line is not taken for a part of them
        val top = baseLine - textSize * 0.95f
        val foot = baseLine + textSize * 0.3f
        if (isBars) {
            return (floor(left).toInt() + 1..ceil(right).toInt()).any { hour ->
                own.getOrElse(hour) { Float.NaN } < foot || other.getOrElse(hour) { Float.NaN } in top..foot
            }
        }
        return crosses(own, left, right, top, foot) || crosses(other, left, right, top, foot)
    }

    /** Whether the line comes between [top] and [foot] from [left] to [right], both in hours. */
    private fun crosses(line: FloatArray, left: Float, right: Float, top: Float, foot: Float): Boolean {
        for (hour in maxOf(0, floor(left).toInt())..minOf(line.lastIndex - 1, floor(right).toInt())) {
            if (line[hour].isNaN() || line[hour + 1].isNaN()) continue
            fun at(position: Float) = line[hour] + (line[hour + 1] - line[hour]) * (position - hour)
            val from = at(maxOf(left, hour.toFloat()))
            val to = at(minOf(right, hour + 1f))
            if (minOf(from, to) <= foot && maxOf(from, to) >= top) return true
        }
        return false
    }

    private companion object {
        /** In heights of the letters. Farther away a number would no longer be seen as its value's. */
        val STEPS = floatArrayOf(0.5f, 1f, 1.5f)
    }
}
