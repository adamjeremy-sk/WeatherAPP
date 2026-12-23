// Tests which block of an ECCC message counts at a place and which one gives the texts, with one recorded file changed in one point at a time (R5.1).
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.EcccAlertReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EcccAlertReaderTest {

    // One message: York, in effect, and Churchill, ended; each in English and in French.
    private val recorded = javaClass.getResourceAsStream("/eccc/T_WWCN12_C_CWWG_202612062011_3168462660.cap")!!
        .bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun manitoba(name: String, latitude: Double, longitude: Double) = LocationItem(
        name = name, admin1 = "Manitoba", country = "Canada", countryCode = "CA", latitude = latitude, longitude = longitude
    )

    private val york = manitoba("York", 56.905, -90.82)
    private val churchill = manitoba("Churchill", 57.848, -94.074)

    private val infoBlock = Regex("\\s*<info>.*?</info>", RegexOption.DOT_MATCHES_ALL)
    private val areaElement = Regex("<area>.*</area>", RegexOption.DOT_MATCHES_ALL)

    private fun isAbout(area: String, language: String, block: String) =
        "<language>$language</language>" in block && "<areaDesc>$area</areaDesc>" in block

    private fun block(area: String, language: String): String = infoBlock.findAll(recorded).map { it.value }.single { isAbout(area, language, it) }

    /** The recorded message with the block about [area] in [language] put through [change]. */
    private fun with(area: String, language: String, change: (String) -> String): String {
        val old = block(area, language)
        return recorded.replace(old, change(old).also { assertNotEquals("Nothing was changed", old, it) })
    }

    private fun read(xml: String, place: LocationItem, language: String): UnifiedAlert? =
        EcccAlertReader.read(CapXmlParser.parse(xml)!!, place, language)

    private val yorkInEnglish = "yellow warning - blizzard - in effect"
    private val yorkInFrench = "avertissement jaune - blizzard - en vigueur"

    @Test
    fun theRecordedFileIsReadInBothLanguages() {
        assertEquals(yorkInEnglish, read(recorded, york, "en")?.headline)
        assertEquals(yorkInFrench, read(recorded, york, "fr")?.headline)
    }

    // --- a part of the message that is missing in one language ---

    @Test
    fun aWarningThatOnlyTheFrenchPartHasIsFoundInBothLanguages() {
        val xml = with("York", "en-CA") { "" }

        for (language in listOf("en", "fr")) {
            val alert = read(xml, york, language)
            assertEquals("On a phone in $language", Triple(yorkInFrench, AlertSeverity.YELLOW, "Update"), alert?.let { Triple(it.headline, it.severity, it.msgType) })
            assertEquals("The other part, in $language", "Cancel", read(xml, churchill, language)?.msgType)
        }
    }

    @Test
    fun anEndingThatOnlyTheFrenchPartHasCountsInBothLanguages() {
        val xml = with("Churchill", "en-CA") { "" }

        for (language in listOf("en", "fr")) assertEquals("On a phone in $language", "Cancel", read(xml, churchill, language)?.msgType)
        assertEquals("York keeps its English text", yorkInEnglish, read(xml, york, "en")?.headline)
    }

    @Test
    fun aFrenchPartAboutAreasThatTheEnglishOneHasIsNotReadTwice() {
        // More severe in French only: the English part decides, whatever the language.
        val xml = with("York", "fr-CA") { it.replace("<severity>Moderate<", "<severity>Extreme<") }

        for (language in listOf("en", "fr")) assertEquals("On a phone in $language", AlertSeverity.YELLOW, read(xml, york, language)?.severity)
    }

    // --- what makes a French part the translation; each test changes one thing only ---

    private fun assertNotTakenForTheTranslation(xml: String) = assertEquals(yorkInEnglish, read(xml, york, "fr")?.headline)

    @Test
    fun aFrenchPartWithOtherAreaCodesIsNotTheTranslation() {
        val churchillsArea = areaElement.find(block("Churchill", "fr-CA"))!!.value
        assertNotTakenForTheTranslation(with("York", "fr-CA") { it.replace(areaElement, Regex.escapeReplacement(churchillsArea)) })
    }

    @Test
    fun aFrenchPartOfAnotherSeverityIsNotTheTranslation() =
        assertNotTakenForTheTranslation(with("York", "fr-CA") { it.replace("<severity>Moderate<", "<severity>Severe<") })

    @Test
    fun aFrenchPartWithAnotherExpiryIsNotTheTranslation() =
        assertNotTakenForTheTranslation(with("York", "fr-CA") { it.replace("<expires>2026-12-07T07:", "<expires>2026-12-07T09:") })

    @Test
    fun aFrenchPartThatHasEndedIsNotTheTranslationOfOneInEffect() =
        assertNotTakenForTheTranslation(with("York", "fr-CA") { it.replace("<urgency>Future<", "<urgency>Past<") })

    @Test
    fun aPlaceOutsideEveryAreaFindsNothing() = assertNull(read(recorded, manitoba("Winnipeg", 49.8951, -97.1384), "fr"))
}
