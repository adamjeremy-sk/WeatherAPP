// Tests that golden and blue hour are the times at which the Sun is inside their limits, also on dates on which it turns inside them.
// The altitude is SolarPositionEngine's, which JplHorizonsGoldenTest holds; the limits are those of LightingDefinitions.
package com.weatherapp.libre.solar

import com.weatherapp.libre.lunar.Observer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.roundToInt

class GoldenBlueHourFollowsTheSunTest {

    private enum class Hour(val lower: Double, val upper: Double) {
        GOLDEN(-4.0, 6.0),
        BLUE(-8.0, -4.0);

        fun contains(altitude: Double) = altitude > lower && altitude <= upper

        fun morning(day: SolarLightingResult) = if (this == GOLDEN) day.morningGoldenHour else day.morningBlueHour
        fun evening(day: SolarLightingResult) = if (this == GOLDEN) day.eveningGoldenHour else day.eveningBlueHour
    }

    private class Place(val name: String, latitude: Double, longitude: Double, zone: String) {
        val observer = Observer(latitude, longitude)
        val zone: ZoneId = ZoneId.of(zone)

        /** From the last day of 2025 to the first of 2027, because an evening can end after midnight and a morning begin before it. */
        val days: List<SolarLightingResult> by lazy {
            (-1L..DAYS_IN_2026).map { SolarRiseSetSolver.solve(firstDate.plusDays(it), this.zone, observer) }
        }

        fun periods(hour: Hour): List<SolarPhase> = days.flatMap { listOfNotNull(hour.morning(it), hour.evening(it)) }

        fun position(instant: Instant) = SolarPositionEngine.computeTopocentric(instant, observer)
        fun altitude(instant: Instant): Double = position(instant).trueAltitudeDegrees

        /** Whether the Sun is inside the limits at [instant] and not at one of them: then a period ends or begins there because the Sun turns. */
        fun isTurn(instant: Instant, hour: Hour): Boolean = altitude(instant).let {
            it > hour.lower + ALTITUDE_TOLERANCE_DEGREES && it < hour.upper - ALTITUDE_TOLERANCE_DEGREES
        }
    }

    private companion object {
        const val DAYS_IN_2026 = 365L
        const val MINUTE = 60L
        const val STEP = 10 * MINUTE

        /** As in TwilightYearTest: how near a crossing the solver returns lies to its limit. */
        const val ALTITUDE_TOLERANCE_DEGREES = 0.001

        /** By definition the Sun is due south or north at a transit; the solver finds it to 0.1 s, or 0.0004 degrees of hour angle. */
        const val MERIDIAN_TOLERANCE_DEGREES = 0.01

        /** A tenth of the Sun's apparent diameter: a difference from a limit that nobody can see. */
        const val GRAZE_DEGREES = 0.05
        const val LONGITUDE_STEP = 45.0

        val firstDate: LocalDate = LocalDate.of(2026, 1, 1)

        /** The nine places of the gate's prompt. */
        val farNorth = listOf(
            Place("Reykjavik", 64.1466, -21.9426, "Atlantic/Reykjavik"),
            Place("Whitehorse", 60.7212, -135.0568, "America/Whitehorse"),
            Place("Yellowknife", 62.4540, -114.3718, "America/Edmonton"),
            Place("Tromso", 69.6492, 18.9553, "Europe/Oslo"),
            Place("Inuvik", 68.3607, -133.7230, "America/Inuvik"),
            Place("Rovaniemi", 66.5039, 25.7294, "Europe/Helsinki"),
            Place("Fairbanks", 64.8378, -147.7164, "America/Anchorage"),
            Place("Helsinki", 60.1699, 24.9384, "Europe/Helsinki"),
            Place("Anchorage", 61.2181, -149.9003, "America/Anchorage")
        )

        /**
         * Here the Sun is also inside the blue hour's limits at noon, and at the pole it passes a limit once in half a year.
         * The pole is taken with the zone of its longitude 0: in one 12 hours off, two dates can have the same noon, or a noon no date.
         */
        val nearThePoles = listOf(
            Place("Alert", 82.5018, -62.3481, "America/Toronto"),
            Place("South Pole", -90.0, 0.0, "UTC")
        )

        /** Here the Sun passes all limits on every date. */
        val ordinary = listOf(
            Place("Regina", 50.4452, -104.6189, "America/Regina"),
            Place("Calgary", 51.0447, -114.0719, "America/Edmonton"),
            Place("London", 51.5074, -0.1278, "Europe/London"),
            Place("Sydney", -33.8688, 151.2093, "Australia/Sydney"),
            Place("Quito", -0.1807, -78.4678, "America/Guayaquil")
        )
    }

