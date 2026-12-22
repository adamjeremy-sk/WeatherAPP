// Golden test: the times of the Moon's phases against Meeus's two worked examples and the U.S. Naval Observatory.
// Source of the examples: Jean Meeus, Astronomical Algorithms, 2nd ed., ch. 49, p. 353, Examples 49.a and 49.b, as quoted
// in docs/sources/r2-reference/astronomia-tests/moonphase.test.js (JDE in TT, five decimals).
// Source of the phase lists: U.S. Naval Observatory, https://aa.usno.navy.mil/api/moon/phases/year?year=2024 and 2026,
// retrieved 2026-12-16, in UT and rounded to the minute; src/test/resources/golden/usno_moon_phases_2024.json and
// usno_moon_phases_2026.json are byte-for-byte copies of the files of the same name in docs/sources/r2-reference/.
// Tolerance of the phase lists, 60 s: the Naval Observatory prints whole minutes (up to 30 s of rounding) and Meeus ch. 49
// has a mean error of a few seconds and at most about 20 s; the independent model in docs/sources/r2-reference/oracle/
// stays within 50 s on the same lists.
package com.weatherapp.libre.golden

import com.google.gson.JsonParser
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import com.weatherapp.libre.lunar.MoonPhaseEvent
import com.weatherapp.libre.lunar.MoonPhaseName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.abs

class MoonPhaseGoldenTest {

    private companion object {
        const val EXAMPLE_TOLERANCE_DAYS = 0.00001
        const val PHASES_PER_FILE = 50
        const val PHASE_TOLERANCE_SECONDS = 60.0

        val PHASE_NAMES = mapOf(
            "New Moon" to MoonPhaseName.NEW_MOON,
            "First Quarter" to MoonPhaseName.FIRST_QUARTER,
            "Full Moon" to MoonPhaseName.FULL_MOON,
            "Last Quarter" to MoonPhaseName.LAST_QUARTER
        )
    }

    private fun loadPublished(year: Int): List<MoonPhaseEvent> {
        val path = "/golden/usno_moon_phases_$year.json"
        val stream = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing resource $path" }
        val root = JsonParser.parseString(stream.bufferedReader(Charsets.UTF_8).use { it.readText() }).asJsonObject
        val phases = root.getAsJsonArray("phasedata").map { it.asJsonObject }.map {
            val date = LocalDate.of(it["year"].asInt, it["month"].asInt, it["day"].asInt)
            val time = LocalTime.parse(it["time"].asString)
            MoonPhaseEvent(PHASE_NAMES.getValue(it["phase"].asString), date.atTime(time).toInstant(ZoneOffset.UTC))
        }
        assertEquals("$path: phases", PHASES_PER_FILE, phases.size)
        return phases
    }

    private fun assertMatchesPublished(year: Int) {
        val published = loadPublished(year)
        val start = LocalDate.of(year, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant()
        val computed = MoonPhaseCalculator.phaseEventsBetween(start, end)
        assertEquals("Phases of $year, in order", published.map { it.type }, computed.map { it.type })

        val differences = published.zip(computed) { expected, actual ->
            Duration.between(expected.instantUtc, actual.instantUtc).toMillis() / 1000.0
        }
        published.zip(differences) { expected, seconds ->
            println("GOLDEN | ${expected.type} ${expected.instantUtc} (s) | $seconds | $PHASE_TOLERANCE_SECONDS")
        }
        println("GOLDEN | largest difference in $year (s) | ${differences.maxOf { abs(it) }}")

        val misses = published.zip(differences).filterNot { (_, seconds) -> abs(seconds) <= PHASE_TOLERANCE_SECONDS }
            .map { (expected, seconds) -> "${expected.type} ${expected.instantUtc}: $seconds s" }
        assertTrue("${misses.size} phases of $year outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
    }

    @Test
    fun newMoon_matchesExample49a() {
        val jde = MoonPhaseCalculator.computeMeeusPhaseJde(-283.0)
        println("GOLDEN | Example 49.a (JDE) | $jde")
        assertEquals(2443192.65118, jde, EXAMPLE_TOLERANCE_DAYS)
    }

    @Test
    fun lastQuarter_matchesExample49b() {
        val jde = MoonPhaseCalculator.computeMeeusPhaseJde(544.75)
        println("GOLDEN | Example 49.b (JDE) | $jde")
        assertEquals(2467636.49186, jde, EXAMPLE_TOLERANCE_DAYS)
    }

    @Test
    fun phasesOf2024_matchNavalObservatory() {
        assertMatchesPublished(2024)
    }

    @Test
    fun phasesOf2026_matchNavalObservatory() {
        assertMatchesPublished(2026)
    }
}
