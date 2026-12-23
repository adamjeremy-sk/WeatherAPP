// Golden test: TT minus UTC against the IERS leap-second table.
// Source: https://hpiers.obspm.fr/iers/bul/bulc/ntp/leap-seconds.list, retrieved 2026-12-21, saved in
// docs/sources/r2-reference/leap-seconds.list. TT - UTC = 32.184 s + (TAI - UTC), exact since 1972-01-01.
// Meeus, Astronomical Algorithms, 2nd ed., p. 353, Example 49.a rounds the value of 1977-02-18 to 48 s.
// Tolerance: 0.001 s; a Julian Date in a Double is good to about 0.00004 s.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.AstroTime
import com.weatherapp.libre.lunar.LeapSeconds
import com.weatherapp.libre.rails.RepoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

class TimeScaleGoldenTest {

    private companion object {
        const val TOLERANCE_SECONDS = 0.001
        const val SECONDS_PER_DAY = 86400.0
        const val ENTRY_COUNT = 28
    }

    @Test
    fun ttMinusUtc_in1972() = assertTtMinusUtc(LocalDate.of(1972, 1, 2), 42.184)

    @Test
    fun ttMinusUtc_in1977() = assertTtMinusUtc(LocalDate.of(1977, 2, 18), 48.184)

    @Test
    fun ttMinusUtc_in2000() = assertTtMinusUtc(LocalDate.of(2000, 1, 1), 64.184)

    @Test
    fun ttMinusUtc_in2017() = assertTtMinusUtc(LocalDate.of(2017, 1, 2), 69.184)

    @Test
    fun ttMinusUtc_in2026() = assertTtMinusUtc(LocalDate.of(2026, 12, 21), 69.184)

    private fun assertTtMinusUtc(dateUtc: LocalDate, expectedSeconds: Double) {
        val jdUtc = AstroTime.instantToJdUtc(dateUtc.atStartOfDay(ZoneOffset.UTC).toInstant())
        val actualSeconds = (AstroTime.jdUtcToJdeTT(jdUtc) - jdUtc) * SECONDS_PER_DAY
        println("GOLDEN | TT - UTC $dateUtc (s) | $expectedSeconds | $actualSeconds | ${actualSeconds - expectedSeconds} | $TOLERANCE_SECONDS")
        assertEquals("TT - UTC on $dateUtc", expectedSeconds, actualSeconds, TOLERANCE_SECONDS)
    }

    @Test
    fun table_equalsTheSavedList() {
        val lines = File(RepoRoot.find(), "docs/sources/r2-reference/leap-seconds.list").readLines()
        val published = lines.filterNot { it.startsWith("#") || it.isBlank() }.map { line ->
            val (ntpSeconds, taiMinusUtc) = line.trim().split(Regex("\\s+"))
            ntpSeconds.toLong() to taiMinusUtc.toInt()
        }
        println("GOLDEN | leap-second entries | ${published.size} | ${LeapSeconds.TABLE.size}")
        assertTrue("Only ${published.size} entries read", published.size >= ENTRY_COUNT)
        assertEquals(published, LeapSeconds.TABLE)
    }
}
