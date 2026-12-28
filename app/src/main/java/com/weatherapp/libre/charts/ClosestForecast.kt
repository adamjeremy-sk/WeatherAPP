// Keeps which forecast was the closest to the thermometer in the last week, for the row of the charts on the main page.
package com.weatherapp.libre.charts

import com.weatherapp.libre.ForecastModel
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Written when the charts have worked out a score, and read without any request: the main page never asks for one. */
object ClosestForecast {

    private const val NAME = "closest"

    /** A result of yesterday still speaks of this week; an older one does not. */
    private const val DAYS_VALID = 1L

    internal fun keep(store: ChartStore, place: ChartPlace, today: LocalDate, week: Score?) {
        val name = store.nameFor(place.latitude, place.longitude, NAME)
        if (week == null) return store.delete(name)
        val closest = week.models.sortedBy { it.meanAbsolute }.map { it.model }.filter { it in week.closest }
        store.write(name, "$today\t${closest.joinToString(",") { it.idKey }}")
    }

    /** The closest one, or those too near to each other to tell apart, the best first; empty when nothing is known of this week. Not for the main thread. */
    fun ofThisWeek(store: ChartStore, latitude: Double, longitude: Double, today: LocalDate): List<ForecastModel> {
        val cells = store.read(store.nameFor(latitude, longitude, NAME))?.split('\t')?.takeIf { it.size == 2 } ?: return emptyList()
        val worked = try {
            LocalDate.parse(cells[0])
        } catch (e: DateTimeParseException) {
            return emptyList()
        }
        if (worked > today || worked < today.minusDays(DAYS_VALID)) return emptyList()
        return cells[1].split(',').mapNotNull { key -> ForecastModel.entries.find { it.idKey == key } }
    }
}
