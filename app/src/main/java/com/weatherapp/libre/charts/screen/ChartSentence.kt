// A sentence in the middle of a chart that has nothing to draw, on a ground of its own.
package com.weatherapp.libre.charts.screen

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import com.weatherapp.theme.ChartColors

/** The lines are set again only for another width or text. */
class ChartSentence(private val resources: Resources) {

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, resources.displayMetrics) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ground = RectF()
    private val margin = dp(16f)
    private val dp6 = dp(6f)
    private var layout: StaticLayout? = null
    private var shown = 0

    fun setColours(colours: ChartColors) {
        paint.color = colours.value
        fill.color = colours.today
    }

    /** [text] in the middle of [area], whose left edge is at [left]. */
    fun draw(canvas: Canvas, area: PlotArea, left: Float, text: Int) {
        val width = (area.width - margin * 2).toInt().coerceAtLeast(1)
        val layout = layout?.takeIf { it.width == width && shown == text } ?: run {
            val words = resources.getString(text)
            StaticLayout.Builder.obtain(words, 0, words.length, paint, width).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        }.also {
            layout = it
            shown = text
        }
        canvas.save()
        canvas.translate(left + margin, (area.top + area.bottom - layout.height) / 2)
        ground.set(layout.getLineLeft(0) - dp6 * 2, -dp6, layout.getLineRight(0) + dp6 * 2, layout.height + dp6)
        for (i in 1 until layout.lineCount) ground.union(layout.getLineLeft(i) - dp6 * 2, 0f, layout.getLineRight(i) + dp6 * 2, 1f)
        canvas.drawRoundRect(ground, dp6, dp6, fill)
        layout.draw(canvas)
        canvas.restore()
    }
}
