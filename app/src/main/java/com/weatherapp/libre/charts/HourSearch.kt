// Gets the hours of some days from one service: of the nearest station that has any, with all its requests at once.
package com.weatherapp.libre.charts

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** First [plan], then [run]; or [look] alone. All of it in one thread at a time. [near]: the stations that fit the place, the nearest first. */
internal class HourSearch(
    private val service: HourService,
    private val place: ChartPlace,
    val dates: List<LocalDate>,
    private val near: List<NearStation>,
    private val requests: HourRequests
) {
    /** Whose the hours are that are there. */
    var station: NearStation? = null
        private set
    private var readings: Map<LocalDate, DayReadings> = emptyMap()
    val hours: List<HourValues> get() = readings.values.flatMap { it.hours }

    /** When the newest of what was stored came. */
    var asOf: Instant? = null
        private set

    private var asked: List<DaysAsked> = emptyList()

    /** Which of [near] is asked now, the days that are to be asked for, and those that were late at the stations before. */
    private var next = 0
    private var due: List<LocalDate> = emptyList()
    private var lateBefore: Set<LocalDate> = emptySet()
    private var steps: Steps? = null
    private var planned = 0
    private var told = 0

    private fun datesOf(vararg states: DaysAsked.State) = asked.filter { it.state.value in states }.flatMap { it.dates }.toSet()

    /** The days that are not answered. */
    val open: Set<LocalDate> get() = datesOf(DaysAsked.State.SENT, DaysAsked.State.LATE, DaysAsked.State.FAILED)

    /** Those of them for which something has to stand in. */
    val missing: Set<LocalDate> get() = datesOf(DaysAsked.State.LATE, DaysAsked.State.FAILED)
    val hasFailed: Boolean get() = asked.any { it.state.value == DaysAsked.State.FAILED }

    /** Something came now, or all that is stored is still new. */
    val hasNew: Boolean get() = asked.any { it.state.value == DaysAsked.State.ANSWERED } || (due.isEmpty() && asked.isEmpty() && hours.isNotEmpty())

    /** Shows what is stored, without any request. */
    suspend fun look() {
        next = near.size
        for ((i, station) in near.withIndex()) {
            val kept = requests.look(service, place, station.station, dates)
            if (kept.due.isNotEmpty() && next == near.size) {
                next = i
                due = kept.due
            }
            if (showIfAny(station, kept)) break
        }
    }

    /** Shows what is stored, and gives the number of requests that [run] will make at once. */
    suspend fun plan(): Int {
        look()
        if (next < near.size) asked = requests.forDays(service, place, near[next].station, due, emptySet())
        planned = asked.size
        return planned
    }

    private fun showIfAny(station: NearStation, kept: Kept): Boolean {
        if (kept.readings.values.all { it.hours.isEmpty() }) return false
        this.station = station
        readings = kept.readings
        asOf = kept.fetchedAt
        return true
    }

    /**
     * Makes the requests, and after them those of the next station as long as none has any hours. [onChange] is told whenever one
     * is late or over. What comes counts for the days that [accepts] takes at that moment; it is stored in any case.
     *
     * Each planned request is one of the [steps], done when it is over and its station has turned out to have something. The steps that are
     * left at the end are for the caller, who may have more to ask for them: [endSteps].
     */
    suspend fun run(steps: Steps?, accepts: (LocalDate) -> Boolean = { true }, onChange: suspend () -> Unit) {
        this.steps = steps
        while (next < near.size) {
            val station = near[next]
            coroutineScope {
                // At once, so that each is sent and cleared away again whatever happens to this search
                for (request in asked) if (!request.isTaken) launch(start = CoroutineStart.UNDISPATCHED) { requests.send(service, place, station.station, request) }
                asked.map { request ->
                    launch {
                        request.awaitNews()
                        onChange()
                        request.awaitEnd()
                        take(station, request, accepts)
                        onChange()
                    }
                }.joinAll()
            }
            if (hasFailed || isFoundAt(station)) return
            next++
            goOnTo(near.getOrNull(next) ?: return)
        }
    }

    private suspend fun goOnTo(station: NearStation) {
        lateBefore = lateBefore + missing
        val kept = requests.look(service, place, station.station, dates)
        showIfAny(station, kept)
        asked = requests.forDays(service, place, station.station, kept.due, lateBefore)
    }

    private fun isFoundAt(station: NearStation) = this.station == station && hours.isNotEmpty()

    private fun take(station: NearStation, request: DaysAsked, accepts: (LocalDate) -> Boolean) {
        val taken = request.received.filterKeys { it in dates && accepts(it) }
        if (this.station == station) readings = readings + taken else showIfAny(station, Kept(taken, emptyList(), null))
        if (!hasFailed && !isFoundAt(station)) return
        val over = asked.count { it.isOver }
        steps?.let { tell(if (over == asked.size) planned else minOf(over, planned - 1), it) }
    }

    private fun tell(count: Int, steps: Steps) {
        while (told < count) {
            told++
            steps.done()
        }
    }

    fun endSteps(steps: Steps) = tell(planned, steps)
}
