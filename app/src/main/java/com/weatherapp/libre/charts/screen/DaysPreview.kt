// The way from the seven-day forecast into the charts: a small chart of the coming days above the list, and a button.
package com.weatherapp.libre.charts.screen

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.DailyData
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.UnitUtils
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.DayValues
import com.weatherapp.theme.ChartColors
import com.weatherapp.theme.ColorPalette
import java.time.Instant
import java.time.LocalDate

/** Draws what the page has already; no request is made for it. */
class DaysPreview(private val activity: Activity) {

    private val card: MaterialCardView? = activity.findViewById(R.id.cardDaysChart)
    private val chart: SmallDaysChart? = activity.findViewById(R.id.chartDaysSmall)
    private val button: View? = activity.findViewById(R.id.btnDaysCharts)

    init {
        for (view in listOfNotNull(chart, button)) view.setOnClickListener { ChartsActivity.openDays(activity) }
    }

    /** From today on, the days that have a high and a low; with fewer than two there is no small chart. */
    fun show(place: ChartPlace?, daily: DailyData?, units: UnitSystem, now: Instant) {
        val today = place?.let { now.atZone(it.zone).toLocalDate() }
        val days = daily?.time.orEmpty().mapIndexedNotNull { i, time ->
            val high = daily?.temperatureMax?.getOrNull(i) ?: return@mapIndexedNotNull null
            val low = daily.temperatureMin?.getOrNull(i) ?: return@mapIndexedNotNull null
            DayValues(LocalDate.parse(time), temperatureMax = high, temperatureMin = low)
        }.filter { today != null && it.date >= today }.take(DAYS)
        card?.visibility = if (days.size < 2) View.GONE else View.VISIBLE
        if (place == null || today == null || days.size < 2) return
        chart?.show(DaysTable.ofForecast(today, days), ChartWords(activity, units, place.zone, today))
        chart?.contentDescription = activity.getString(
            R.string.cd_chart_preview_days,
            UnitUtils.formatTemp(activity, days.minOf { it.temperatureMin!! }, units), UnitUtils.formatTemp(activity, days.maxOf { it.temperatureMax!! }, units)
        )
    }

    fun setPalette(palette: ColorPalette) {
        card?.setCardBackgroundColor(palette.surfaceCard)
        card?.strokeColor = palette.dividerColor
        card?.let { ControlColours(palette).colourAll(it) }
        chart?.setColours(palette.chart, palette.surfaceCard)
    }

    private companion object {
        const val DAYS = 7
    }
}

/** The highs and lows with their numbers; no scale, no normal values. */
class SmallDaysChart @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val painter = DaysPainter(resources)
    private var newPlot: (() -> DaysPlot)? = null
    private var plot: DaysPlot? = null

    fun setColours(colours: ChartColors, ground: Int) {
        painter.setColours(colours, ground)
        invalidate()
    }

    fun show(table: DaysTable, words: ChartWords) {
        newPlot = {
            val area = painter.area(width, height, words, Measure.TEMPERATURE, table.days.size, withScale = false)
            DaysPlot(table, Measure.TEMPERATURE, words, area, painter.small, painter.strong, withNormals = false)
        }
        plot = null
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(painter.smallHeight, heightMeasureSpec))

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        plot = null
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0) return
        painter.draw(canvas, plot ?: newPlot?.invoke()?.also { plot = it } ?: return, picked = -1)
    }
}
