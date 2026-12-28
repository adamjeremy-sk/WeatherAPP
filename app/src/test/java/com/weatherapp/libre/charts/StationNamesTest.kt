// Tests that the station names are written as people write them, by examples and over the whole bundled list.
package com.weatherapp.libre.charts

import com.weatherapp.libre.rails.RepoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StationNamesTest {

    private val names = StationNames.of(RuntimeEnvironment.getApplication())

    private val asset = File(RepoRoot.find(), "app/src/main/assets/${Stations.ASSET}").readText()

    /** How many letters longer each whole word is than its short form in the list. */
    private val growth = mapOf("INTL" to 9, "INT'L" to 8, "ARPT" to 3, "APRT" to 3, "MUNI" to 5, "RGNL" to 4, "CNTY" to 2, "FLD" to 2, "MEM" to 5, "ISL" to 3, "EXEC" to 5)

    @Test
    fun shortFormsBecomeWords() {
        for ((given, written) in mapOf(
            "Regina Intl Arpt" to "Regina International Airport",
            "Berlin/Brandenburg Intl" to "Berlin/Brandenburg International",
            "Fort Campbell Arpt(AAF)" to "Fort Campbell Airport(AAF)",
            "Aberdeen Rgnl Arpt" to "Aberdeen Regional Airport",
            "Ames Muni Arpt" to "Ames Municipal Airport",
            "Houghton Cnty Mem" to "Houghton County Memorial",
            "La Pointe/Madeline Isl Arpt" to "La Pointe/Madeline Island Airport",
            "Lackland AFB/Kelly Fld" to "Lackland AFB/Kelly Field",
            "Andrews AFB" to "Andrews AFB",
            "Munising Lakeshore" to "Munising Lakeshore",
            "Tampa/MacDill AFB" to "Tampa/MacDill AFB"
        )) assertEquals(written, names.written(given))
    }

    @Test
    fun namesInCapitalsAreWrittenInNormalLetters() {
        for ((given, written) in mapOf(
            "REGINA INTL" to "Regina International",
            "BANFF CS" to "Banff CS",
            "PORT ALBERNI AIRPORT (AUT)" to "Port Alberni Airport (AUT)",
            "FORT MCMURRAY CS" to "Fort McMurray CS",
            "OTTAWA MACDONALD-CARTIER INTL" to "Ottawa Macdonald-Cartier International",
            "CARMAN U OF M CS" to "Carman U of M CS",
            "VAL-D'OR" to "Val-d'Or",
            "L'ASSOMPTION" to "L'Assomption",
            "POINTE DE L'ISLET" to "Pointe de l'Islet",
            "LUTSELK'E" to "Lutselk'e",
            "ST. ALBAN'S" to "St. Alban's",
            "ÎLES-DE-LA-MADELEINE" to "Îles-de-la-Madeleine",
            "POINTE-À-LA-CROIX" to "Pointe-à-la-Croix",
            "LA RONGE RCS" to "La Ronge RCS",
            "THE PAS" to "The Pas",
            "PRINCE EDWARD (PICTON) AREA" to "Prince Edward (Picton) Area",
            "HALIFAX (AÉROPORT)" to "Halifax (Aéroport)"
        )) assertEquals(written, names.written(given))
    }

    @Test
    fun noNameOfTheListIsEmptyOrLongerThanByItsWholeWords() {
        val rows = asset.lines().filter { it.isNotEmpty() }.map { it.split('\t') }
        // The one row without a name, at 0° N 0° E, is refused when read
        assertEquals(listOf("NCPL"), rows.filter { it[5].isEmpty() }.map { it[1] })
        assertTrue(Stations.parse(asset, names).fitting(StationKind.A, 0.0, 0.0, null).isEmpty())
        val all = rows.flatMap { row -> if (row[0] == "R") listOf(row[5], row[6]) else listOf(row[5]) }.filter { it.isNotEmpty() }
        assertTrue("${all.size}", all.size > 7000)
        for (name in all) {
            val written = names.written(name)
            val more = Regex("[\\p{L}']+").findAll(name).sumOf { growth[it.value.uppercase()] ?: 0 }
            assertEquals("$name: $written", name.length + more, written.length)
            assertTrue(written, Regex("\\b(Intl|Arpt|Muni|Rgnl|Cnty|Fld|Mem|Isl|Exec|INTL|MUNI|APRT)\\b").find(written) == null)
        }
    }

    @Test
    fun noCanadianNameIsLeftInCapitals() {
        val codes = setOf("AAFC", "CAPMON", "CFIA", "INRS", "PFRA", "UBCO")
        val canadian = asset.lines().filter { it.startsWith("C\t") || it.startsWith("R\t") }.map { names.written(it.split('\t')[5]) }
        assertEquals(943 + 636, canadian.size)
        val inCapitals = canadian.flatMap { Regex("\\p{Lu}{4,}").findAll(it).map { word -> word.value }.toList() }.toSet()
        assertTrue("$inCapitals", codes.containsAll(inCapitals))
    }
}
