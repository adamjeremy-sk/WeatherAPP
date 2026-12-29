// Finds what the charts are of: the place of the open tab with the forecast that the app holds for it.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.WeatherRepository
import com.weatherapp.libre.charts.ChartPart
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.ModelSeries
import com.weatherapp.libre.charts.asSeries
import com.weatherapp.libre.fetchedAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The time zone and the height of [place] are those of the forecast; [inHand] is the forecast itself, by [model]. */
class OpenPlace(val place: ChartPlace, val model: ForecastModel, val inHand: ChartPart.Stored<ModelSeries>) {

    companion object {
        /** Null without a forecast; the way into the charts is only there with one. */
        suspend fun find(location: LocationItem, preferences: LocationPreferences): OpenPlace? = withContext(Dispatchers.IO) {
            val model = preferences.getActiveModelForLocation(location)
            val forecast = WeatherRepository().getLastForecast(location, model, preferences) ?: return@withContext null
            OpenPlace(ChartPlace.of(location, forecast), model, ChartPart.Stored(forecast.asSeries(model), forecast.fetchedAt))
        }
    }
}
