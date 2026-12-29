// The requests for hours that are out now, so that nobody asks for the same days twice, and what became of them.
package com.weatherapp.libre.charts

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

/** One request for some [dates] of a station. Several parts of the charts can wait for the same one. */
internal class DaysAsked(val dates: List<LocalDate>, isLate: Boolean) {

    enum class State { SENT, LATE, ANSWERED, FAILED }

    val state = MutableStateFlow(if (isLate) State.LATE else State.SENT)
    var received: Map<LocalDate, DayReadings> = emptyMap()

    /** Somebody sends it. */
    var isTaken = false

    val isOver: Boolean get() = state.value == State.ANSWERED || state.value == State.FAILED

    /** Late, or over. */
    suspend fun awaitNews() {
        state.first { it != State.SENT }
    }

    suspend fun awaitEnd() {
        state.first { isOver }
    }
}

/** Used in one thread at a time. */
internal class HourRequests(private val cache: DayCache, private val store: ChartStore, private val now: () -> Instant) {

    private val out = mutableMapOf<String, MutableList<DaysAsked>>()

    /** The days of requests that have failed: until one is answered a backup stands in from the beginning. */
    private val failed = mutableMapOf<String, MutableSet<LocalDate>>()

    private fun fileOf(service: HourService, place: ChartPlace, station: Station) =
        store.nameFor(place.latitude, place.longitude, "${service.file}-${station.id}")

    /** What is stored of [dates]. Only those are due that the service still has. */
    suspend fun look(service: HourService, place: ChartPlace, station: Station, dates: List<LocalDate>): Kept {
        val name = fileOf(service, place, station)
        val kept = cache.look(name, place.zone, dates, service.settling)
        val back = service.daysBack ?: return kept
        val oldest = now().atZone(place.zone).toLocalDate().minusDays(back)
        val (gone, there) = kept.due.partition { it < oldest }
        // They need no request, now or later
        if (gone.isNotEmpty()) cache.keep(name, place.zone, gone, emptyMap(), now())
        return Kept(kept.readings, there, kept.fetchedAt)
    }

    /** The requests that are out already for some of the days that are [due], and for the others as many new ones as the service needs. */
    fun forDays(service: HourService, place: ChartPlace, station: Station, due: List<LocalDate>, late: Set<LocalDate>): List<DaysAsked> {
        val name = fileOf(service, place, station)
        val shared = out[name].orEmpty().filter { asked -> asked.dates.any { it in due } }
        val isOut = shared.flatMap { it.dates }.toSet()
        val isLate = failed[name].orEmpty() + late
        var left = due.filter { it !in isOut }.sorted()
        val new = mutableListOf<DaysAsked>()
        while (left.isNotEmpty()) {
            val (piece, rest) = left.partition { it < left.first().plusDays(service.daysARequest) }
            new += DaysAsked(piece, piece.any { it in isLate })
            left = rest
        }
        out.getOrPut(name) { mutableListOf() }.addAll(new)
        return shared + new
    }

    /** Sends a new request, once; every real answer is stored, whether anyone still needs it or not. */
    suspend fun send(service: HourService, place: ChartPlace, station: Station, asked: DaysAsked) {
        asked.isTaken = true
        val name = fileOf(service, place, station)
        val failedDays = failed.getOrPut(name) { mutableSetOf() }
        try {
            val askedAt = now()
            val answer = service.ask(place, station, asked.dates) { asked.state.value = DaysAsked.State.LATE }
            asked.received = cache.keep(name, place.zone, asked.dates, answer, askedAt)
            failedDays -= asked.dates.toSet()
            asked.state.value = DaysAsked.State.ANSWERED
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            note(e)
        } catch (e: RuntimeException) {
            // An answer that is not what the service documents
            note(e)
        } finally {
            out[name]?.remove(asked)
            if (!asked.isOver) {
                failedDays += asked.dates
                asked.state.value = DaysAsked.State.FAILED
            }
        }
    }

    private fun note(e: Exception) {
        Log.w("ChartsRepository", "A source of the charts failed (${e.javaClass.simpleName})")
    }
}
