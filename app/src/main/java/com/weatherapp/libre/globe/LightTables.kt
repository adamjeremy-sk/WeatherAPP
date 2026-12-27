// EarthLight as tables by the sine of the Sun's altitude, which is what each pixel of the globe knows about its light.
package com.weatherapp.libre.globe

import kotlin.math.asin

internal object LightTables {

    /** One step is 0.03° between the horizon and the end of the twilight, which the Sun takes in 7 seconds at the least. */
    private const val STEPS = 4096
    private const val HALF = (STEPS - 1) / 2f

    /** Where in the tables a sine from -1 to 1 is; a rounding error beyond is allowed. */
    fun step(sine: Float): Int = ((sine + 1f) * HALF).toInt()

    private fun altitudeDegrees(step: Int): Double = Math.toDegrees(asin(((step + 0.5) / HALF - 1).coerceAtMost(1.0)))

    /** 0 for day to 255 for night, by [step]. */
    val darkness = IntArray(STEPS) { Math.round(EarthLight.darkness(altitudeDegrees(it)) * (GroundColours.DARK_STEPS - 1)).toInt() }

    /** 0 to 1, by [step]. */
    val cityLight = FloatArray(STEPS) { EarthLight.cityLight(altitudeDegrees(it)).toFloat() }
}
