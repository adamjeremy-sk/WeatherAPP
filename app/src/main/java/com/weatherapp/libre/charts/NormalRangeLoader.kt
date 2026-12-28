// Gets the normal range of a place: a U.S. station's normals, else the archive's 30 years, asked slowly because they weigh much.
package com.weatherapp.libre.charts

import com.weatherapp.libre.alerts.HttpStatusException
import com.weatherapp.libre.net.OpenMeteoTraffic
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val pause: suspend (Duration) -> Unit
) {

    fun stored(place: ChartPlace): NormalRange? = NormalRanges.decodeRange(store.read(rangeName(place)))

    /**
     * The stored range, else for a U.S. station its normals, else the pieces of the archive that are missing, at least
     * 70 s apart; broken off, the next call goes on where this one stopped. Null after a refusal (429), for the rest of
     * that day. Throws when a request fails.
     */
    suspend fun load(place: ChartPlace): NormalRange? = lock.withLock {
        stored(place)?.let { return it }
        val range = official(place) ?: fromArchive(place) ?: return null
        store.write(rangeName(place), NormalRanges.encode(range))
        NormalRanges.PIECES.forEach { store.delete(pieceName(place, it)) }
        range
    }

    private suspend fun official(place: ChartPlace): NormalRange? {
        if (!place.isAmerican) return null
        val near = stations().fitting(StationKind.A, place.latitude, place.longitude, place.elevation) { it.isAmerican }
        for ((station, distance) in near) {
            val days = source.acis(AcisCharts.normalsRequest(station.id))?.let(AcisCharts::normals) ?: continue
            return NormalRange(days, RangeBasis.Official(station.name, distance))
        }
        return null
    }

    private suspend fun fromArchive(place: ChartPlace): NormalRange? {
        val days = NormalRanges.PIECES.flatMap { years -> piece(place, years) ?: return null }
        val range = NormalRanges.range(days)
        if (!place.isCanadian) {
            return NormalRange(range, if (place.isAmerican) RangeBasis.NotAdjusted else RangeBasis.Estimate)
        }
        // The pieces stay until this is done, so that a failure here does not ask for them again.
        for ((station, distance) in stations().fitting(StationKind.C, place.latitude, place.longitude, place.elevation)) {
            val history = EcccCharts.history(source.eccc(EcccCharts.historyUrl(station.id)))
            val adjusted = StationAdjustment.adjust(range, days, history) ?: continue
            return NormalRange(adjusted, RangeBasis.Adjusted(station.name, distance))
        }
        return NormalRange(range, RangeBasis.NotAdjusted)
    }

    private suspend fun piece(place: ChartPlace, years: IntRange): List<NormalRanges.PastDay>? {
        val name = pieceName(place, years)
        NormalRanges.decodePiece(store.read(name))?.let { return it }
        if (store.read(REFUSED_ON) == today()) return null
        waitForTheNextTurn()
        val answer = try {
            val url = OpenMeteoCharts.archiveUrl(place.latitude, place.longitude, years.first, years.last)
            source.openMeteo(url) {
                // A forecast comes first: nothing is asked beside it, and the time counts from the request itself.
                OpenMeteoTraffic.awaitNone()
                store.write(LAST_ASKED, now().toEpochMilli().toString())
            }
        } catch (e: HttpStatusException) {
            if (e.code != TOO_MANY_REQUESTS) throw e
            store.write(REFUSED_ON, today())
            return null
        }
        val days = NormalRanges.piece(answer, years) ?: throw IllegalStateException("Days are missing")
        store.write(name, NormalRanges.encodePiece(days))
        return days
    }

    private suspend fun waitForTheNextTurn() {
        val last = store.read(LAST_ASKED)?.toLongOrNull() ?: return
        val left = BETWEEN_PIECES - Duration.between(Instant.ofEpochMilli(last), now())
        // A phone's clock that was set back would ask for a long wait; it is never longer than the gap.
        if (!left.isNegative && !left.isZero) pause(minOf(left, BETWEEN_PIECES))
    }

    private fun today(): String = LocalDate.ofInstant(now(), ZoneOffset.UTC).toString()

    private fun rangeName(place: ChartPlace) = store.nameFor(place.latitude, place.longitude, "normals")

    private fun pieceName(place: ChartPlace, years: IntRange) =
        store.nameFor(place.latitude, place.longitude, "normals-${years.first}")

    private companion object {
        val lock = Mutex()
    }
}
