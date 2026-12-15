package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.models.CapAlert
import com.weatherapp.libre.alerts.models.CapInfo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class CapXmlParserTest {

    private val tornadoXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
          <identifier>urn:oid:2.49.0.1.124.0.2026.CAP-CP-ECCC-TEST-TORNADO-001</identifier>
          <sender>cap-pac@ec.gc.ca</sender>
          <sent>2026-09-30T12:00:00Z</sent>
          <status>Test</status>
          <msgType>Alert</msgType>
          <scope>Public</scope>
          <info>
            <language>en-CA</language>
            <category>Met</category>
            <event>Tornado Warning</event>
            <urgency>Immediate</urgency>
            <severity>Extreme</severity>
            <certainty>Observed</certainty>
            <effective>2026-09-30T12:00:00Z</effective>
            <expires>2026-09-30T16:00:00Z</expires>
            <senderName>Environment and Climate Change Canada</senderName>
            <headline>TEST — Tornado Warning in effect for target region</headline>
            <description>TEST — ECCC meteorologists are tracking a severe thunderstorm producing a tornado.</description>
            <instruction>TEST — Take cover immediately if threatening weather approaches.</instruction>
            <web>https://weather.gc.ca/warnings/</web>
            <area>
              <areaDesc>Test Region</areaDesc>
              <circle>45.4215,-75.6972 50.0</circle>
              <geocode>
                <valueName>CLC</valueName>
                <value>054321</value>
              </geocode>
            </area>
          </info>
          <info>
            <language>fr-CA</language>
            <category>Met</category>
            <event>Alerte de tornade</event>
            <urgency>Immediate</urgency>
            <severity>Extreme</severity>
            <certainty>Observed</certainty>
            <effective>2026-09-30T12:00:00Z</effective>
            <expires>2026-09-30T16:00:00Z</expires>
            <senderName>Environnement et Changement climatique Canada</senderName>
            <headline>TEST — Alerte de tornade en vigueur</headline>
            <description>TEST — Les météorologues d'ECCC surveillent une tornade.</description>
            <instruction>TEST — Mettez-vous immédiatement à l'abri.</instruction>
            <web>https://meteo.gc.ca/warnings/</web>
            <area>
              <areaDesc>Région d'essai</areaDesc>
              <circle>45.4215,-75.6972 50.0</circle>
            </area>
          </info>
        </alert>
    """.trimIndent()

    @Test
    fun testParseTornadoWarningEnglishLocale() {
        val alert = CapXmlParser.parse(tornadoXml, targetLocale = "en-CA")
        assertNotNull(alert)
        assertEquals("urn:oid:2.49.0.1.124.0.2026.CAP-CP-ECCC-TEST-TORNADO-001", alert!!.identifier)
        assertEquals("cap-pac@ec.gc.ca", alert.sender)
        assertEquals("Test", alert.status)
        assertEquals("Alert", alert.msgType)
        assertEquals(1, alert.infoList.size)

        val info = alert.infoList.first()
        assertEquals("en-CA", info.language)
        assertEquals("Tornado Warning", info.event)
        assertEquals("Extreme", info.severity)
        assertEquals("Immediate", info.urgency)
        assertEquals("Observed", info.certainty)
        assertEquals("TEST — Tornado Warning in effect for target region", info.headline)
        assertEquals(1, info.areaList.size)

        val area = info.areaList.first()
        assertEquals("Test Region", area.areaDesc)
        assertEquals(1, area.circles.size)
        assertEquals(45.4215, area.circles.first().centerLat, 0.0001)
        assertEquals(-75.6972, area.circles.first().centerLon, 0.0001)
        assertEquals(50.0, area.circles.first().radiusKm, 0.01)
    }

    @Test
    fun testParseTornadoWarningFrenchLocale() {
        val alert = CapXmlParser.parse(tornadoXml, targetLocale = "fr-CA")
        assertNotNull(alert)
        assertEquals(1, alert!!.infoList.size)

        val info = alert.infoList.first()
        assertEquals("fr-CA", info.language)
        assertEquals("Alerte de tornade", info.event)
        assertEquals("TEST — Alerte de tornade en vigueur", info.headline)
    }

    @Test
    fun testParseUpdateAndExtractReferences() {
        val updateXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
              <identifier>urn:oid:2.49.0.1.124.0.2026.CAP-CP-ECCC-TEST-TORNADO-001-UPDATE</identifier>
              <sender>cap-pac@ec.gc.ca</sender>
              <sent>2026-09-30T12:45:00Z</sent>
              <status>Test</status>
              <msgType>Update</msgType>
              <scope>Public</scope>
              <references>cap-pac@ec.gc.ca,urn:oid:2.49.0.1.124.0.2026.CAP-CP-ECCC-TEST-TORNADO-001,2026-09-30T12:00:00Z</references>
              <info>
                <language>en-CA</language>
                <category>Met</category>
                <event>Tornado Warning</event>
                <urgency>Immediate</urgency>
                <severity>Extreme</severity>
                <certainty>Observed</certainty>
                <headline>TEST — UPDATED Tornado Warning</headline>
              </info>
            </alert>
        """.trimIndent()

        val alert = CapXmlParser.parse(updateXml, targetLocale = "en-CA")
        assertNotNull(alert)
        assertEquals("Update", alert!!.msgType)
        val refs = alert.getReferencedIdentifiers()
        assertEquals(1, refs.size)
        assertEquals("urn:oid:2.49.0.1.124.0.2026.CAP-CP-ECCC-TEST-TORNADO-001", refs.first())
    }

    @Test
    fun testParseInvalidXmlReturnsNull() {
        val invalidXml = "<alert><identifier>test</identifier><invalid>"
        val alert = CapXmlParser.parse(invalidXml)
        assertNull(alert)
    }

    // --- responseType and isEnded ---

    /** The English block of [tornadoXml] with [responseTypes] added and its urgency replaced. */
    private fun tornadoInfo(responseTypes: String, urgency: String = "Immediate"): CapInfo {
        val xml = tornadoXml
            .replace("<event>Tornado Warning</event>", "<event>Tornado Warning</event>$responseTypes")
            .replace("<urgency>Immediate</urgency>", "<urgency>$urgency</urgency>")
        return CapXmlParser.parse(xml)!!.infoList.single()
    }

    @Test
    fun responseTypesAreReadWhetherThereIsNoneOneOrSeveral() {
        assertEquals(emptyList<String>(), tornadoInfo("").responseTypes)
        assertEquals(listOf("Shelter"), tornadoInfo("<responseType>Shelter</responseType>").responseTypes)
        assertEquals(
            listOf("Shelter", "Monitor"),
            tornadoInfo("<responseType>Shelter</responseType><responseType>Monitor</responseType>").responseTypes
        )
    }

    @Test
    fun blockIsEndedByAllClearOrByUrgencyPast() {
        assertTrue(tornadoInfo("<responseType>AllClear</responseType>").isEnded)
        assertTrue(tornadoInfo("<responseType>Monitor</responseType><responseType>allclear</responseType>").isEnded)
        assertTrue(tornadoInfo("", urgency = "Past").isEnded)
        assertTrue(tornadoInfo("<responseType>Monitor</responseType>", urgency = "PAST").isEnded)
    }

    @Test
    fun blockWithNeitherMarkIsNotEnded() {
        assertFalse(tornadoInfo("").isEnded)
        assertFalse(tornadoInfo("<responseType>Monitor</responseType>", urgency = "Future").isEnded)
    }
}

