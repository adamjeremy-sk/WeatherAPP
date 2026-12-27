// The lights of the cities on the night side: small soft points that run together where many cities are.
package com.weatherapp.libre.globe

import com.weatherapp.theme.GlobeColors
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.sqrt

internal class CityLights(private val cities: SphereCities, private val radius: Float) {

    private val count = cities.sizes.size
    private val x = FloatArray(count)
    private val y = FloatArray(count)
    private val z = FloatArray(count)

    /** The width of each light in pixels, and how strong it is. */
    private val spread = FloatArray(count) { (0.0026f + 0.0052f * cities.sizes[it]) * radius }
    private val strength = FloatArray(count) { 0.34f + 0.62f * cities.sizes[it] }

    fun turnTo(view: GlobeOrientation) {
        for (i in 0 until count) {
            x[i] = view.right(cities.points, 3 * i)
            y[i] = view.up(cities.points, 3 * i)
            z[i] = view.towardsEye(cities.points, 3 * i)
        }
    }

    /** Adds the lights to the square [pixels] with [side] pixels a row, for the Sun in the direction ([sunX], [sunY], [sunZ]) of the view. */
    fun addTo(pixels: IntArray, side: Int, sunX: Float, sunY: Float, sunZ: Float, colours: GlobeColors) {
        val light = pixelOf(colours.cityLight)
        for (i in 0 until count) {
            if (z[i] < NEAR_EDGE) continue
            val on = LightTables.cityLight[LightTables.step(x[i] * sunX + y[i] * sunY + z[i] * sunZ)]
            if (on > 0f) addLight(pixels, side, i, light, on * strength[i] * ((z[i] - NEAR_EDGE) / FULL_INSIDE).coerceAtMost(1f))
        }
    }

    private fun addLight(pixels: IntArray, side: Int, i: Int, light: Int, strength: Float) {
        // The middle of pixel p is at p + 0.5.
        val centerX = side / 2f + x[i] * radius - 0.5f
        val centerY = side / 2f - y[i] * radius - 0.5f
        val reach = spread[i] * REACH
        val perSquare = GLOW_STEPS / (reach * reach)
        for (row in ceil(centerY - reach).toInt()..(centerY + reach).toInt()) {
            val dy = row - centerY
            for (column in ceil(centerX - reach).toInt()..(centerX + reach).toInt()) {
                val dx = column - centerX
                val step = ((dx * dx + dy * dy) * perSquare).toInt()
                if (step >= GLOW_STEPS) continue
                val at = row * side + column
                pixels[at] = mixPixels(pixels[at], light, (GLOW[step] * strength * 256).toInt())
            }
        }
    }

    private companion object {
        /** Lights at the very edge of the globe are left out, and come up from there inwards. */
        const val NEAR_EDGE = 0.06f
        const val FULL_INSIDE = 0.25f

        /** A light ends at this many of its widths. */
        const val REACH = 5f
        const val GLOW_STEPS = 256

        /** By the square of the distance: a small bright middle in a wide, faint glow. */
        val GLOW = FloatArray(GLOW_STEPS) {
            val widths = REACH * sqrt((it + 0.5f) / GLOW_STEPS)
            val edge = 1 - (it + 0.5f) / GLOW_STEPS
            0.84f * exp(-widths * widths / 2) + 0.16f * exp(-widths * widths / 9) * edge
        }
    }
}
