// Keeps what was received day by day, so that a day of the past is asked for once and the running day once an hour.
package com.weatherapp.libre.charts

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

data class DayReadings(val hours: List<HourValues> = emptyList(), val day: DayValues? = null) {
    /** Neither the hours nor the day itself: some stations send a day only weeks later. */
    val isWithoutTemperatures: Boolean
        get() = hours.none { it.temperature != null } && (day?.temperatureMax == null || day.temperatureMin == null)
}

private data class DayPiece(val fetchedAt: Instant, val readings: DayReadings)

private val AGAIN_AFTER: Duration = Duration.ofHours(1)
private val LATE_AGAIN_AFTER: Duration = Duration.ofDays(1)
private const val DAYS_KEPT = 45L

/** When a day is asked for again. [settledAfter] its end it is settled, with null it never is; a settled day that [isLate] is asked for once a day. */
class Settling(val settledAfter: Duration?, val isLate: (DayReadings) -> Boolean = { false })

/** What is stored of some days; those that are [due] have to be asked for. [fetchedAt]: when the newest of them came. */
class Kept(val readings: Map<LocalDate, DayReadings>, val due: List<LocalDate>, val fetchedAt: Instant?)

class DayCache(private val store: ChartStore, private val now: () -> Instant) {

    private val asking = ConcurrentHashMap<String, Mutex>()
    private val writing = Mutex()

    /**
     * What is stored of [dates], and which of them are due: those never received, and, an hour after the last time, those received
     * before they were settled. A settled day that is late is due once a day, as long as it is of the running month or the one before.
     */
    fun look(name: String, zone: ZoneId, dates: List<LocalDate>, settling: Settling): Kept {
        val pieces = decode(store.read(name))
        val moment = now()
        val oldestLate = moment.atZone(zone).toLocalDate().withDayOfMonth(1).minusMonths(1)
        val due = dates.filter { date ->
            val piece = pieces[date] ?: return@filter true
            val settled = settling.settledAfter != null &&
                piece.fetchedAt >= date.plusDays(1).atStartOfDay(zone).toInstant() + settling.settledAfter
            val age = Duration.between(piece.fetchedAt, moment)
            if (settled) date >= oldestLate && settling.isLate(piece.readings) && age >= LATE_AGAIN_AFTER else age >= AGAIN_AFTER
        }
        val readings = dates.mapNotNull { date -> pieces[date]?.let { date to it.readings } }.toMap()
        return Kept(readings, due, dates.mapNotNull { pieces[it]?.fetchedAt }.maxOrNull())
    }

    /**
     * Stores what a request for [dates] gave. A date that it left out keeps what it had, or is kept as having nothing. Days older
     * than [daysKept] are dropped from the file; with null none are. Gives what there is now of [dates].
     */
    suspend fun keep(
        name: String,
        zone: ZoneId,
        dates: List<LocalDate>,
        received: Map<LocalDate, DayReadings>,
        askedAt: Instant,
        daysKept: Long? = DAYS_KEPT
    ): Map<LocalDate, DayReadings> = writing.withLock {
        val pieces = decode(store.read(name)).toMutableMap()
        // What the service no longer keeps does not take away what was received before.
        for (date in dates) pieces[date] = DayPiece(askedAt, received[date] ?: pieces[date]?.readings ?: DayReadings())
        val oldest = daysKept?.let { now().atZone(zone).toLocalDate().minusDays(it) }
        store.write(name, encode(pieces.filterKeys { oldest == null || it >= oldest }))
        dates.associateWith { pieces.getValue(it).readings }
    }

    /**
     * The readings of [dates], those that are there; [fetch] gets those that are due, all in one request, so that nobody else asks
     * for the same meanwhile. What it throws is thrown here, and nothing changes. Under [StoredOnly] nothing is asked for.
     */
    suspend fun days(
        name: String,
        zone: ZoneId,
        dates: List<LocalDate>,
        settling: Settling,
        daysKept: Long? = DAYS_KEPT,
        fetch: suspend (List<LocalDate>) -> Map<LocalDate, DayReadings>
    ): Map<LocalDate, DayReadings> {
        val storedOnly = currentCoroutineContext()[StoredOnly]
        if (storedOnly != null) {
            val kept = look(name, zone, dates, settling)
            storedOnly.note(listOfNotNull(kept.fetchedAt), kept.due.isNotEmpty())
            return kept.readings
        }
        return asking.getOrPut(name) { Mutex() }.withLock {
            val kept = look(name, zone, dates, settling)
            if (kept.due.isEmpty()) return@withLock kept.readings
            val askedAt = now()
            kept.readings + keep(name, zone, kept.due, fetch(kept.due), askedAt, daysKept)
        }
    }

    // Lines of tabs: P date fetched; H date time eight values; D date seven values; H and D end with 1 for whole degrees.

    private fun encode(pieces: Map<LocalDate, DayPiece>): String = buildString {
        fun line(vararg cells: Any?) = appendLine(cells.joinToString("\t") { it?.toString().orEmpty() })
        for ((date, piece) in pieces.toSortedMap()) {
            line("P", date, piece.fetchedAt.toEpochMilli())
            for (h in piece.readings.hours) {
                line(
                    "H", date, h.time.epochSecond, h.temperature, h.precipitationMm, h.rainMm, h.snowCm,
                    h.precipitationProbability, h.windKmh, h.gustKmh, h.windDirection, if (h.isWholeDegrees) 1 else 0
                )
            }
            piece.readings.day?.let { d ->
                line("D", date, d.temperatureMax, d.temperatureMin, d.precipitationMm, d.rainMm, d.snowCm, d.windMaxKmh, d.gustMaxKmh, if (d.isWholeDegrees) 1 else 0)
            }
        }
    }

    /** A damaged file reads as no file. */
    private fun decode(text: String?): Map<LocalDate, DayPiece> = try {
        val fetched = mutableMapOf<LocalDate, Instant>()
        val hours = mutableMapOf<LocalDate, MutableList<HourValues>>()
        val days = mutableMapOf<LocalDate, DayValues>()
        for (cells in text.orEmpty().lineSequence().filter { it.isNotEmpty() }.map { it.split('\t') }) {
            val date = LocalDate.parse(cells[1])
            fun value(i: Int) = cells[i].toDoubleOrNull()
            when (cells[0]) {
                "P" -> fetched[date] = Instant.ofEpochMilli(cells[2].toLong())
                "H" -> hours.getOrPut(date) { mutableListOf() }.add(
                    HourValues(
                        Instant.ofEpochSecond(cells[2].toLong()), value(3), value(4), value(5), value(6), value(7),
                        value(8), value(9), value(10), cells[11] == "1"
                    )
                )
                "D" -> days[date] =
                    DayValues(date, value(2), value(3), value(4), value(5), value(6), value(7), value(8), cells[9] == "1")
            }
        }
        fetched.mapValues { (date, at) -> DayPiece(at, DayReadings(hours[date].orEmpty(), days[date])) }
    } catch (e: RuntimeException) {
        emptyMap()
    }
}