/**
 * Real files cut off in transit, at the places where each loop of the parser reads on.
 * Runs on Robolectric so that they go through Android's own XML parser, as on a phone: at the end of a
 * cut-off file it repeats END_DOCUMENT, where the parser of the plain JVM tests throws.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CapXmlParserCutOffTest {

    private val mixedXml: String by lazy {
        javaClass.getResourceAsStream("/eccc/T_WWCN12_C_CWWG_202612062011_3168462660.cap")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    /** A parser that spins cannot be stopped, so it runs in a thread that may be left behind. */
    private fun assertReturnsNullPromptly(cutOffXml: String) {
        val result = AtomicReference<Result<CapAlert?>>()
        val parsing = thread(isDaemon = true) { result.set(runCatching { CapXmlParser.parse(cutOffXml) }) }
        parsing.join(5_000)

        assertFalse("Still parsing after 5 s in ${parsing.stackTrace.take(4)}", parsing.isAlive)
        assertNull(result.get().getOrThrow())
    }

    @Test
    fun wholeRealFileIsRead() {
        assertEquals(2, CapXmlParser.parse(mixedXml)!!.infoList.size)
    }

    @Test
    fun invalidXmlOfCapXmlParserTestReturnsNullOnAndroidToo() =
        assertReturnsNullPromptly("<alert><identifier>test</identifier><invalid>")

    @Test
    fun fileCutOffInsideAnEventCodeReturnsNull() =
        assertReturnsNullPromptly(mixedXml.substringBefore("</eventCode>"))

    @Test
    fun fileCutOffInsideAGeocodeReturnsNull() =
        assertReturnsNullPromptly(mixedXml.substringBefore("</geocode>"))

    @Test
    fun fileCutOffInsideAnAreaReturnsNull() =
        assertReturnsNullPromptly(mixedXml.substringBefore("</area>"))

    // No block of the real files has two areas; the cut right after one is where a second would follow.
    @Test
    fun fileCutOffAfterAnAreaReturnsNull() =
        assertReturnsNullPromptly(mixedXml.substringBefore("</area>") + "</area>")

    @Test
    fun fileCutOffBetweenTwoInfoBlocksReturnsNull() =
        assertReturnsNullPromptly(mixedXml.substringBefore("</info>") + "</info>")

    @Test
    fun fileCutOffJustBeforeTheAlertEndTagReturnsNull() =
        assertReturnsNullPromptly(mixedXml.substringBeforeLast("</alert>"))
}
