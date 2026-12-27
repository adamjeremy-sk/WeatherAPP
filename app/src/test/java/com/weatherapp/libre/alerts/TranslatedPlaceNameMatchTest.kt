// Tests which warnings a Canadian place gets whose name was found in another language: every one whose shape holds it, and none by a name that cannot be compared.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.CapArea
import com.weatherapp.libre.alerts.models.CapGeocode
import com.weatherapp.libre.alerts.models.CapInfo
import com.weatherapp.libre.alerts.providers.EcccAlertReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranslatedPlaceNameMatchTest {

    /** The names of Regina in the recorded searches in English, French and Russian. */
    private val regina = LocationItem(name = "Regina", admin1 = "Saskatchewan", country = "Canada", countryCode = "CA", latitude = 50.45008, longitude = -104.6178)
    private val reginaInFrench = regina.copy(name = "Régina")
    private val reginaInRussian = regina.copy(name = "Реджайна", country = "Канада")

    private val around = listOf(Pair(50.0, -105.0), Pair(51.0, -105.0), Pair(51.0, -104.0), Pair(50.0, -104.0))
    private val elsewhere = listOf(Pair(52.0, -107.0), Pair(53.0, -107.0), Pair(53.0, -106.0), Pair(52.0, -106.0))

    private fun area(name: String, shape: List<Pair<Double, Double>>? = null) =
        CapArea(name, polygons = listOfNotNull(shape), geocodes = listOf(CapGeocode("layer:EC-MSC-SMC:1.0:CLC", "065000")))

    private fun match(place: LocationItem, vararg areas: CapArea): AlertMatcher.MatchResult = matchBlocks(place, CapInfo(areaList = areas.toList()))

    private fun matchBlocks(place: LocationItem, vararg blocks: CapInfo): AlertMatcher.MatchResult = AlertMatcher.matchesLocation(message(*blocks), place)

    private fun message(vararg blocks: CapInfo, id: String = "urn:oid:test", type: String = "Alert", sent: Instant = Instant.EPOCH, references: String? = null) =
        CapAlert(
            identifier = id, sender = "cap-pac@ec.gc.ca", sent = sent, status = "Actual", msgType = type, references = references, infoList = blocks.toList()
        )

    @Test
    fun accentsDoNotKeepANameFromMatching() {
        assertTrue(match(regina, area("Regina - Moose Jaw")).isMatched)
        assertTrue(match(reginaInFrench, area("Regina - Moose Jaw")).isMatched)
        assertFalse(match(reginaInFrench, area("Saskatoon")).isMatched)
    }

    /** What remains: ECCC has not been seen to send such an area. */
    @Test
    fun aNameInOtherLettersMatchesNoAreaWithoutAShape() {
        assertTrue(match(regina, area("Regina")).isMatched)
        assertFalse(match(reginaInRussian, area("Regina")).isMatched)
        assertFalse(match(reginaInRussian, area("City of Churchill")).isMatched)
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

    /** A wind warning around Regina and, in the same message, a more severe blizzard warning for a place that only its name tells. */
    @Test
    fun aBlockForAnotherPlaceDoesNotHideTheOneAroundThePlace() {
        val wind = CapInfo(event = "wind", severity = "Moderate", areaList = listOf(area("Regina", around)))
        val endedWind = wind.copy(urgency = "Past", responseTypes = listOf("AllClear"))
        val blizzard = CapInfo(event = "blizzard", severity = "Extreme", areaList = listOf(area("City of Churchill")))
        for (place in listOf(regina, reginaInFrench, reginaInRussian)) for (block in listOf(wind, endedWind)) {
            for (blocks in listOf(listOf(block, blizzard), listOf(blizzard, block))) {
                val result = matchBlocks(place, *blocks.toTypedArray())
                assertEquals(place.name, block, result.matchedInfo)
                assertEquals(place.name, AlertMatcher.MatchRule.POLYGON, result.rule)
            }
        }
    }

    @Test
    fun anEndedBlockForAnotherPlaceDoesNotMatch() {
        val byUrgency = CapInfo(urgency = "Past", areaList = listOf(area("City of Thompson")))
        val byResponse = CapInfo(responseTypes = listOf("AllClear"), areaList = listOf(area("City of Thompson")))
        for (ended in listOf(byUrgency, byResponse)) assertFalse(matchBlocks(reginaInRussian, ended).isMatched)
        assertTrue("By its name it still ends", matchBlocks(regina, CapInfo(urgency = "Past", areaList = listOf(area("Regina")))).isMatched)
    }

    // The whole way over two messages: what follows a warning around Regina and names only another place leaves it as it is

    private val start = Instant.parse("2098-12-24T12:00:00Z")
    private val end = start.plusSeconds(86_400)

    /** The ids that the phone holds after a warning around Regina and a second message of [type] that refers to it and has [block]. */
    private fun heldAfter(type: String, block: CapInfo, place: LocationItem): List<String> {
        val context = RuntimeEnvironment.getApplication()
        val warning = message(CapInfo(event = "snowfall warning", expires = end, areaList = listOf(area("Regina", around))), id = "urn:oid:first", sent = start)
        val second = message(
            block.copy(event = "snowfall warning", expires = end), id = "urn:oid:second", type = type, sent = start.plusSeconds(3600),
            references = "cap-pac@ec.gc.ca,urn:oid:first,2098-12-24T12:00:00-00:00"
        )
        GlobalAlertCache.writeAlertsForLocation(context, place, listOf(warning, second).mapNotNull { EcccAlertReader.read(it, place, "en") })
        return GlobalAlertCache.readAlertsForLocation(context, place).map { it.id }
    }

    private fun assertTheWarningStays(type: String, block: CapInfo) {
        for (place in listOf(regina, reginaInFrench, reginaInRussian)) assertEquals("$type, ${place.name}", listOf("urn:oid:first"), heldAfter(type, block, place))
    }

    @Test
    fun aWarningStaysAfterAnUpdateForAnotherPlace() = assertTheWarningStays("Update", CapInfo(areaList = listOf(area("City of Churchill"))))

    @Test
    fun aWarningStaysAfterACancelForAnotherPlace() = assertTheWarningStays("Cancel", CapInfo(areaList = listOf(area("City of Churchill"))))

    @Test
    fun aWarningStaysWhenItEndsSomewhereElse() =
        assertTheWarningStays("Update", CapInfo(urgency = "Past", responseTypes = listOf("AllClear"), areaList = listOf(area("City of Thompson"))))

    /** The other side: a second message whose shape holds the place does replace the first one, or end it. */
    @Test
    fun whatIsForThePlaceStillCounts() {
        val here = CapInfo(areaList = listOf(area("Regina", around)))
        for (place in listOf(regina, reginaInRussian)) {
            assertEquals(place.name, listOf("urn:oid:second"), heldAfter("Update", here, place))
            assertEquals(place.name, emptyList<String>(), heldAfter("Cancel", here, place))
            assertEquals(place.name, emptyList<String>(), heldAfter("Update", here.copy(urgency = "Past"), place))
        }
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
