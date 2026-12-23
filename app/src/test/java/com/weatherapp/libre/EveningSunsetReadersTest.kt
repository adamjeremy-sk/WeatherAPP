// Tests that the solar summary and Night Visibility read the evening that follows a date's noon, also where it ends after midnight.
// Source: the independent model docs/sources/r2-reference/oracle/oracle.py; times from golden/evenings/evenings.txt.
package com.weatherapp.libre

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class EveningSunsetReadersTest {

    private companion object {
        const val TOLERANCE_SECONDS = 60.0
        const val EVENING_TWILIGHT = "Astronomical Twilight"
        const val NIGHT = "Astronomical Night"
    }

    /**
     * Utqiagvik, where each August sunset is about 3 degrees south of the one before. The model's sunsets after the noons
     * of 2026-08-04 and 08-06 are at azimuth 341.80 and 337.13; the calendar's sunsets of these two dates, 24 hours
     * before, are at 344.55 and 339.36. The azimuth is computed from the model's sun(), eq() and gast() at the sunset of
     * the evenings file.
     */
    @Test
    fun summary_sunsetAzimuthIsTheEveningSunsets() {
        for ((date, azimuth) in listOf("2026-08-04" to 342, "2026-08-06" to 337)) {
            val summary = WeatherRepository().calculateSolarSummary(71.2906, -156.7886, 0.0, LocalDate.parse(date), "America/Anchorage")
            assertEquals(date, azimuth, summary.sunsetAzimuthDegrees)
        }
    }

    /** Each evening's astronomical twilight ends after the second midnight of its date, and not near a full hour. */
    @Test
    fun nightVisibility_nightBeginsWhereTheEveningsAstronomicalTwilightEnds() = runBlocking {
        class Evening(val name: String, val latitude: Double, val longitude: Double, val zone: String, val date: String, val twilightEnd: String)

        val evenings = listOf(
            Evening("St. John's", 47.5615, -52.7126, "America/St_Johns", "2026-06-20", "2026-06-21T02:39:24Z"),
            Evening("Urumqi", 43.8256, 87.6168, "Asia/Shanghai", "2026-06-20", "2026-06-20T16:19:09Z")
        )
        for (evening in evenings) {
            val location = LocationItem(
                id = 1L, name = evening.name, admin1 = "", country = "", latitude = evening.latitude, longitude = evening.longitude
            )
            val periods = NightVisibilityManager()
                .calculateVisibilityPeriods(listOf(LocalDate.parse(evening.date)), ZoneId.of(evening.zone), location).single().periods
            val firstOfTheNight = periods.indexOfFirst { it.twilightStatus == NIGHT }
            assertTrue("${evening.name}: a night after a twilight", firstOfTheNight > 0)
            assertEquals(evening.name, EVENING_TWILIGHT, periods[firstOfTheNight - 1].twilightStatus)

            val expected = Instant.parse(evening.twilightEnd)
            for (boundary in listOf(periods[firstOfTheNight - 1].endUtc, periods[firstOfTheNight].startUtc)) {
                val seconds = Duration.between(expected, boundary).toMillis() / 1000.0
                assertEquals("${evening.name}: seconds from $expected to $boundary", 0.0, seconds, TOLERANCE_SECONDS)
            }
        }
    }
}
