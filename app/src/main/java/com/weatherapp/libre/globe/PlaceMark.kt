// The pin in the middle of the globe and the name of the place beside it.
package com.weatherapp.libre.globe

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.weatherapp.theme.GlobeColors
import kotlin.math.hypot

internal class PlaceMark(private val colours: GlobeColors) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        strokeJoin = Paint.Join.ROUND
    }
    internal var layout: StaticLayout? = null
        private set
    private var name = ""
    private var radius = 0f
    private var width = 0f

    /** Sets the name in letters of [letterSize] pixels, on a globe of [radius] pixels. */
    fun set(name: String, letterSize: Float, radius: Float) {
        if (name == this.name && radius == this.radius && layout != null) return
        this.name = name
        this.radius = radius
        layout = if (name.isBlank()) null else wholeName(name, letterSize, (MOST_WIDTH * radius).toInt().coerceAtLeast(1))
        width = layout?.let { shown -> (0 until shown.lineCount).maxOf { shown.getLineWidth(it) } } ?: 0f
    }

    /** The name is never cut: a long one takes more lines, and where a word is wider than the globe allows, smaller letters. */
    private fun wholeName(name: String, letterSize: Float, mostWidth: Int): StaticLayout {
        text.textSize = letterSize
        val widestWord = name.split(' ').maxOf { text.measureText(it) }
        if (widestWord > mostWidth) text.textSize = letterSize * mostWidth / widestWord * 0.98f
        while (true) {
            val lines = StaticLayout.Builder.obtain(name, 0, name.length, text, mostWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).build()
            if (lines.height <= MOST_HEIGHT * radius || text.textSize < 1f) return lines
            text.textSize *= 0.92f
        }
    }

    /** The box of the name as it was last drawn, in pixels. */
    internal val nameBox = RectF()

    /**
     * Draws the pin at ([x], [y]) and the name where it meets neither the Sun nor the Moon, each given with the middle and radius of
     * its picture: above the pin, else below, else to a side; if it meets one everywhere, where it does so least.
     */
    fun draw(canvas: Canvas, x: Float, y: Float, sunX: Float, sunY: Float, sunRadius: Float, moonX: Float, moonY: Float, moonRadius: Float) {
        drawPin(canvas, x, y)
        val lines = layout ?: return
        var least = Float.MAX_VALUE
        val gap = PIN * radius * 1.7f
        val spots = if (width < WIDEST_BESIDE * radius) 4 else 2
        for (spot in 0 until spots) {
            val left = if (spot < 2) x - width / 2 else if (spot == 2) x + gap else x - gap - width
            val top = if (spot == 0) y - gap - lines.height else if (spot == 1) y + gap else y - lines.height / 2f
            val covered = overlap(left, top, lines.height, sunX, sunY, sunRadius) + overlap(left, top, lines.height, moonX, moonY, moonRadius)
            if (covered < least - 0.5f) {
                least = covered
                nameBox.set(left, top, left + width, top + lines.height)
            }
        }
        drawName(canvas, lines, nameBox.left - (lines.width - width) / 2, nameBox.top)
    }

    /** How far a circle reaches into the box of the name. */
    private fun overlap(left: Float, top: Float, height: Int, x: Float, y: Float, radius: Float): Float {
        val dx = x - x.coerceIn(left, left + width)
        val dy = y - y.coerceIn(top, top + height)
        return (radius - hypot(dx, dy)).coerceAtLeast(0f)
    }

    private fun drawPin(canvas: Canvas, x: Float, y: Float) {
        val size = PIN * radius
        paint.color = colours.shadow
        paint.alpha = 90
        canvas.drawCircle(x, y, size * 1.28f, paint)
        paint.color = colours.name
        canvas.drawCircle(x, y, size, paint)
        paint.color = colours.pin
        canvas.drawCircle(x, y, size * 0.68f, paint)
    }

    private fun drawName(canvas: Canvas, lines: StaticLayout, left: Float, top: Float) {
        canvas.save()
        canvas.translate(left, top)
        text.style = Paint.Style.STROKE
        text.strokeWidth = text.textSize * 0.22f
        text.color = colours.shadow
        text.alpha = 170
        lines.draw(canvas)
        text.style = Paint.Style.FILL
        text.color = colours.name
        lines.draw(canvas)
        canvas.restore()
    }

    companion object {
        /** The radius of the pin in radii of the globe. */
        const val PIN = 0.042f

        /** The box of the name, in radii of the globe. */
        private const val MOST_WIDTH = 1.5f
        private const val MOST_HEIGHT = 0.8f
        private const val WIDEST_BESIDE = 0.8f
    }
}
