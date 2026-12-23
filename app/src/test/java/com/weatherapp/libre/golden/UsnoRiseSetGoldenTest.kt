// Golden test: rise and set of the Sun and the Moon against the times published by the U.S. Naval Observatory.
// Source: https://aa.usno.navy.mil/api/rstt/oneday, retrieved 2026-12-21 (src/test/resources/golden/usno-rstt/README.md).
// Tolerance: 60 s. The published times are whole minutes, so up to 30 s are rounding; the independent model in
// docs/sources/r2-reference/oracle stays within 31 s on the same list; 60 s leaves the app half a minute.
// Some observers have an elevation, the published times are for sea level: elevation must not matter.
package com.weatherapp.libre.golden

import com.weatherapp.libre.lunar.MoonEventType
import com.weatherapp.libre.lunar.MoonRiseSetCalculator
import com.weatherapp.libre.solar.SolarRiseSetSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import com.weatherapp.libre.lunar.Observer as LunarObserver
import com.weatherapp.libre.lunar.Observer as SolarObserver

class UsnoRiseSetGoldenTest {

    private companion object {
        const val TOLERANCE_SECONDS = 60.0
    }

    @Test
    fun sunriseAndSunset_matchNavalObservatory_in28Files() {
        compare("sundata", { it.sunEvents }) { city, localDate, event ->
            val observer = SolarObserver(city.latitudeDegrees, city.longitudeDegrees, city.elevationMeters)
            val day = SolarRiseSetSolver.solve(localDate, city.zone, observer)
            if (event.phenomenon == UsnoRiseSet.RISE) day.sunrise?.instantUtc else day.sunset?.instantUtc
        }
    }

    @Test
    fun moonriseAndMoonset_matchNavalObservatory_in28Files() {
        compare("moondata", { it.moonEvents }) { city, localDate, event ->
            val observer = LunarObserver(city.latitudeDegrees, city.longitudeDegrees, city.elevationMeters)
            val type = if (event.phenomenon == UsnoRiseSet.RISE) MoonEventType.MOONRISE else MoonEventType.MOONSET
            MoonRiseSetCalculator.moonEventsForLocalDate(localDate, city.zone, observer)
                .filter { it.type == type }
                .map { it.instantUtc }
                .minByOrNull { Duration.between(event.instantUtc, it).abs() }
        }
    }

    /** Compares every published rise and set of one body ([section] of the files) with the time that [compute] gives. */
    private fun compare(
        section: String,
        published: (UsnoRiseSet.Page) -> List<UsnoRiseSet.PublishedEvent>,
        compute: (UsnoRiseSet.City, LocalDate, UsnoRiseSet.PublishedEvent) -> Instant?
    ) {
        val pages = UsnoRiseSet.loadAll()
        val misses = mutableListOf<String>()
        var compared = 0

        for (page in pages) {
            for (event in published(page).filter { it.phenomenon == UsnoRiseSet.RISE || it.phenomenon == UsnoRiseSet.SET }) {
                // The file covers a UT day, the app a local day: compute the local day of the published time.
                val localDate = event.instantUtc.atZone(page.city.zone).toLocalDate()
                val actual = compute(page.city, localDate, event)
                val difference = actual?.let { Duration.between(event.instantUtc, it).toMillis() / 1000.0 }
                val line = "$section ${page.city.name} $localDate ${event.phenomenon} | ${event.instantUtc} | $actual | $difference s | $TOLERANCE_SECONDS s"
                println("GOLDEN | $line")
                if (difference == null || Math.abs(difference) > TOLERANCE_SECONDS) misses.add(line)
                compared++
            }
        }

        assertTrue("${misses.size} of $compared outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
        // Counted in the text of the files, not with the reader, so an entry that the reader drops is noticed.
        val inFiles = pages.sumOf { countInText(it.text, section) }
        assertTrue("No rise or set in the text of the files", inFiles > 0)
        assertEquals("Times compared", inFiles, compared)
    }

    private fun countInText(text: String, section: String): Int {
        val body = text.substringAfter("\"$section\": [").substringBefore("]")
        return Regex("\"phen\": \"(${UsnoRiseSet.RISE}|${UsnoRiseSet.SET})\"").findAll(body).count()
    }
}
