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

class DayCache(private val store: ChartStore, private val now: () -> Instant) {

    /**
     * The readings of [dates], those that are there. [fetch] gets the dates that have to be asked for: those never
     * received, and, an hour after the last time, those received before they were [settledAfter] past their end; null
     * means that they never settle. A settled day that [isLate] is asked for again once a day, as long as it is of the running
     * month or the one before. A date that [fetch] leaves out keeps what it had, or is kept as having nothing. What [fetch]
     * throws is thrown here, and nothing changes. Under [StoredOnly] nothing is asked for. Days older than [daysKept] are
     * dropped from the file; with null none are.
     */
    suspend fun days(
        name: String,
        zone: ZoneId,
        dates: List<LocalDate>,
        settledAfter: Duration?,
        daysKept: Long? = DAYS_KEPT,
        isLate: (DayReadings) -> Boolean = { false },
        fetch: suspend (List<LocalDate>) -> Map<LocalDate, DayReadings>
    ): Map<LocalDate, DayReadings> = locks.getOrPut(name) { Mutex() }.withLock {
        val pieces = decode(store.read(name)).toMutableMap()
        val storedOnly = currentCoroutineContext()[StoredOnly]
        if (storedOnly != null) {
            storedOnly.note(dates.mapNotNull { pieces[it]?.fetchedAt })
            return@withLock dates.mapNotNull { date -> pieces[date]?.let { date to it.readings } }.toMap()
        }
        val moment = now()
        val oldestLate = moment.atZone(zone).toLocalDate().withDayOfMonth(1).minusMonths(1)
        val due = dates.filter { date ->
            val piece = pieces[date] ?: return@filter true
            val settled = settledAfter != null &&
                piece.fetchedAt >= date.plusDays(1).atStartOfDay(zone).toInstant() + settledAfter
            val age = Duration.between(piece.fetchedAt, moment)
            if (settled) date >= oldestLate && isLate(piece.readings) && age >= LATE_AGAIN_AFTER else age >= AGAIN_AFTER
        }
        if (due.isNotEmpty()) {
            val received = fetch(due)
            for (date in due) {
                // What the service no longer keeps does not take away what was received before.
                pieces[date] = DayPiece(moment, received[date] ?: pieces[date]?.readings ?: DayReadings())
            }
            val oldest = daysKept?.let { moment.atZone(zone).toLocalDate().minusDays(it) }
            store.write(name, encode(pieces.filterKeys { oldest == null || it >= oldest }))
        }
        dates.mapNotNull { date -> pieces[date]?.let { date to it.readings } }.toMap()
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

    private companion object {
        val locks = ConcurrentHashMap<String, Mutex>()
    }
}
