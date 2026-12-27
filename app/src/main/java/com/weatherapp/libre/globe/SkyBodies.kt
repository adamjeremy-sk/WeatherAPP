// The pictures of the Sun and of the Moon in its phase.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.GlobeColors
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** A soft round spot without a colour of its own: the paint gives it one. Full until [core] of its radius, then fading out. */
internal class SoftSpot(private val core: Float) {
    private val spot = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ALPHA_8).apply {
        val alphas = ByteArray(SIDE * SIDE) {
            val distance = hypot(it % SIDE + 0.5f - SIDE / 2f, it / SIDE + 0.5f - SIDE / 2f) / (SIDE / 2f - 1)
            val left = ((1 - distance) / (1 - core)).coerceIn(0f, 1f)
            Math.round(255 * left * left * (3 - 2 * left)).toByte()
        }
        copyPixelsFromBuffer(ByteBuffer.wrap(alphas))
    }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    fun draw(canvas: Canvas, x: Float, y: Float, radius: Float, colour: Int, alpha: Float) {
        paint.color = ColorUtils.setAlphaComponent(colour, (255 * alpha).toInt())
        box.set(x - radius, y - radius, x + radius, y + radius)
        canvas.drawBitmap(spot, null, box, paint)
    }

    private companion object {
        const val SIDE = 128
    }
}

internal class SunPicture(private val colours: GlobeColors) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = SoftSpot(0.45f)
    private val core = SoftSpot(0.2f)

    /** [z] is the sine of the Sun's altitude at the place in the middle: up in the day it is yellow, low in the golden hour orange. */
    fun draw(canvas: Canvas, x: Float, y: Float, radius: Float, z: Float) {
        val day = ((z - EarthLight.LIMIT_SINES[0]) / SOFT_CHANGE + 0.5f).coerceIn(0f, 1f)
        val colour = ColorUtils.blendARGB(colours.sunGolden, colours.sunDay, day)
        glow.draw(canvas, x, y, radius * GLOW, colour, 0.5f)
        paint.color = colour
        canvas.drawCircle(x, y, radius, paint)
        core.draw(canvas, x, y, radius, colours.sunCore, 0.75f + 0.25f * day)
    }

    companion object {
        /** The glow around the Sun, in radii of the Sun. */
        const val GLOW = 1.6f

        /** The colour changes within 2° of altitude. */
        private const val SOFT_CHANGE = 0.035f
    }
}

internal class MoonPicture(private val colours: GlobeColors) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lit = Path()

    /** [litShare] is the lit part of the disc from 0 to 1; its side is turned towards the Sun, drawn at ([sunX], [sunY]). */
    fun draw(canvas: Canvas, x: Float, y: Float, radius: Float, litShare: Float, sunX: Float, sunY: Float) {
        paint.color = colours.moonEdge
        canvas.drawCircle(x, y, radius, paint)
        val disc = radius * (1 - EDGE)
        paint.color = colours.moonDark
        canvas.drawCircle(x, y, disc, paint)

        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(Math.toDegrees(atan2(sunY - y, sunX - x).toDouble()).toFloat())
        writeLitPart(disc, litShare)
        paint.color = colours.moonLit
        canvas.drawPath(lit, paint)
        canvas.restore()
    }

    /** The lit half circle to the right, and the line between light and dark: half of an ellipse, bulging to the left when more is lit. */
    private fun writeLitPart(radius: Float, litShare: Float) {
        val bulge = radius * abs(2 * litShare - 1)
        lit.rewind()
        lit.arcTo(-radius, -radius, radius, radius, -90f, 180f, true)
        lit.arcTo(-bulge, -radius, bulge, radius, 90f, if (litShare > 0.5f) 180f else -180f, false)
        lit.close()
    }

    private companion object {
        /** The width of the edge, in radii of the Moon: it shows the disc on a page as light as the Moon. */
        const val EDGE = 0.1f
    }
}
