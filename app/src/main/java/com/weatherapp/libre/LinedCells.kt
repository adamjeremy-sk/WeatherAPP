// Puts the facts of the current weather side by side with thin lines between them, or under each other when a word has no room beside the others.
package com.weatherapp.libre

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

/** All cells are as wide as each other, and those of a line as high as its highest. The lines do not reach the ends of a cell. */
class LinedCells @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    private val mostColumns: Int
    private var columns = 1
    private val line = Paint().apply { strokeWidth = resources.getDimension(R.dimen.cell_stroke) }
    private val inset = resources.getDimension(R.dimen.fact_line_inset)

    init {
        val values = context.obtainStyledAttributes(attrs, R.styleable.LinedCells)
        mostColumns = values.getInt(R.styleable.LinedCells_columns, 2)
        values.recycle()
        setWillNotDraw(false)
    }

    var lineColour: Int
        get() = line.color
        set(colour) {
            line.color = colour
            invalidate()
        }

    private fun cells(): List<View> = (0 until childCount).map(::getChildAt)

    private fun rows(): List<List<View>> = cells().chunked(columns)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        columns = if (cells().all { it.fitsIn(width / mostColumns) }) mostColumns else 1
        val cellWidth = MeasureSpec.makeMeasureSpec(width / columns, MeasureSpec.EXACTLY)
        val anyHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val height = rows().sumOf { row ->
            row.forEach { it.measure(cellWidth, anyHeight) }
            if (levelTexts(row)) row.forEach { it.measure(cellWidth, anyHeight) }
            val highest = row.maxOf { it.measuredHeight }
            row.forEach { it.measure(cellWidth, MeasureSpec.makeMeasureSpec(highest, MeasureSpec.EXACTLY)) }
            highest
        }
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    /** No word is broken; and with larger letters a value, which is bold, stays on one line: "5:01 PM" is not to be read in two. */
    private fun View.fitsIn(width: Int): Boolean = narrowestWidth() <= width && (!context.hasLargerLetters || widestValue() <= width)

    private fun View.widestValue(): Int = when {
        this is TextView -> if (typeface.isBold) paint.measureText(text.toString()).toInt() + 1 else 0
        this is ViewGroup -> paddingLeft + paddingRight + ((0 until childCount).maxOfOrNull { getChildAt(it).widestValue() } ?: 0)
        else -> 0
    }

    /** Gives the first, second, ... text of all cells of [row] as many lines, so that the values stand on one level. Whether that changed one. */
    private fun levelTexts(row: List<View>): Boolean {
        var isChanged = false
        val texts = row.map { cell -> (0 until (cell as ViewGroup).childCount).map(cell::getChildAt) }
        for (level in 0 until texts.minOf { it.size }) {
            val beside = texts.map { it[level] }.filterIsInstance<TextView>()
            val lines = beside.maxOfOrNull { it.lineCount } ?: continue
            for (text in beside.filter { it.minLines != lines }) {
                text.minLines = lines
                isChanged = true
            }
        }
        return isChanged
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        var rowTop = 0
        for (row in rows()) {
            for ((column, cell) in row.withIndex()) {
                val fromStart = column * cell.measuredWidth
                val cellLeft = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - fromStart - cell.measuredWidth else fromStart
                cell.layout(cellLeft, rowTop, cellLeft + cell.measuredWidth, rowTop + cell.measuredHeight)
            }
            rowTop += row.first().measuredHeight
        }
    }

    override fun onDraw(canvas: Canvas) {
        for ((number, row) in rows().withIndex()) {
            val top = row.first().top.toFloat()
            if (number > 0) canvas.drawLine(inset, top, width - inset, top, line)
            for (column in 1 until row.size) {
                val x = (width * column / columns).toFloat()
                canvas.drawLine(x, top + inset, x, row.first().bottom - inset, line)
            }
        }
    }
}
