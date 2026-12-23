// Calculates the Moon of the days of the 7-day list away from the main thread and keeps it for the rows.
package com.weatherapp.libre

import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.MoonEvent
import com.weatherapp.libre.lunar.MoonEventType
import com.weatherapp.libre.lunar.MoonPhaseInfo
import com.weatherapp.libre.lunar.Observer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** The Moon of one date at one place: its phase at noon, as every page shows it, its rise and its set. */
class DayMoon(val phase: MoonPhaseInfo, val rise: MoonEvent?, val set: MoonEvent?)

/** To be used on the main thread only; [onLoaded] runs there when values were added. */
class DayMoons(private val onLoaded: () -> Unit) {

    private val scope = MainScope()
    private var job: Job? = null
    private var place: Pair<LocationItem, ZoneId>? = null
    private var moons: Map<LocalDate, DayMoon> = emptyMap()

    /** Null until it is calculated. */
    operator fun get(date: LocalDate): DayMoon? = moons[date]

    /** When the screen closes: what is being calculated is given up, and [onLoaded], which holds the list, does not run. */
    fun stop() {
        job?.cancel()
    }

    /** Calculates what is missing of [dates]. The values of another place or zone are dropped at once. */
    fun load(dates: List<LocalDate>, location: LocationItem, zoneId: ZoneId) {
        if (place != location to zoneId) {
            place = location to zoneId
            moons = emptyMap()
        }
        job?.cancel()
        val missing = dates.filter { it !in moons }
        if (missing.isEmpty()) return
        job = scope.launch {
            val added = withContext(Dispatchers.Default) {
                missing.associateWith {
                    ensureActive()
                    moonOf(it, location, zoneId)
                }
            }
            moons = moons.filterKeys { it in dates } + added
            onLoaded()
        }
    }

    private fun moonOf(date: LocalDate, location: LocationItem, zoneId: ZoneId): DayMoon {
        val observer = Observer(location.latitude, location.longitude, location.elevationMeters)
        val events = LunarCalculator.moonEventsForLocalDate(date, zoneId, observer)
        return DayMoon(
            phase = LunarCalculator.phaseAt(date.atTime(12, 0).atZone(zoneId).toInstant()),
            rise = events.find { it.type == MoonEventType.MOONRISE },
            set = events.find { it.type == MoonEventType.MOONSET }
        )
    }
}
