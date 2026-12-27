package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class HourlyDisplayManager(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences
) {

    var hourlyAdapter: HourlyForecastAdapter = HourlyForecastAdapter()
    private var cachedHourlyForecasts: List<HourlyForecast> = emptyList()
    private var locationTimezoneStr: String? = null
    private var shownPlace: LocationItem? = null

    fun setupRecyclerView() {
        val rv = activity.findViewById<RecyclerView>(R.id.rvInlineHourly) ?: return
        rv.layoutManager = LinearLayoutManager(activity)
        rv.adapter = hourlyAdapter
    }

    /** Shows the hours of [response]; null, a place without a forecast, empties the list. */
    fun updateHourlyData(response: WeatherResponse?, timezone: String?, place: LocationItem) {
        locationTimezoneStr = timezone
        shownPlace = place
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
    }

    fun setPalette(palette: ColorPalette) {
        hourlyAdapter.setPalette(palette)
    }
}
