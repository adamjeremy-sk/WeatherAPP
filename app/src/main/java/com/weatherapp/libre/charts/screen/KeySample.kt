// A short piece of a line or a bar as the chart draws it, to stand before its name in the key.
package com.weatherapp.libre.charts.screen

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import com.weatherapp.theme.ChartColors

/** On the ground of the page the lines have the same colours as on the chart. [density]: pixels of a dp. */
class KeySample(private val sample: Sample, colours: ChartColors, private val density: Float) : Drawable() {

    private val isBar = sample == Sample.RAIN || sample == Sample.RAIN_OF_MODEL

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * if (sample == Sample.HAPPENED) 3f else 2f
        color = when (sample) {
            Sample.HAPPENED, Sample.FORECAST, Sample.GUSTS -> colours.happened
            Sample.BEFORE -> colours.before
            Sample.RAIN, Sample.RAIN_OF_MODEL -> colours.rain
        }
        when (sample) {
            Sample.BEFORE -> pathEffect = DashPathEffect(floatArrayOf(3 * density, 3 * density), 0f)
            Sample.FORECAST -> pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f)
            else -> Unit
        }
    }

    override fun getIntrinsicWidth() = ((if (isBar || sample == Sample.GUSTS) 10 else 22) * density).toInt()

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
        paint.alpha = if (sample == Sample.RAIN) HoursPainter.MEASURED_ALPHA else HoursPainter.MODEL_ALPHA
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
}
