// How things look in the charts, and a short piece of each as the chart draws it, to stand before its name in the key.
package com.weatherapp.libre.charts.screen

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import com.weatherapp.theme.ChartColors

/** How something looks in a chart. The last ones are of the days and of the forecasts. */
enum class Sample {
    HAPPENED,
    HAPPENED_OF_MODEL,
    BEFORE,
    FORECAST,
    GUSTS,
    RAIN,
    RAIN_OF_MODEL,
    HIGH,
    LOW,
    PAST_DAYS,
    PAST_DAYS_OF_MODEL,
    COMING_DAYS,
    NORMAL,
    EXTREME,
    WIND,
    WIND_OF_MODEL,
    YOURS;

    val isBar get() = this == RAIN || this == RAIN_OF_MODEL || this == WIND || this == WIND_OF_MODEL || this == NORMAL || this == YOURS
    val isPale get() = this == RAIN_OF_MODEL || this == WIND_OF_MODEL
}

/** On the ground of the page the lines have the same colours as on the chart. [density]: pixels of a dp. */
class KeySample(private val sample: Sample, colours: ChartColors, private val density: Float) : Drawable() {

    private val isBar = sample.isBar

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * if (sample in THICK) 3f else if (sample in OF_MODEL) PaleLine.WIDTH_DP else 2f
        color = when (sample) {
            Sample.HAPPENED, Sample.HAPPENED_OF_MODEL, Sample.FORECAST, Sample.GUSTS, Sample.WIND, Sample.WIND_OF_MODEL, Sample.YOURS -> colours.happened
            Sample.BEFORE -> colours.before
            Sample.RAIN, Sample.RAIN_OF_MODEL -> colours.rain
            Sample.HIGH -> colours.high
            Sample.LOW -> colours.low
            Sample.PAST_DAYS, Sample.PAST_DAYS_OF_MODEL, Sample.COMING_DAYS, Sample.EXTREME -> colours.label
            Sample.NORMAL -> colours.normal
        }
        when (sample) {
            Sample.BEFORE -> pathEffect = DashPathEffect(floatArrayOf(3 * density, 3 * density), 0f)
            Sample.FORECAST, Sample.COMING_DAYS -> pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f)
            else -> Unit
        }
        if (sample in OF_MODEL) alpha = PaleLine.alphaOf(color, colours)
    }

    override fun getIntrinsicWidth() = ((if (isBar || sample == Sample.GUSTS || sample == Sample.EXTREME) 10 else 22) * density).toInt()

    override fun getIntrinsicHeight() = (12 * density).toInt()

    override fun draw(canvas: Canvas) {
        if (sample == Sample.GUSTS) {
            paint.strokeWidth = density
            canvas.drawLine(bounds.exactCenterX(), bounds.top.toFloat(), bounds.exactCenterX(), bounds.bottom.toFloat(), paint)
            canvas.drawLine(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.top.toFloat(), paint)
            return
        }
        if (!isBar) {
            canvas.drawLine(bounds.left.toFloat(), bounds.exactCenterY(), bounds.right.toFloat(), bounds.exactCenterY(), paint)
            return
        }
        paint.style = Paint.Style.FILL
        paint.alpha = if (sample.isPale) HoursPainter.MODEL_ALPHA else HoursPainter.MEASURED_ALPHA
        canvas.drawRect(bounds, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.alpha = HoursPainter.MEASURED_ALPHA
        canvas.drawRect(bounds, paint)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private companion object {
        val OF_MODEL = setOf(Sample.HAPPENED_OF_MODEL, Sample.PAST_DAYS_OF_MODEL)
        val THICK = setOf(Sample.HAPPENED, Sample.HIGH, Sample.LOW, Sample.PAST_DAYS)
    }
}
