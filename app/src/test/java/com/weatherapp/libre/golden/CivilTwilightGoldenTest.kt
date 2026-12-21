// Golden test: civil twilight against the times published by the U.S. Naval Observatory.
// Source: https://aa.usno.navy.mil/api/rstt/oneday, retrieved 2026-12-21 (src/test/resources/golden/usno-rstt/README.md).
// Tolerance: 90 s = 30 s of rounding in the published times + the app's claim of 1 minute.
package com.weatherapp.libre.golden

import com.weatherapp.libre.solar.Observer
import com.weatherapp.libre.solar.SolarRiseSetSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class CivilTwilightGoldenTest {

    private companion object {
        const val TOLERANCE_SECONDS = 90.0
        const val MINIMUM_COMPARED = 50
        const val FILE_COUNT = 28
        const val NO_TWILIGHT = "\"Object continuously above the Twilight Limit\""
    }

    @Test
    fun civilTwilight_matchesNavalObservatory_in28Files() {
        val pages = UsnoRiseSet.loadAll()
        val misses = mutableListOf<String>()
        var compared = 0
        var filesChecked = 0

        for (page in pages) {
            val observer = Observer(page.city.latitudeDegrees, page.city.longitudeDegrees)
            val twilightEvents = page.sunEvents.filter {
                it.phenomenon == UsnoRiseSet.BEGIN_CIVIL_TWILIGHT || it.phenomenon == UsnoRiseSet.END_CIVIL_TWILIGHT
            }
            for (event in twilightEvents) {
                // The file covers a UT day, the solver a local day: solve the local day of the published time.
                val localDate = event.instantUtc.atZone(page.city.zone).toLocalDate()
                val day = SolarRiseSetSolver.solve(localDate, page.city.zone, observer)
                val actual = if (event.phenomenon == UsnoRiseSet.BEGIN_CIVIL_TWILIGHT) {
                    day.morningCivilTwilight?.startInstantUtc
                } else {
                    day.eveningCivilTwilight?.endInstantUtc
                }
                val difference = actual?.let { Duration.between(event.instantUtc, it).toMillis() / 1000.0 }
                val line = "${page.city.name} $localDate ${event.phenomenon} | ${event.instantUtc} | $actual | $difference s | $TOLERANCE_SECONDS s"
                println("GOLDEN | $line")
                if (difference == null || Math.abs(difference) > TOLERANCE_SECONDS) misses.add(line)
                compared++
            }

            val noTwilight = page.text.contains(NO_TWILIGHT)
            if (noTwilight) {
                val day = SolarRiseSetSolver.solve(page.dateUtc, page.city.zone, observer)
                println("GOLDEN | ${page.city.name} ${page.dateUtc} no civil twilight | none | ${day.morningCivilTwilight}, ${day.eveningCivilTwilight}")
                assertNull("${page.city.name} ${page.dateUtc} morning", day.morningCivilTwilight)
                assertNull("${page.city.name} ${page.dateUtc} evening", day.eveningCivilTwilight)
            }
            if (noTwilight || twilightEvents.isNotEmpty()) filesChecked++
        }

        assertTrue("Outside the tolerance:\n" + misses.joinToString("\n"), misses.isEmpty())
        assertEquals("Files checked", FILE_COUNT, filesChecked)
        // Counted in the text of the files, not with the reader, so an entry that the reader drops is noticed.
        val published = Regex("\"(${UsnoRiseSet.BEGIN_CIVIL_TWILIGHT}|${UsnoRiseSet.END_CIVIL_TWILIGHT})\"")
        assertEquals(pages.sumOf { published.findAll(it.text).count() }, compared)
        assertTrue("Only $compared times compared", compared >= MINIMUM_COMPARED)
    }
}
