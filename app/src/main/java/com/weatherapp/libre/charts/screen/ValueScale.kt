// The one scale of a chart: from which value to which it goes, and the round values at which its lines are.
package com.weatherapp.libre.charts.screen

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Values are in the unit that the user has chosen. */
class ValueScale(val low: Double, val high: Double, val step: Double, private val firstLine: Double = low) {

    val lines: List<Double> = generateSequence(0) { it + 1 }.map { firstLine + it * step }.takeWhile { it <= high + step / 100 }.toList()

    /** 0 at the foot of the chart to 1 at its top. */
    fun heightOf(value: Double): Float = ((value - low) / (high - low)).toFloat()

    companion object {
        private val ROUND_STEPS = listOf(1.0, 2.0, 5.0, 10.0)
        private const val MOST_LINES = 5
        private const val ROOM = 0.06

        /** Around [values], with a line at both ends. [fromZero] for what cannot be under it, then at least up to [least]. */
        fun around(values: List<Double>, fromZero: Boolean, least: Double): ValueScale {
            val least = maxOf(least, (values.maxOrNull() ?: 0.0) - (values.minOrNull() ?: 0.0))
            // A little room beyond the values for their numbers
            val lowest = if (fromZero) 0.0 else (values.minOrNull() ?: 0.0) - least * ROOM
            val highest = maxOf(values.maxOrNull() ?: lowest, lowest + least) + least * ROOM
            val step = roundStep((highest - lowest) / MOST_LINES)
            val low = floor(lowest / step) * step
            return ValueScale(low, ceil(highest / step) * step, step)
        }

        /** From [low] to [high] exactly, with lines at the round values between them, [mostLines] or a few more. */
        fun exactly(low: Double, high: Double, mostLines: Int): ValueScale {
            val step = roundStep((high - low) / mostLines)
            return ValueScale(low, high, step, firstLine = ceil(low / step) * step)
        }

        private fun roundStep(least: Double): Double {
            val power = 10.0.pow(floor(log10(least)))
            return ROUND_STEPS.first { it * power >= least * 0.999 } * power
        }
    }
}