    private fun assertNone(misses: List<String>, counts: Map<String, Int> = emptyMap()) =
        assertTrue("${misses.size} misses $counts:\n" + misses.take(40).joinToString("\n"), misses.isEmpty())

    /** Prints only when the environment variable SOLAR_VALUES is set: the values of a year are 690 KB. */
    private fun report(line: () -> String) {
        if (System.getenv("SOLAR_VALUES") != null) println(line())
    }

    /** Every 10 minutes of 2026 there is a period exactly where the altitude of that moment, or of a minute beside it, is inside the limits. */
    @Test
    fun everyTenMinutes_thePeriodIsThereExactlyWhileTheSunIsInsideTheLimits() {
        val misses = mutableListOf<String>()
        val counts = sortedMapOf<String, Int>()
        for (place in farNorth + nearThePoles) {
            val periods = Hour.values().associateWith { place.periods(it) }
            val index = Hour.values().associateWith { 0 }.toMutableMap()
            var time = firstDate.atStartOfDay(place.zone).toInstant()
            val end = firstDate.plusYears(1).atStartOfDay(place.zone).toInstant()
            while (time < end) {
                val altitudes = listOf(-MINUTE, 0L, MINUTE).map { place.altitude(time.plusSeconds(it)) }
                for ((hour, ofHour) in periods) {
                    while (index.getValue(hour) < ofHour.size && ofHour[index.getValue(hour)].endInstantUtc <= time) index.merge(hour, 1, Int::plus)
                    val isShown = ofHour.getOrNull(index.getValue(hour))?.let { it.startInstantUtc <= time } ?: false
                    if (altitudes.none { hour.contains(it) == isShown }) {
                        misses.add("${place.name} $time $hour | shown $isShown | altitude %.3f".format(altitudes[1]))
                        counts.merge("${place.name} $hour", 1, Int::plus)
                    }
                }
                time = time.plusSeconds(STEP)
            }
        }
        assertNone(misses, counts)
    }

    /** One minute inside its first and its last moment every period is inside its limits, however short it is. */
    @Test
    fun oneMinuteFromItsEdges_everyPeriodIsInsideItsLimits() {
        val misses = mutableListOf<String>()
        for (place in farNorth + nearThePoles) {
            for (hour in Hour.values()) {
                for (period in place.periods(hour).filter { it.startInstantUtc.plusSeconds(2 * MINUTE) < it.endInstantUtc }) {
                    for (time in listOf(period.startInstantUtc.plusSeconds(MINUTE), period.endInstantUtc.minusSeconds(MINUTE))) {
                        if (!hour.contains(place.altitude(time))) misses.add("${place.name} $time $hour | %.3f".format(place.altitude(time)))
                    }
                }
            }
        }
        assertNone(misses)
    }

    /** Where the Sun turns inside the limits, the period before the turn ends at the instant at which the one after it begins. No two overlap. */
    @Test
    fun atATurn_oneEndsAtTheInstantTheNextBegins() {
        val misses = mutableListOf<String>()
        val turns = sortedMapOf<String, Int>()
        for (place in farNorth + nearThePoles) {
            for (hour in Hour.values()) {
                for ((left, right) in place.periods(hour).zipWithNext()) {
                    val text = "${place.name} $hour ends ${left.endInstantUtc}, the next starts ${right.startInstantUtc}"
                    if (left.startInstantUtc >= left.endInstantUtc) misses.add("$text, starts ${left.startInstantUtc}")
                    if (left.endInstantUtc > right.startInstantUtc) misses.add("$text, overlap")
                    if (!place.isTurn(left.endInstantUtc, hour) && !place.isTurn(right.startInstantUtc, hour)) continue
                    if (left.endInstantUtc != right.startInstantUtc) misses.add("$text, not one instant")
                    val isNoon = abs(place.position(left.endInstantUtc).hourAngleDegrees) < 90.0
                    turns.merge("$hour ${if (isNoon) "by day" else "at night"}", 1, Int::plus)
                }
            }
        }
        assertNone(misses)
        assertEquals("Turns of all four kinds: $turns", 4, turns.size)
    }

