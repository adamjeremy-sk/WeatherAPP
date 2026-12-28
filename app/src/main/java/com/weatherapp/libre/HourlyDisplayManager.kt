package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.screen.DaysPreview
import com.weatherapp.libre.charts.screen.HourlyPreview
import java.time.Instant

class HourlyDisplayManager(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences
) {

    var hourlyAdapter: HourlyForecastAdapter = HourlyForecastAdapter()
    private var cachedHourlyForecasts: List<HourlyForecast> = emptyList()
    private var locationTimezoneStr: String? = null
    private var shownPlace: LocationItem? = null
    private var chartPlace: ChartPlace? = null
    private var daily: DailyData? = null
    private val preview by lazy { HourlyPreview(activity) }
    private val daysPreview by lazy { DaysPreview(activity) }

    fun setupRecyclerView() {
        val rv = activity.findViewById<RecyclerView>(R.id.rvInlineHourly) ?: return
        rv.layoutManager = LinearLayoutManager(activity)
        rv.adapter = hourlyAdapter
    }

    /** Shows the hours of [response]; null, a place without a forecast, empties the list. */
    fun updateHourlyData(response: WeatherResponse?, timezone: String?, place: LocationItem) {
        locationTimezoneStr = timezone
        shownPlace = place
        daily = response?.daily
        chartPlace = response?.let { ChartPlace.of(place, it) }
        cachedHourlyForecasts = response?.let(HourlyMapper::mapHourly).orEmpty()
        rebuildHourlyList()
    }

    /** Draws the list again from the hour it is now. */
    fun rebuildHourlyList() {
        val unitSystem = locationPreferences.getUnitSystem()
        hourlyAdapter.setUnitSystem(unitSystem)
        hourlyAdapter.submitForecastData(
            forecasts = cachedHourlyForecasts,
            timezone = locationTimezoneStr,
            place = shownPlace
        )
        preview.show(chartPlace, cachedHourlyForecasts, unitSystem, Instant.now())
        daysPreview.show(chartPlace, daily, unitSystem, Instant.now())
    }

    fun setPalette(palette: ColorPalette) {
        hourlyAdapter.setPalette(palette)
        preview.setPalette(palette)
        daysPreview.setPalette(palette)
    }
}
