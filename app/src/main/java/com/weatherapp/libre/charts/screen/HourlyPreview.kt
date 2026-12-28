// The way from the hourly forecast into the charts: a small chart above the list, and a button; both open the charts.
package com.weatherapp.libre.charts.screen

import android.app.Activity
import android.view.View
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.HourlyForecast
import com.weatherapp.libre.R
import com.weatherapp.libre.UnitSystem
import com.weatherapp.libre.UnitUtils
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.HourValues
import com.weatherapp.theme.ColorPalette
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Draws what the page has already; no request is made for it. */
class HourlyPreview(private val activity: Activity) {

    private val card: MaterialCardView? = activity.findViewById(R.id.cardHourlyChart)
    private val chart: SmallHoursChart? = activity.findViewById(R.id.chartHourlySmall)
    private val button: View? = activity.findViewById(R.id.btnHourlyCharts)

    /** The light is worked out again only for another place or hour. */
    private var light: Triple<ChartPlace, Instant, List<LightBand>>? = null

    init {
        for (view in listOfNotNull(chart, button)) view.setOnClickListener { ChartsActivity.open(activity) }
    }

    /** Without a place, or with a forecast that does not reach two days, there is no small chart. */
    fun show(place: ChartPlace?, forecast: List<HourlyForecast>, units: UnitSystem, now: Instant) {
        // Whole degrees, as in the list under it
        val values = forecast.map { HourValues(it.time, temperature = it.temperature, isWholeDegrees = true) }
        val table = place?.let { HoursTable.ofForecast(it, now, values, HOURS) }
        card?.visibility = if (table == null) View.GONE else View.VISIBLE
        if (table == null) return
        val words = ChartWords(activity, units, place.zone, table.today)
        val bands = light?.takeIf { it.first == place && it.second == table.start }?.third
            ?: LightBands.between(place, table.start, table.start.plus(HOURS.toLong(), ChronoUnit.HOURS)).also { light = Triple(place, table.start, it) }
        chart?.show(table, bands, words)
        val temperatures = values.filter { it.time >= table.start }.take(HOURS).mapNotNull { it.temperature }
        chart?.contentDescription = activity.getString(
            R.string.cd_chart_preview, UnitUtils.formatTemp(activity, temperatures.min(), units), UnitUtils.formatTemp(activity, temperatures.max(), units)
        )
    }

    fun setPalette(palette: ColorPalette) {
        card?.setCardBackgroundColor(palette.surfaceCard)
        card?.strokeColor = palette.dividerColor
        card?.let { ControlColours(palette).colourAll(it) }
        chart?.setColours(palette.chart)
    }

    private companion object {
        /** From the hour that it is now to the same hour in two days. */
        const val HOURS = 49
    }
}