    /** The turn is the Sun's transit, so it stands due south or due north then. At the pole itself every direction is north or south. */
    @Test
    fun atATurn_theAzimuthIsThatOfTheTransit() {
        val misses = mutableListOf<String>()
        var turns = 0
        for (place in farNorth) {
            for (hour in Hour.values()) {
                for (period in place.periods(hour)) {
                    val ends = listOf(period.startInstantUtc to period.startAzimuthDegrees, period.endInstantUtc to period.endAzimuthDegrees)
                    for ((instant, azimuth) in ends.filter { place.isTurn(it.first, hour) }) {
                        val isNoon = abs(place.position(instant).hourAngleDegrees) < 90.0
                        val distance = if (isNoon) abs(azimuth - 180.0) else minOf(azimuth, 360.0 - azimuth)
                        if (distance > MERIDIAN_TOLERANCE_DEGREES) misses.add("${place.name} $instant $hour | azimuth %.4f".format(azimuth))
                        turns++
                    }
                }
            }
        }
        assertNone(misses)
        assertTrue("Only $turns turns", turns > DAYS_IN_2026)
    }

    /**
     * Close to the pole the Sun can be outside the limits at a noon and at the lower transit beside it, and inside them in
     * between: the period then begins at the first crossing of a limit and ends at the last. The dates and longitudes are
     * chosen with the independent model of golden/golden-blue-hours/README.md, so that the Sun comes at least 0.01 degrees
     * inside and stays there for hours; the altitude at each minute decides what is expected.
     */
    @Test
    fun betweenTwoTransitsOutsideTheLimits_thePeriodRunsFromTheFirstCrossingToTheLast() {
        class HalfDay(val hour: Hour, val isMorning: Boolean, val limit: Double, longitude: Double, val date: String) {
            val place = Place("89.9 $longitude", 89.9, longitude, ZoneOffset.ofHours((longitude / 15.0).roundToInt()).id)
        }
        val halfDays = listOf(
            HalfDay(Hour.GOLDEN, isMorning = false, limit = 6.0, longitude = -105.0, date = "2026-04-04"),
            HalfDay(Hour.GOLDEN, isMorning = true, limit = 6.0, longitude = -30.0, date = "2026-09-07"),
            HalfDay(Hour.GOLDEN, isMorning = false, limit = -4.0, longitude = 105.0, date = "2026-03-10"),
            HalfDay(Hour.GOLDEN, isMorning = true, limit = -4.0, longitude = -30.0, date = "2026-10-03"),
            HalfDay(Hour.BLUE, isMorning = false, limit = -4.0, longitude = 90.0, date = "2026-03-10"),
            HalfDay(Hour.BLUE, isMorning = false, limit = -8.0, longitude = -120.0, date = "2026-02-27")
        )
        for (halfDay in halfDays) {
            val place = halfDay.place
            val name = "${place.name} ${halfDay.date} ${halfDay.hour}"
            val day = SolarRiseSetSolver.solve(LocalDate.parse(halfDay.date), place.zone, place.observer)
            val noon = day.solarNoon!!.instantUtc
            val minutes = (1L until 12 * MINUTE).map { noon.plusSeconds((if (halfDay.isMorning) -it else it) * MINUTE) }.sorted()
            val inside = minutes.filter { halfDay.hour.contains(place.altitude(it)) }
            assertTrue("$name: outside at both ends", minutes.first() !in inside && minutes.last() !in inside)
            assertTrue("$name: ${inside.size} minutes inside", inside.size > 200)

            val period = if (halfDay.isMorning) halfDay.hour.morning(day) else halfDay.hour.evening(day)
            assertNotNull(name, period)
            assertTrue("$name starts ${period!!.startInstantUtc}", period.startInstantUtc in inside.first().minusSeconds(MINUTE)..inside.first())
            assertTrue("$name ends ${period.endInstantUtc}", period.endInstantUtc in inside.last()..inside.last().plusSeconds(MINUTE))
            assertEquals("$name start", halfDay.limit, place.altitude(period.startInstantUtc), ALTITUDE_TOLERANCE_DEGREES)
            assertEquals("$name end", halfDay.limit, place.altitude(period.endInstantUtc), ALTITUDE_TOLERANCE_DEGREES)
        }
    }

