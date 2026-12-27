// Tests that a Canadian place whose name was found in another language gets no fewer warnings than under its English name.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.CapArea
import com.weatherapp.libre.alerts.models.CapGeocode
import com.weatherapp.libre.alerts.models.CapInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class TranslatedPlaceNameMatchTest {

    /** The names of Regina in the recorded searches in English, French and Russian. */
    private val regina = LocationItem(name = "Regina", admin1 = "Saskatchewan", country = "Canada", countryCode = "CA", latitude = 50.45008, longitude = -104.6178)
    private val reginaInFrench = regina.copy(name = "Régina")
    private val reginaInRussian = regina.copy(name = "Реджайна", country = "Канада")

    private val around = listOf(Pair(50.0, -105.0), Pair(51.0, -105.0), Pair(51.0, -104.0), Pair(50.0, -104.0))
    private val elsewhere = listOf(Pair(52.0, -107.0), Pair(53.0, -107.0), Pair(53.0, -106.0), Pair(52.0, -106.0))

    private fun area(name: String, shape: List<Pair<Double, Double>>? = null) =
        CapArea(name, polygons = listOfNotNull(shape), geocodes = listOf(CapGeocode("layer:EC-MSC-SMC:1.0:CLC", "065000")))

    private fun match(place: LocationItem, vararg areas: CapArea): AlertMatcher.MatchResult = AlertMatcher.matchesLocation(
        CapAlert(
            identifier = "urn:oid:test", sender = "cap-pac@ec.gc.ca", sent = Instant.EPOCH, status = "Actual", msgType = "Alert",
            infoList = listOf(CapInfo(areaList = areas.toList()))
        ),
        place
    )

    @Test
    fun accentsDoNotKeepANameFromMatching() {
        assertTrue(match(regina, area("Regina - Moose Jaw")).isMatched)
        assertTrue(match(reginaInFrench, area("Regina - Moose Jaw")).isMatched)
        assertFalse(match(reginaInFrench, area("Saskatoon")).isMatched)
    }

    @Test
    fun aNameInOtherLettersCannotRuleOutAnAreaWithoutAShape() {
        val result = match(reginaInRussian, area("Regina"))
        assertTrue(result.isMatched)
        assertEquals(AlertMatcher.MatchRule.GEOCODE, result.rule)
        assertEquals("Regina", result.matchedAreaDesc)
    }

    @Test
    fun aShapeDecidesWhateverTheNameIs() {
        for (place in listOf(regina, reginaInFrench, reginaInRussian)) {
            assertEquals(place.name, AlertMatcher.MatchRule.POLYGON, match(place, area("Regina", around)).rule)
            assertFalse(place.name, match(place, area("Regina", elsewhere)).isMatched)
        }
    }

    @Test
    fun theAreaWithTheShapeIsTheOneThatIsNamed() {
        val result = match(reginaInRussian, area("Saskatoon"), area("Regina", around))
        assertEquals(AlertMatcher.MatchRule.POLYGON, result.rule)
        assertEquals("Regina", result.matchedAreaDesc)
    }

    @Test
    fun onlyAnAreaWithACodeOfThePublicForecastIsKnownByItsName() {
        val coded = CapArea("Regina", geocodes = listOf(CapGeocode("layer:EC-MSC-SMC:1.1:Newly_Active_Areas", "065000")))
        assertFalse(match(regina, coded).isMatched)
        assertFalse(match(reginaInRussian, coded).isMatched)
    }

    /** So the rule by name is for a file that ECCC has not been seen to send. */
    @Test
    fun everyAreaOfTheRecordedFilesHasAShape() {
        val folder = File(checkNotNull(javaClass.classLoader?.getResource("eccc")) { "No recordings" }.toURI())
        val areas = folder.listFiles().orEmpty().filter { it.extension == "cap" }
            .map { checkNotNull(CapXmlParser.parse(it.readText())) }
            .flatMap { message -> message.infoList.flatMap { it.areaList } }
        assertTrue("Only ${areas.size} areas", areas.size >= 6)
        assertEquals(emptyList<String>(), areas.filter { it.polygons.isEmpty() && it.circles.isEmpty() }.map { it.areaDesc })
    }
}
