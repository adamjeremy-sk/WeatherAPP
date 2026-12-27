// Tests that the name of every phase, in the day's list and as the current one, is the one of the Sun's altitude at that moment.
// Limits of the night and the twilights: U.S. Naval Observatory, https://aa.usno.navy.mil/faq/RST_defs. The altitude is
// SolarPositionEngine's, which JplHorizonsGoldenTest holds. Golden and blue hour have no official limits: LightingDefinitions.
package com.weatherapp.libre.solar

import com.weatherapp.libre.SolarPhaseDetail
import com.weatherapp.libre.SolarPhaseKind
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.naturalLightRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PhaseNameFollowsTheSunTest {

    private class City(val name: String, latitude: Double, longitude: Double, zone: String) {
        val observer = Observer(latitude, longitude)
        val zone: ZoneId = ZoneId.of(zone)

        fun altitude(instant: Instant): Double = SolarPositionEngine.computeTopocentric(instant, observer).trueAltitudeDegrees
        fun at(localTime: String): Instant = LocalDateTime.parse(localTime).atZone(zone).toInstant()
        fun list(date: LocalDate, now: Instant = LONG_AGO): List<SolarPhaseDetail> = naturalLightRows(date, zone, observer, now, is24Hour = true)
        fun current(now: Instant): SolarPhaseDetail? = SolarLightingEngine.currentSolarPhase(zone, observer, now)
    }

    private companion object {
        const val MINUTE = 60L
        const val STEP = 10 * MINUTE

        /** Sunrise and sunset are highlighted for this long after their moment. */
        const val EVENT_SECONDS = 180L

        const val HORIZON = -0.8333
        val LONG_AGO: Instant = Instant.EPOCH
        val EVENTS = setOf("Sunrise", "Sunset")
        val POLAR = setOf("Midnight Sun", "Polar Night")

        /** They lie on top of the other phases. */
        val OUTSIDE_THE_CHAIN = EVENTS + setOf("Golden Hour", "Blue Hour")

        val london = City("London", 51.5074, -0.1278, "Europe/London")
        val regina = City("Regina", 50.4452, -104.6189, "America/Regina")
        val reykjavik = City("Reykjavik", 64.1466, -21.9426, "Atlantic/Reykjavik")
        val cities = listOf(
            london,
            regina,
            City("Calgary", 51.0447, -114.0719, "America/Edmonton"),
            reykjavik,
            City("Edmonton", 53.5461, -113.4938, "America/Edmonton"),
            City("Sydney", -33.8688, 151.2093, "Australia/Sydney"),
            City("Tromso", 69.6492, 18.9553, "Europe/Oslo")
        )

        val firstDate: LocalDate = LocalDate.of(2026, 1, 1)
        val dates = (0 until 365L).map { firstDate.plusDays(it) }

        /** The rows of every date that follow one another, golden and blue hour, sunrise and sunset left out. */
        val chains: Map<City, List<SolarPhaseDetail>> by lazy {
            cities.associateWith { city -> dates.flatMap { city.list(it) }.filter { it.name !in OUTSIDE_THE_CHAIN } }
        }

        fun chainName(altitude: Double): String = when {
            altitude < -18.0 -> "Night"
            altitude < -12.0 -> "Astronomical Twilight"
            altitude < -6.0 -> "Nautical Twilight"
            altitude < HORIZON -> "Civil Twilight"
            else -> "Daytime"
        }

        /**
         * Of the phases at an altitude the one that spans the fewest degrees. Also where the Sun turns inside the limits of
         * the golden or blue hour (north of about 60°): that hour then lasts to the turn. Not on the dates of the midnight
         * sun and the polar night, which have one row.
         */
        fun narrowestName(altitude: Double): String = when {
            altitude in -8.0..-4.0 -> "Blue Hour"
            altitude in HORIZON..6.0 -> "Golden Hour"
            else -> chainName(altitude)
        }

        fun kindName(kind: SolarPhaseKind): String =
            kind.name.removeSuffix("_MORNING").removeSuffix("_EVENING").split("_").joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }
    }

    private fun assertNone(misses: List<String>) =
        assertTrue("${misses.size} misses:\n" + misses.take(40).joinToString("\n"), misses.isEmpty())

    /** Every 10 minutes of 2026 there is one row, and its name fits the altitude of that moment or of a minute beside it. */
    @Test
    fun everyTenMinutes_theRowHasTheNameOfTheSunsAltitude() {
        val misses = mutableListOf<String>()
        for ((city, rows) in chains) {
            var time = firstDate.atStartOfDay(city.zone).toInstant()
            val end = firstDate.plusYears(1).atStartOfDay(city.zone).toInstant()
            var index = 0
            while (time < end) {
                while (index < rows.lastIndex && rows[index].endInstant!! <= time) index++
                val row = rows[index]
                if (time < row.startInstant!! || time >= row.endInstant!!) misses.add("${city.name} $time is in no row")
                val altitudes = listOf(-MINUTE, 0L, MINUTE).map { city.altitude(time.plusSeconds(it)) }
                val isRight = when (row.name) {
                    "Midnight Sun" -> altitudes.any { it > HORIZON }
                    "Polar Night" -> altitudes.any { it < HORIZON }
                    else -> altitudes.any { chainName(it) == row.name }
                }
                if (!isRight) misses.add("${city.name} $time | ${row.name} | %.2f, %s".format(altitudes[1], chainName(altitudes[1])))
                time = time.plusSeconds(STEP)
            }
        }
        assertNone(misses)
    }

    /** One minute inside its first and its last moment every row is in its own range, however short the rest is. */
    @Test
    fun oneMinuteFromItsEdges_everyRowIsInItsRange() {
        val misses = mutableListOf<String>()
        for ((city, rows) in chains) {
            for (row in rows.filter { it.name !in POLAR && it.startInstant!!.plusSeconds(2 * MINUTE) < it.endInstant!! }) {
                for (time in listOf(row.startInstant!!.plusSeconds(MINUTE), row.endInstant!!.minusSeconds(MINUTE))) {
                    val altitude = city.altitude(time)
                    if (chainName(altitude) != row.name) misses.add("${city.name} $time | ${row.name} | %.2f, %s".format(altitude, chainName(altitude)))
                }
            }
        }
        assertNone(misses)
    }

    /** Also twenty minutes after midnight, when rows of the evening before can stand on top of the list. */
    @Test
    fun noList_hasTwoRowsOfTheSameTwilightInARow() {
        val misses = mutableListOf<String>()
        for (city in cities) {
            for (date in dates) {
                val afterMidnight = date.atStartOfDay(city.zone).toInstant().plusSeconds(20 * MINUTE)
                for (list in listOf(city.list(date), city.list(date, afterMidnight))) {
                    val names = list.map { it.name }.filter { it !in OUTSIDE_THE_CHAIN }
                    if (names.zipWithNext().any { (left, right) -> left == right }) misses.add("${city.name} $date | $names")
                    // The widget chooses its short texts by the name, the list by the kind.
                    list.filter { it.name != kindName(it.kind) }.forEach { misses.add("${city.name} $date | ${it.name} is a ${it.kind}") }
                }
            }
        }
        assertNone(misses)
    }

    /** The rows above the daytime are the morning's and those below it the evening's, in bright nights too. */
    @Test
    fun everyRow_hasTheKindOfItsSideOfTheDay() {
        val misses = mutableListOf<String>()
        for (city in cities) {
            for (date in dates) {
                val kinds = city.list(date).map { it.kind }
                val daytime = kinds.indexOf(SolarPhaseKind.DAYTIME)
                if (daytime < 0) continue // a polar day or night, one row
                val morning = kinds.take(daytime).filter { it != SolarPhaseKind.SUNRISE && !it.name.endsWith("_MORNING") }
                val evening = kinds.drop(daytime + 1).filter { it != SolarPhaseKind.SUNSET && !it.name.endsWith("_EVENING") }
                if (morning.isNotEmpty() || evening.isNotEmpty()) misses.add("${city.name} $date | in the morning $morning, in the evening $evening")
            }
        }
        assertNone(misses)
    }

    /** golden/evenings/evenings.txt: in London no dusk at -18 on May 22, whose dawn has one, and no dawn on July 21, whose dusk has one. */
    @Test
    fun london_eachSideOfTheDateIsDecidedForItself() {
        fun ends(date: String) = london.list(LocalDate.parse(date)).let { it.first().kind to it.last().kind }
        assertEquals(SolarPhaseKind.NIGHT_MORNING to SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING, ends("2026-05-22"))
        assertEquals(SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING, ends("2026-07-21").first)
        assertEquals(SolarPhaseKind.NIGHT_MORNING, ends("2026-07-22").first)
    }

    /** The two places of audit finding M8. */
    @Test
    fun currentPhase_isATwilightInTheBrightNightsOfTheAudit() {
        assertEquals("Astronomical Twilight", london.current(london.at("2026-06-21T23:30"))!!.name)
        assertEquals("Civil Twilight", reykjavik.current(reykjavik.at("2026-06-21T01:00"))!!.name)
    }

    /**
     * Where phases overlap the narrower one is current, in the morning as in the evening. Around May 9 in Reykjavik the
     * blue hour of the evening ends after midnight, on the list of the day before.
     */
    @Test
    fun currentPhase_isTheNarrowestOfTheSunsAltitude() {
        val misses = mutableListOf<String>()
        val days = listOf(regina, london).flatMap { city -> listOf(3, 6, 9, 12).map { city to LocalDate.of(2026, it, 21) } } +
            (8..10).map { reykjavik to LocalDate.of(2026, 5, it) }
        for ((city, date) in days) {
            var time = date.atStartOfDay(city.zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(city.zone).toInstant()
            while (time < end) {
                val phase = city.current(time)?.name
                val fitting = listOf(-MINUTE, 0L, MINUTE).map { narrowestName(city.altitude(time.plusSeconds(it))) }.toSet()
                val isEvent = (city.altitude(time.minusSeconds(EVENT_SECONDS)) < HORIZON) != (city.altitude(time) < HORIZON)
                val isRight = if (isEvent) phase in EVENTS else phase in fitting
                if (!isRight) misses.add("${city.name} $time | $phase | %.2f, %s".format(city.altitude(time), fitting))

                val highlighted = city.list(date, time).filter { it.isCurrentActivePhase }.map { it.name }
                if (phase !in highlighted) misses.add("${city.name} $time | current is $phase, highlighted are $highlighted")
                time = time.plusSeconds(STEP)
            }
        }
        assertNone(misses)
    }

    /** The Sun passes -6 before midnight and -8 after it: today's list starts in nautical twilight, yesterday's blue hour still runs. */
    @Test
    fun reykjavik_blueHourPastMidnight_isCurrentAndOnTopOfTodaysList() {
        val now = reykjavik.at("2026-05-09T00:20")
        assertTrue("-6 before midnight", reykjavik.altitude(reykjavik.at("2026-05-09T00:00")) < -6.0)
        assertTrue("-8 after ${reykjavik.altitude(now)}", reykjavik.altitude(now) > -8.0)
        assertEquals(SolarPhaseKind.BLUE_HOUR_EVENING, reykjavik.current(now)!!.kind)
        val rows = reykjavik.list(LocalDate.parse("2026-05-09"), now)
        assertEquals(listOf(SolarPhaseKind.BLUE_HOUR_EVENING, SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING), rows.take(2).map { it.kind })
        assertEquals(rows.take(2), rows.filter { it.isCurrentActivePhase })
    }

    /** A minute before the event the narrower of the two phases is current, a minute after it the event itself. */
    @Test
    fun currentPhase_beforeAndAfterSunriseAndSunset() {
        val date = LocalDate.of(2026, 9, 21)
        fun moment(kind: SolarPhaseKind) = regina.list(date).single { it.kind == kind }.startInstant!!
        fun currentAt(kind: SolarPhaseKind, seconds: Long) = regina.current(moment(kind).plusSeconds(seconds))!!.kind
        assertEquals(SolarPhaseKind.CIVIL_TWILIGHT_MORNING, currentAt(SolarPhaseKind.SUNRISE, -MINUTE))
        assertEquals(SolarPhaseKind.SUNRISE, currentAt(SolarPhaseKind.SUNRISE, MINUTE))
        assertEquals(SolarPhaseKind.GOLDEN_HOUR_MORNING, currentAt(SolarPhaseKind.SUNRISE, EVENT_SECONDS + MINUTE))
        assertEquals(SolarPhaseKind.GOLDEN_HOUR_EVENING, currentAt(SolarPhaseKind.SUNSET, -MINUTE))
        assertEquals(SolarPhaseKind.SUNSET, currentAt(SolarPhaseKind.SUNSET, MINUTE))
        assertEquals(SolarPhaseKind.CIVIL_TWILIGHT_EVENING, currentAt(SolarPhaseKind.SUNSET, EVENT_SECONDS + MINUTE))
    }
}
