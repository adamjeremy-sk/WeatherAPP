// Tests which station serves a place: within 50 km, within 300 m of its height, the nearest three at most.
package com.weatherapp.libre.charts

import com.weatherapp.libre.rails.RepoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StationsTest {

    private val stations = Stations.parse(File(RepoRoot.find(), "app/src/main/assets/${Stations.ASSET}").readText())

    private fun names(kind: StationKind, latitude: Double, longitude: Double, elevation: Double?) =
        stations.fitting(kind, latitude, longitude, elevation).map { it.station.name }

    @Test
    fun canmoreNeverGetsTheStationOnTheRidge() {
        val fitting = names(StationKind.C, 51.089, -115.359, 1309.0)
        assertEquals("BANFF CS", fitting.first())
        assertTrue(fitting.toString(), "NAKISKA RIDGETOP" !in fitting)
        assertTrue(names(StationKind.R, 51.089, -115.359, 1309.0).none { "NAKISKA" in it })
        // It is 20 km away: only the height rules it out.
        assertTrue("NAKISKA RIDGETOP" in names(StationKind.C, 51.089, -115.359, null))
    }

    @Test
    fun anAirportFitsByTheSameRule() {
        assertEquals(listOf("Banff", "Bow Valley"), names(StationKind.A, 51.089, -115.359, 1309.0))
        assertEquals("CYQR", stations.fitting(StationKind.A, 50.45, -104.62, 579.0).first().station.id)
        assertEquals("EDDB", stations.fitting(StationKind.A, 52.52, 13.41, 38.0).single().station.id)
        assertEquals(emptyList<String>(), names(StationKind.A, 29.65, 91.1, 3650.0))
        // Only U.S. airports for what is asked of the climate centers.
        val american = stations.fitting(StationKind.A, 46.81, -100.78, 514.0) { it.isAmerican }
        assertEquals("KBIS", american.first().station.id)
        assertTrue(stations.fitting(StationKind.A, 50.45, -104.62, 579.0) { it.isAmerican }.isEmpty())
    }

    @Test
    fun torontoIqaluitDenverAndHonoluluGetTheirNearest() {
        assertEquals("TORONTO CITY", names(StationKind.C, 43.6535, -79.3839, 91.0).first())
        assertEquals("CXTO", stations.fitting(StationKind.A, 43.6535, -79.3839, 91.0).first().station.id)
        assertEquals("2402592", stations.fitting(StationKind.C, 63.7467, -68.517, 34.0).first().station.id)
        assertEquals("KBKF", stations.fitting(StationKind.A, 39.7392, -104.9847, 1609.0).first().station.id)
        val honolulu = stations.fitting(StationKind.A, 21.3069, -157.8583, 7.0)
        assertEquals("PHNL", honolulu.first().station.id)
        assertEquals(6.9, honolulu.first().distanceKm, 0.1)
        assertEquals(3, honolulu.size)
    }

    @Test
    fun berlinHasNoCanadianStationOrArea() {
        for (kind in listOf(StationKind.C, StationKind.R)) assertEquals(emptyList<String>(), names(kind, 52.52, 13.41, 38.0))
    }

    @Test
    fun aRowWithAPositionOrHeightOutsideTheRangesIsLeftOut() {
        val list = Stations.parse(
            "A\tsouth\t-99.99\t0\t10\tsouth\tCN\nA\teast\t0\t180.5\t10\teast\tCN\n" +
                "A\thigh\t0\t0\t9999\thigh\tCN\nA\tgood\t0\t0\t10\tgood\tCN"
        )
        assertEquals(listOf("good"), list.fitting(StationKind.A, 0.0, 0.0, null).map { it.station.name })
        assertEquals(emptyList<String>(), list.fitting(StationKind.A, -99.99, 0.0, null).map { it.station.name })
    }

    @Test
    fun theLimitsAre50KilometresAnd300Metres() {
        // One degree of latitude is 111.19 km on the sphere used here.
        val list = Stations.parse("C\ta\t50.449\t0\t400\tnear\t\nC\tb\t50.450\t0\t400\tfar\t\nC\tc\t50\t0\t401\thigh\t\nC\td\t50\t0\t\tunknown\t")
        assertEquals(listOf("unknown", "near"), list.fitting(StationKind.C, 50.0, 0.0, 100.0).map { it.station.name })
    }
}
