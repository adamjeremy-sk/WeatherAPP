// The past hours of a Canadian place: Environment Canada's finished days and real-time readings together, and the airport service where those are late, have failed or have nothing.
package com.weatherapp.libre.charts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.TreeMap

/** A finished day with fewer hours than this is not whole: another service is asked for it too. */
private const val HOURS_OF_A_DAY = 20

/** Requests that went out together are late together: so they get their backup in one go. In milliseconds. */
private const val TOGETHER = 50L

/** The best has the word for each hour: the climate station, then the real-time readings, then the airport service. */
internal class CanadianHours(
    private val place: ChartPlace,
    dates: List<LocalDate>,
    private val steps: Steps,
    private val search: ((HourServices) -> HourService, ChartPlace, List<LocalDate>) -> HourSearch,
    now: () -> Instant,
    private val channel: ProducerScope<ChartPart<PastHours>>
) {
    private val wanted = dates.toSortedSet()
    private val today = now().atZone(place.zone).toLocalDate()
    private val finished = wanted.filter { it < today }

    // The station's days are those of standard time: in summer the first hour of a day is in the station's day before.
    private val climate = search(HourServices::climate, place, if (finished.isEmpty()) finished else listOf(finished.first().minusDays(1)) + finished)
    private val realTime = mutableListOf<HourSearch>()
    private val airports = mutableListOf<HourSearch>()
    private val airportJobs = mutableListOf<Job>()

    private val official get() = listOf(climate) + realTime
    private val late = Channel<Unit>(Channel.CONFLATED)
    private var isSettled = false

    suspend fun read() {
        val ofClimate = climate.plan()
        // Today, and as a rule yesterday, are not at the climate station yet
        val young = wanted.filter { it >= today || (it == today.minusDays(1) && it in climate.open) }
        val first = search(HourServices::realTime, place, (lacking() + young).sorted())
        realTime += first
        val ofRealTime = first.plan()
        // What came as a backup on another visit
        airports += search(HourServices::airports, place, wanted.toList()).also { it.look() }
        if (ofClimate + ofRealTime > 0) tell()
        steps.plan(ofClimate + ofRealTime)
        coroutineScope {
            val backup = launch { for (sign in late) standInForTheLate(this) }
            coroutineScope {
                launch {
                    climate.run(steps = null) { tell() }
                    fillUp()
                    climate.endSteps(steps)
                }
                launch { first.run(steps) { tell() } }
            }
            if (first.hours.isEmpty() && !first.hasFailed) askWhereNothingIs(this)
            first.endSteps(steps)
            isSettled = true
            tell()
            fillGaps(this)
            late.close()
            backup.join()
        }
    }

    private suspend fun tell() {
        late.trySend(Unit)
        val hours = hours()
        if (!isSettled) return channel.send(ChartPart.Coming(hours))
        val searches = official + airports.filter { it.hasNew || it.hasFailed }
        val hasFailed = official.any { it.hasFailed } || (hours.hours.isEmpty() && airports.any { it.hasFailed })
        val asOf = (official.mapNotNull { it.asOf }.ifEmpty { airports.mapNotNull { it.asOf } }).minOrNull()
        channel.send(resultOf(hours, hasFailed, searches.any { it.hasNew }, asOf))
    }

    private fun hours(): PastHours {
        val known = TreeMap<Instant, HourValues>()
        fun fillIn(search: HourSearch) {
            for (hour in search.hours) if (dateOf(hour) in wanted && known[hour.time]?.temperature == null) known[hour.time] = hour
        }
        official.forEach(::fillIn)
        val ofOfficial = known.toMap()
        airports.forEach(::fillIn)
        // The user sees one station: the airport, whose readings most of these are
        val station = (realTime + airports).firstNotNullOfOrNull { it.station } ?: climate.station
        return PastHours(
            station?.thermometer(), known.values.toList(),
            fromAirports = known.filter { (time, hour) -> ofOfficial[time] !== hour }.keys.toSet(),
            missing = official.flatMap { it.missing }.filter { it in wanted }.toSet()
        )
    }

    private fun dateOf(hour: HourValues) = hour.time.atZone(place.zone).toLocalDate()

    private fun countOf(searches: List<HourSearch>): Map<LocalDate, Int> =
        searches.flatMap { it.hours }.filter { it.temperature != null }.distinctBy { it.time }.groupingBy(::dateOf).eachCount()

    /** The finished days for which the climate station has too few hours, as far as that is known. */
    private fun lacking(): List<LocalDate> {
        val known = countOf(listOf(climate))
        return finished.filter { it !in climate.open && (known[it] ?: 0) < HOURS_OF_A_DAY }
    }

    /** The days that the climate station turned out not to have are asked for at the real-time service. */
    private suspend fun fillUp() {
        if (climate.hasFailed) return
        val asked = realTime.flatMap { it.dates }.toSet()
        val more = search(HourServices::realTime, place, lacking().filter { it !in asked })
        realTime += more
        more.plan()
        more.run(steps = null) { tell() }
    }

    private suspend fun standInForTheLate(scope: CoroutineScope) {
        delay(TOGETHER)
        val known = countOf(official)
        ask(scope, official.flatMap { it.missing }.filter { it >= today || (known[it] ?: 0) < HOURS_OF_A_DAY })
    }

    private val askedOfAirports = mutableSetOf<LocalDate>()

    private suspend fun ask(scope: CoroutineScope, days: List<LocalDate>, accepts: (LocalDate) -> Boolean = ::needsBackup) {
        val more = days.filter { it in wanted && askedOfAirports.add(it) }.sorted()
        if (more.isEmpty()) return
        val backup = search(HourServices::airports, place, more)
        airports += backup
        backup.plan()
        airportJobs += scope.launch { backup.run(steps = null, accepts = accepts) { tell() } }
    }

    /** The better service has the last word: when it has answered for a day, a backup that comes later changes nothing. */
    private fun needsBackup(date: LocalDate) = official.any { date in it.open } || (countOf(official)[date] ?: 0) == 0

    /** No airport near has real-time readings: then the airport service is the only one for what is still without any hour. */
    private suspend fun askWhereNothingIs(scope: CoroutineScope) {
        val known = countOf(official)
        ask(scope, wanted.filter { known[it] == null })
        airportJobs.joinAll()
    }

    /**
     * Most staffed airports send Environment Canada no reading of 06:00 UTC, which is midnight in Saskatchewan (seven of eight tried,
     * 2026-12-22 to 28), and the climate station has it a day later. The airport service has it now. Nobody waits for it: all is
     * drawn already, it is no step of the bar, and when it fails the gap stays and nothing is said.
     */
    private suspend fun fillGaps(scope: CoroutineScope) {
        val known = hours().hours.filter { it.temperature != null }.map { it.time }.toSet()
        val last = known.maxOrNull() ?: return
        val withGap = wanted.filter { date ->
            date >= today.minusDays(1) && generateSequence(date.atStartOfDay(place.zone).toInstant()) { it + Duration.ofHours(1) }
                .takeWhile { it < last && it.atZone(place.zone).toLocalDate() == date }.any { it !in known }
        }
        ask(scope, withGap) { true }
        airportJobs.joinAll()
    }
}