    /**
     * What the widget says around a turn, every 10 minutes for four hours. Sources of the times, all from the independent
     * model of golden/golden-blue-hours/README.md: in Yellowknife the Sun is lowest at 01:39:16, at -4.110 degrees, and
     * below -4 from 01:17:27 to 02:01:05; in Fairbanks it is highest at 12:49:09, at 1.722 degrees, and up from 10:58:27 to
     * 14:39:50. Between -4 degrees and the horizon civil twilight is narrower than the golden hour and so the current phase.
     * Sunrise and sunset are current for the three minutes after their moment.
     */
    @Test
    fun currentPhase_aroundTheTurnsInYellowknifeAndFairbanks() {
        fun namesAt(name: String, firstTime: String): List<Pair<String, String>> {
            val place = farNorth.single { it.name == name }
            val first = LocalDateTime.parse(firstTime)
            return (0L..24L).map { first.plusMinutes(10 * it) }.map { time ->
                val now = time.atZone(place.zone).toInstant()
                val phase = SolarLightingEngine.currentSolarPhase(place.zone, place.observer, now)!!.name
                report { "CURRENT | $name $time | %.3f | $phase".format(place.altitude(now)) }
                time.toLocalTime().toString() to phase
            }
        }

        for ((time, name) in namesAt("Yellowknife", "2026-06-20T23:42")) {
            val expected = when (time) {
                in "01:18".."02:01" -> "Blue Hour"
                in "03:40".."03:42" -> "Sunrise"
                else -> "Civil Twilight"
            }
            assertEquals("Yellowknife $time", expected, name)
        }
        for ((time, name) in namesAt("Fairbanks", "2026-12-21T10:50")) {
            val expected = when (time) {
                in "10:59".."11:01" -> "Sunrise"
                in "11:02".."14:39" -> "Golden Hour"
                in "14:40".."14:42" -> "Sunset"
                else -> "Civil Twilight"
            }
            assertEquals("Fairbanks $time", expected, name)
        }
    }

    /** From a noon to the next the minutes at which the periods of [hour] differ from the Sun, with what is wrong and its distance from the limit. */
    private fun wrongMinutes(place: Place, hour: Hour, day: SolarLightingResult, next: SolarLightingResult): List<Triple<Long, String, Double>> {
        val periods = listOfNotNull(hour.evening(day), hour.morning(next))
        val minutes = day.solarNoon!!.instantUtc.epochSecond / MINUTE + 1..next.solarNoon!!.instantUtc.epochSecond / MINUTE
        return minutes.mapNotNull { minute ->
            val time = Instant.ofEpochSecond(minute * MINUTE)
            val altitude = place.altitude(time)
            val shown = periods.count { it.startInstantUtc <= time && time < it.endInstantUtc }
            val wrong = when {
                shown > 1 -> "shown twice"
                shown == 1 && !hour.contains(altitude) -> "shown while outside"
                shown == 0 && hour.contains(altitude) -> "not shown while inside"
                else -> return@mapNotNull null
            }
            Triple(minute, wrong, minOf(abs(altitude - hour.lower), abs(altitude - hour.upper)))
        }
    }

