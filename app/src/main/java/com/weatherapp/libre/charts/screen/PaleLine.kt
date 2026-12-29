// How a line of the model's own past looks beside a measured one: thinner, and as pale as it can be and still be seen in the theme.
package com.weatherapp.libre.charts.screen

import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.ChartColors

object PaleLine {
    const val WIDTH_DP = 1.6f

    /** What is drawn needs this contrast to its ground (WCAG 2.2). */
    private const val LEAST_CONTRAST = 3.0
    private const val PALEST = 120
    private const val STEP = 5

    /** The alpha of [colour] for the palest line that has the contrast on all grounds of a chart. */
    fun alphaOf(colour: Int, colours: ChartColors): Int = (PALEST..FULL step STEP).firstOrNull { alpha ->
        listOf(colours.night, colours.day, colours.today).all { ground ->
            ColorUtils.calculateContrast(ColorUtils.compositeColors(ColorUtils.setAlphaComponent(colour, alpha), ground), ground) >= LEAST_CONTRAST
        }
    } ?: FULL

    private const val FULL = 255
}
