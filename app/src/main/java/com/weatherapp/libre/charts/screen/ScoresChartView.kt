// How far off each forecast was, as bars: the last 7 and the last 30 days side by side, the model in use marked.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.weatherapp.theme.ChartColors

/** The errors of a model as shares of the greatest one, NaN where there is none, with their texts. */
class ScoreRow(val name: String, val isChosen: Boolean, val shares: FloatArray, val texts: List<String>)

class ScoresChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private val plain = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(14f) }
    private val strong = TextPaint(plain).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gap = dp(8f)
    private val corner = dp(4f)

    private var rows: List<ScoreRow> = emptyList()
    private var titles: List<String> = emptyList()
    private var chosenColour = 0
    private var otherColour = 0
    private var nameWidth = 0f
    private var textWidth = 0f

    init {
        isFocusable = true
    }

    fun setColours(colours: ChartColors) {
        plain.color = colours.label
        strong.color = colours.value
        chosenColour = colours.happened
        otherColour = colours.label
        invalidate()
    }

    /** [titles] stand over the groups of bars. */
    fun show(titles: List<String>, rows: List<ScoreRow>) {
        this.titles = titles
        this.rows = rows
        nameWidth = rows.maxOfOrNull { strong.measureText(it.name) } ?: 0f
        textWidth = rows.flatMap { it.texts }.maxOfOrNull(strong::measureText) ?: 0f
        requestLayout()
        invalidate()
    }

    private val leastRow = strong.textSize * 1.9f
    private val top = strong.textSize * 1.8f

    override fun getSuggestedMinimumHeight() = (top + leastRow * maxOf(rows.size, 1)).toInt()

    override fun onDraw(canvas: Canvas) {
        if (rows.isEmpty()) return
        val left = nameWidth + gap * 2
        val groupWidth = (width - left) / titles.size
        val most = groupWidth - textWidth - gap * 3
        val rowHeight = minOf((height - top) / rows.size, leastRow * 1.8f)
        for (g in titles.indices) canvas.drawText(titles[g], left + g * groupWidth, strong.textSize * 1.1f, plain)
        for (i in rows.indices) {
            val row = rows[i]
            val y = top + i * rowHeight
            val base = y + rowHeight / 2 + strong.textSize * 0.35f
            canvas.drawText(row.name, nameWidth + gap - strong.measureText(row.name), base, if (row.isChosen) strong else plain)
            for (g in titles.indices) {
                val share = row.shares[g]
                val x = left + g * groupWidth
                if (share.isNaN()) continue
                fill.color = if (row.isChosen) chosenColour else otherColour
                fill.alpha = if (row.isChosen) FULL else FAINT
                canvas.drawRoundRect(x, y + rowHeight * 0.18f, x + most * share, y + rowHeight * 0.82f, corner, corner, fill)
                canvas.drawText(row.texts[g], x + most * share + gap, base, strong)
            }
        }
    }

    internal companion object {
        const val FULL = 255

        /** Of the other bars, so that the accent stands out from them in every theme. */
        const val FAINT = 90
    }
}