    /**
     * The limit named at buildPhaseBetweenTransits: near the pole the Sun is highest and lowest minutes or hours away from
     * its transits, so it can leave the limits and come back beside one. Whether a date has such a graze depends on the
     * longitude too. Reports what it finds. The numbers in the solver's comment are from a run with LONGITUDE_STEP 0.5,
     * which takes 5 minutes.
     */
    @Test
    fun nearThePole_thePeriodsDifferFromTheSunOnlyWhileItGrazesALimit() {
        val limits = Hour.values().flatMap { listOf(it.lower, it.upper) }
        for (latitude in listOf(85.0, 87.0, 89.9)) {
            val found = Hour.values().associateWith { mutableListOf<Pair<String, List<Triple<Long, String, Double>>>>() }
            val longitudes = generateSequence(-180.0) { it + LONGITUDE_STEP }.takeWhile { it < 180.0 }.toList()
            for (longitude in longitudes) {
                val place = Place("$latitude $longitude", latitude, longitude, ZoneOffset.ofHours((longitude / 15.0).roundToInt()).id)
                val firstNoon = firstDate.atTime(12, 0).toInstant(ZoneOffset.UTC).minusSeconds((longitude * 240.0).toLong())
                val nearALimit = (0L until DAYS_IN_2026).filter { index ->
                    listOf(0L, 12L).any { hours ->
                        val altitude = place.altitude(firstNoon.plusSeconds((index * 24 + hours) * 3600L))
                        limits.any { abs(altitude - it) < 0.5 }
                    }
                }
                val lighting = nearALimit.flatMap { it - 1..it + 1 }.distinct()
                    .associateWith { SolarRiseSetSolver.solve(firstDate.plusDays(it), place.zone, place.observer) }
                for ((hour, grazes) in found) {
                    val wrong = lighting.keys.filter { it + 1 in lighting }
                        .flatMap { wrongMinutes(place, hour, lighting.getValue(it), lighting.getValue(it + 1)) }
                    grazes.addAll(successiveMinutes(wrong).map { "${place.name} ${Instant.ofEpochSecond(it.first().first * MINUTE)}" to it })
                }
            }
            report { "GRAZE | $latitude | ${longitudes.size} longitudes" }
            for ((hour, grazes) in found) {
                for ((kind, ofKind) in grazes.groupBy { it.second.first().second }) {
                    val longest = ofKind.maxByOrNull { it.second.size }!!
                    val degrees = ofKind.maxOf { graze -> graze.second.maxOf { it.third } }
                    report {
                        "GRAZE | $latitude $hour | $kind | ${ofKind.size} times | longest ${longest.second.size} min (${longest.first}) | " +
                            "%.4f degrees off at most".format(degrees)
                    }
                    assertTrue("$latitude $hour $kind: $degrees degrees off", degrees < GRAZE_DEGREES)
                }
            }
        }
    }

    /** The minutes of [wrong], in order of time, as groups without a gap in which the same is wrong. */
    private fun successiveMinutes(wrong: List<Triple<Long, String, Double>>): List<List<Triple<Long, String, Double>>> {
        val groups = mutableListOf<MutableList<Triple<Long, String, Double>>>()
        for (minute in wrong) {
            val last = groups.lastOrNull()?.last()
            if (last != null && last.first == minute.first - 1 && last.second == minute.second) groups.last().add(minute) else groups.add(mutableListOf(minute))
        }
        return groups
    }

    /**
     * Where the Sun passes both limits every morning and evening, both hours begin and end at their limits, on every date.
     * Reports every value of the dates in milliseconds, so that a change of the solver can be compared with the state before it.
     */
    @Test
    fun ordinaryPlaces_haveBothHoursBetweenTheirLimitsOnEveryDate() {
        for (place in ordinary) {
            for ((index, day) in place.days.withIndex()) {
                val date = firstDate.plusDays(index - 1L)
                val events = listOf(day.solarNoon, day.sunrise, day.sunset, day.sunriseBeforeNoon, day.sunsetAfterNoon)
                val phases = listOf(
                    day.morningGoldenHour, day.eveningGoldenHour, day.morningBlueHour, day.eveningBlueHour,
                    day.morningCivilTwilight, day.morningNauticalTwilight, day.morningAstronomicalTwilight,
                    day.eveningCivilTwilight, day.eveningNauticalTwilight, day.eveningAstronomicalTwilight
                )
                val instants = events.map { it?.instantUtc } + phases.flatMap { listOf(it?.startInstantUtc, it?.endInstantUtc) }
                report { "VALUES | ${place.name} $date | " + instants.joinToString(" ") { it?.toEpochMilli()?.toString() ?: "-" } }
                for (hour in Hour.values()) {
                    val morning = hour.morning(day)!!
                    val evening = hour.evening(day)!!
                    val limits = listOf(
                        morning.startInstantUtc to hour.lower, morning.endInstantUtc to hour.upper,
                        evening.startInstantUtc to hour.upper, evening.endInstantUtc to hour.lower
                    )
                    for ((instant, limit) in limits) {
                        assertEquals("${place.name} $date $hour", limit, place.altitude(instant), ALTITUDE_TOLERANCE_DEGREES)
                    }
                }
            }
        }
    }
}
