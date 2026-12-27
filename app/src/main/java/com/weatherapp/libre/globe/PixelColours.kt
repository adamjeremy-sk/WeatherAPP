// Colours as the pixels of a bitmap hold them, for the drawing of the ground pixel by pixel.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.GlobeColors
import java.nio.IntBuffer

/** [share] of [over] on [pixel], both opaque or already multiplied by their alpha; [share] from 0 to 256. */
internal fun mixPixels(pixel: Int, over: Int, share: Int): Int {
    val redAndBlue = pixel and ODD_BYTES
    val greenAndAlpha = (pixel ushr 8) and ODD_BYTES
    val mixedRedAndBlue = redAndBlue + ((((over and ODD_BYTES) - redAndBlue) * share) shr 8)
    val mixedGreenAndAlpha = greenAndAlpha + (((((over ushr 8) and ODD_BYTES) - greenAndAlpha) * share) shr 8)
    return (mixedRedAndBlue and ODD_BYTES) or ((mixedGreenAndAlpha and ODD_BYTES) shl 8)
}

private const val ODD_BYTES = 0xFF00FF

/**
 * An opaque colour in the order of a bitmap's memory. Android has red in the lowest byte, the computer that runs the tests may have
 * blue there, so a bitmap is asked.
 */
internal fun pixelOf(colour: Int): Int {
    val lowest = if (IS_RED_LOWEST) Color.red(colour) else Color.blue(colour)
    val third = if (IS_RED_LOWEST) Color.blue(colour) else Color.red(colour)
    return (0xFF shl 24) or (third shl 16) or (Color.green(colour) shl 8) or lowest
}

private val IS_RED_LOWEST: Boolean by lazy {
    val pixel = IntBuffer.allocate(1)
    Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.copyPixelsToBuffer(pixel)
    pixel[0] and 0xFF == 0xFF
}

/** The colours of the ground: for each share of land and each darkness one pixel, ready to be written. */
internal class GroundColours(colours: GlobeColors) {

    /** At [landStep] + darkness. */
    val table = IntArray(LAND_STEPS * DARK_STEPS)

    init {
        for (dark in 0 until DARK_STEPS) {
            val darkness = dark / (DARK_STEPS - 1f)
            val sea = inTheLight(colours.sea, colours.seaNight, colours.dusk, darkness)
            val land = inTheLight(colours.land, colours.landNight, colours.dusk, darkness)
            for (step in 0 until LAND_STEPS) {
                table[step * DARK_STEPS + dark] = pixelOf(ColorUtils.blendARGB(sea, land, step / (LAND_STEPS - 1f)))
            }
        }
    }

    private fun inTheLight(day: Int, night: Int, dusk: Int, darkness: Float): Int {
        val dusky = MOST_DUSK * 4 * darkness * (1 - darkness)
        return ColorUtils.blendARGB(ColorUtils.blendARGB(day, night, darkness), dusk, dusky)
    }

    /** [cover] is the byte of the [LandMask], [dark] the darkness from 0 to 255. */
    fun at(cover: Byte, dark: Int): Int = table[landStep(cover) + dark]

    companion object {
        const val DARK_STEPS = 256

        /** Where in the table the colours for a byte of the [LandMask] begin. */
        fun landStep(cover: Byte): Int = (((cover.toInt() and 0xFF) + 4) shr 3) * DARK_STEPS

        private const val LAND_STEPS = 33

        /** The colour of the dusk lies over the ground most where half of the light is gone, and there this much. */
        private const val MOST_DUSK = 0.22f
    }
}
