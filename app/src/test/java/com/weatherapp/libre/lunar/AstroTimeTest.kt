package com.weatherapp.libre.lunar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

class AstroTimeTest {

    @Test
    fun testPre1970RoundTrip() {
        val apollo11Landing = Instant.parse("1969-07-20T20:17:00Z")
        val exactNegativeHalfSecond = Instant.parse("1969-12-31T23:59:59.500Z")

        val roundTrip1 = AstroTime.jdUtcToInstant(AstroTime.instantToJdUtc(apollo11Landing))
        val diffNanos1 = Duration.between(apollo11Landing, roundTrip1).abs().toNanos()
        assertTrue("Apollo 11 difference $diffNanos1 ns exceeds Double JD precision limit (200 µs)", diffNanos1 < 200_000)

        val roundTrip2 = AstroTime.jdUtcToInstant(AstroTime.instantToJdUtc(exactNegativeHalfSecond))
        val diffNanos2 = Duration.between(exactNegativeHalfSecond, roundTrip2).abs().toNanos()
        assertTrue("Negative half second difference $diffNanos2 ns exceeds Double JD precision limit (200 µs)", diffNanos2 < 200_000)
    }

    @Test
    fun testEpochBoundary() {
        val epoch = Instant.EPOCH
        val roundTrip = AstroTime.jdUtcToInstant(AstroTime.instantToJdUtc(epoch))
        assertEquals(epoch, roundTrip)
    }

    @Test
    fun testModernRoundTrip() {
        val modernInstant = Instant.parse("2026-06-21T12:00:00Z")
        val roundTrip = AstroTime.jdUtcToInstant(AstroTime.instantToJdUtc(modernInstant))
        assertEquals(modernInstant, roundTrip)
    }

    @Test
    fun testTtUtcInversionConsistency() {
        val instant = Instant.parse("2026-06-21T12:00:00Z")
        val jdUtc = AstroTime.instantToJdUtc(instant)
        val jdeTT = AstroTime.jdUtcToJdeTT(jdUtc)
        val invertedJdUtc = AstroTime.jdeTTToJdUtc(jdeTT)

        val diff = abs(invertedJdUtc - jdUtc)
        assertTrue("Inversion difference $diff exceeds threshold 1e-9", diff < 1e-9)
    }

    /** The table starts at 1972-01-01; 0.07 s before that the polynomials end 0.07 s higher, so TT there belongs to two times. */
    @Test
    fun testTtUtcInversion_onBothSidesOfEveryLeapSecond() {
        for ((ntpSeconds, _) in LeapSeconds.TABLE) {
            val step = Instant.ofEpochSecond(ntpSeconds - 2208988800L)
            for (offsetMillis in listOf(-86_400_000L, -1_000L, -100L, 0L, 1L, 1_000L, 86_400_000L)) {
                val instant = step.plusMillis(offsetMillis)
                val inverted = AstroTime.jdeTTToInstant(AstroTime.instantToJdeTT(instant))
                val differenceSeconds = Duration.between(instant, inverted).toNanos() / 1e9
                assertEquals("$step $offsetMillis ms", 0.0, differenceSeconds, 0.001)
            }
        }
    }

    @Test
    fun testTtMinusUtc_beforeAndAfterTheLeapSecondTable() {
        val before = Instant.parse("1971-12-31T00:00:00Z")
        val yearBefore = 2000.0 + (AstroTime.instantToJdUtc(before) - 2451545.0) / 365.25
        assertEquals(DeltaT.estimateSeconds(yearBefore), ttMinusUtcSeconds(before), 0.001)
        // No leap second is announced after 2017-01-01, so 32.184 s + 37 s stays.
        assertEquals(69.184, ttMinusUtcSeconds(Instant.parse("2100-01-01T00:00:00Z")), 0.001)
    }

    private fun ttMinusUtcSeconds(instant: Instant): Double =
        (AstroTime.instantToJdeTT(instant) - AstroTime.instantToJdUtc(instant)) * 86400.0

    @Test
    fun testJulianCenturiesTT() {
        assertEquals(0.0, AstroTime.julianCenturiesTT(2451545.0), 1e-15)
        assertEquals(1.0, AstroTime.julianCenturiesTT(2451545.0 + 36525.0), 1e-15)
    }
}
