// Gets the normal range of a place: a U.S. station's normals, else the archive's 30 years, asked slowly because they weigh much.
package com.weatherapp.libre.charts

import com.weatherapp.libre.alerts.HttpStatusException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val BETWEEN_PIECES: Duration = Duration.ofSeconds(70)
private const val TOO_MANY_REQUESTS = 429

/** When the last piece was asked for and when the service refused one: of all places, for they share the allowance. */
private const val LAST_ASKED = "normals-last-asked"
private const val REFUSED_ON = "normals-refused-on"

class NormalRangeLoader internal constructor(
    private val store: ChartStore,
    private val source: ChartSource,
    private val stations: () -> Stations,
    private val now: () -> Instant,
    private val pause: suspend (Duration) -> Unit,
    /** Where the long calculations are made. */
    private val workers: CoroutineDispatcher
) {
    private val lock = Mutex()

    fun stored(place: ChartPlace): NormalRange? = NormalRanges.decodeRange(store.read(rangeName(place)))

    /**
     * The stored range, else for a U.S. station its normals, else the pieces of the archive that are missing, at least
     * 70 s apart; broken off, the next call goes on where this one stopped. Null after a refusal (429), for the rest of
     * that day. Throws when a request fails. The normals are one of the [steps]; the archive takes minutes and is none:
     * [onExpected] is told when it will be there, and again whenever that is known better.
     */
    suspend fun load(place: ChartPlace, steps: Steps, onExpected: suspend (Expected) -> Unit): NormalRange? = lock.withLock {
        stored(place)?.let { return it }
        val near = if (place.isAmerican) stations().withDays(place) else emptyList()
        steps.plan(if (near.isEmpty()) 0 else 1)
        val official = try {
            official(near)
        } finally {
            if (near.isNotEmpty()) steps.done()
        }
        val range = official ?: fromArchive(place, onExpected) ?: return null
        store.write(rangeName(place), NormalRanges.encode(range))
        NormalRanges.PIECES.forEach { store.delete(pieceName(place, it)) }
        range
    }

    private suspend fun official(near: List<NearStation>): NormalRange? {
        for ((station, distance) in near) {
            val answer = source.acis(AcisCharts.normalsRequest(station.id)) ?: continue
            val days = withContext(workers) { AcisCharts.normals(answer) } ?: continue
            return NormalRange(days, RangeBasis.Official(station.name, distance))
        }
        return null
    }

    private suspend fun fromArchive(place: ChartPlace, onExpected: suspend (Expected) -> Unit): NormalRange? {
        val stored = withContext(workers) { NormalRanges.PIECES.map { NormalRanges.decodePiece(store.read(pieceName(place, it))) } }
        val since = now()
        var missing = stored.count { it == null }
        if (missing > 0 && store.read(REFUSED_ON) == today()) return null
        if (missing > 0) onExpected(Expected(since, since + untilTheNextTurn() + BETWEEN_PIECES.multipliedBy(missing - 1L)))
        val days = NormalRanges.PIECES.zip(stored).flatMap { (years, kept) ->
            kept ?: piece(place, years) {
                missing--
                onExpected(Expected(since, now() + BETWEEN_PIECES.multipliedBy(missing.toLong())))
            } ?: return null
        }
        val range = withContext(workers) { NormalRanges.range(days) }
        if (!place.isCanadian) {
            return NormalRange(range, if (place.isAmerican) RangeBasis.NotAdjusted else RangeBasis.Estimate)
        }
        // The pieces stay until this is done, so that a failure here does not ask for them again.
        for ((station, distance) in stations().fitting(StationKind.C, place.latitude, place.longitude, place.elevation)) {
            val history = EcccCharts.history(source.eccc(EcccCharts.historyUrl(station.id)))
            val adjusted = withContext(workers) { StationAdjustment.adjust(range, days, history) } ?: continue
            return NormalRange(adjusted, RangeBasis.Adjusted(station.name, distance))
        }
        return NormalRange(range, RangeBasis.NotAdjusted)
    }

    /** [onSent]: the request goes out now. */
    private suspend fun piece(place: ChartPlace, years: IntRange, onSent: suspend () -> Unit): List<NormalRanges.PastDay>? {
        untilTheNextTurn().takeIf { !it.isZero }?.let { pause(it) }
        val answer = try {
            val url = OpenMeteoCharts.archiveUrl(place.latitude, place.longitude, years.first, years.last)
            source.archive(url) {
                // The time between two pieces counts from the request itself.
                store.write(LAST_ASKED, now().toEpochMilli().toString())
                onSent()
            }
        } catch (e: HttpStatusException) {
            if (e.code != TOO_MANY_REQUESTS) throw e
            store.write(REFUSED_ON, today())
            return null
        }
        return withContext(workers) {
            val days = NormalRanges.piece(answer, years) ?: throw IllegalStateException("Days are missing")
            store.write(pieceName(place, years), NormalRanges.encodePiece(days))
            days
        }
    }

    private fun untilTheNextTurn(): Duration {
        val last = store.read(LAST_ASKED)?.toLongOrNull() ?: return Duration.ZERO
        val left = BETWEEN_PIECES - Duration.between(Instant.ofEpochMilli(last), now())
        // A phone's clock that was set back would ask for a long wait; it is never longer than the gap.
        return left.coerceIn(Duration.ZERO, BETWEEN_PIECES)
    }

    private fun today(): String = LocalDate.ofInstant(now(), ZoneOffset.UTC).toString()

    private fun rangeName(place: ChartPlace) = store.nameFor(place.latitude, place.longitude, "normals")

    private fun pieceName(place: ChartPlace, years: IntRange) =
        store.nameFor(place.latitude, place.longitude, "normals-${years.first}")
}
