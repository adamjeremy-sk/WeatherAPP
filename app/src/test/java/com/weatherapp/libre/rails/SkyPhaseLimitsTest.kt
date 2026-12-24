// Rail test: fails when the sky of the website (website/sky.js) names the phases by other limits than the app's LightingDefinitions.
package com.weatherapp.libre.rails

import com.weatherapp.libre.solar.LightingDefinitions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

class SkyPhaseLimitsTest {

    /** Each phase of sky.js with the altitude at which it ends as the Sun rises; "day" has no end. */
    private val limitsOfTheApp = with(LightingDefinitions.DEFAULT) {
        listOf(
            "night" to astronomicalTwilightDegrees,
            "astro" to nauticalTwilightDegrees,
            "nautical" to blueHourLowerBoundDegrees,
            "blue" to blueHourUpperBoundDegrees,
            "civil" to sunriseSunsetAltitudeDegrees,
            "golden" to goldenHourUpperBoundDegrees
        )
    }

    @Test
    fun skyOfTheWebsiteUsesTheLimitsOfTheApp() {
        assertEquals(limitsOfTheApp, limitsIn(File(RepoRoot.find(), "website/sky.js").readText()))
    }

    @Test
    fun limitsAreReadAsWritten() {
        assertEquals(listOf("night" to -18.0, "civil" to -0.5), limitsIn(phaseAt("if (altitude < -0.5) return \"civil\";")))
    }

    @Test
    fun anotherFormOfPhaseAtFails() {
        assertThrows(IllegalStateException::class.java) { limitsIn(phaseAt("if (altitude <= -12) return \"astro\";")) }
        assertThrows(IllegalStateException::class.java) { limitsIn("function phase(altitude) {\n  }") }
    }

    private fun phaseAt(secondLine: String): String =
        "(function () {\n  function phaseAt(altitude) {\n    if (altitude < -18) return \"night\";\n    $secondLine\n    return \"day\";\n  }\n  var x = 7;\n})();"

    /** The phases and limits of `phaseAt`, in order. It fails when the function holds anything else, so no number is overlooked. */
    private fun limitsIn(script: String): List<Pair<String, Double>> {
        val body = checkNotNull(PHASE_AT.find(script)) { "No phaseAt in sky.js; change this test with it" }.groupValues[1]
        check(STEP.replace(body, "").trim() == "return \"day\";") { "phaseAt in sky.js has another form; change this test with it:$body" }
        return STEP.findAll(body).map { it.groupValues[2] to it.groupValues[1].toDouble() }.toList()
    }

    private companion object {
        val PHASE_AT = Regex("""function phaseAt\(altitude\) \{(.*?)\n {2}\}""", RegexOption.DOT_MATCHES_ALL)
        val STEP = Regex("""if \(altitude < (-?[\d.]+)\) return "(\w+)";""")
    }
}
