// Rail 5 test: hex colours may not come back: none in Kotlin outside theme-engine, elsewhere only what config/hex-baseline.txt lists.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class HexColorTest {

    /** Drawings whose colours are the picture itself, by file name. They are not counted. */
    private val artwork = listOf(
        Regex("ic_condition_.*") to "weather condition pictures",
        Regex("ic_moon(_.*)?\\.xml") to "moon and moon phase pictures",
        Regex("ic_launcher_.*") to "the app's launcher icon",
        Regex("ic_star\\.xml") to "the star drawing of the lunar calendar"
    )

    private val notColours = mapOf(
        "0x00FFFFFF" to "the mask that removes a colour's alpha",
        "0x57464331" to "the file format mark of ForecastCacheStore"
    )

    private val hex = "#(?:[0-9A-Fa-f]{8}|[0-9A-Fa-f]{6}|[0-9A-Fa-f]{3,4})\\b"
    private val inKotlin = Regex("\"$hex|\\b0x[0-9A-Fa-f]{8}\\b|Color\\.a?rgb\\(\\s*\\d")
    private val inXml = Regex("[\"'>]$hex")

    @Test
    fun hexColoursOnlyShrink() {
        val root = RepoRoot.find()
        val baseline = SizeBaseline.parse(File(root, "config/hex-baseline.txt").readText())
        val kotlinEntries = baseline.keys.filter { it.endsWith(".kt") }
        assertEquals("Kotlin gets no baseline", emptyList<String>(), kotlinEntries)

        val kotlin = filesUnder(File(root, "app/src/main"), "kt")
        val resources = File(root, "app/src/main/res").listFiles().orEmpty()
            .filter { it.name.startsWith("layout") || it.name.startsWith("drawable") }
            .flatMap { filesUnder(it, "xml") }
            .filterNot { file -> artwork.any { (pattern, _) -> pattern.matches(file.name) } }
        assertTrue("Only ${kotlin.size} Kotlin files scanned", kotlin.size >= 50)
        assertTrue("Only ${resources.size} resource files scanned", resources.size >= 50)

        val found = (kotlin.associateWith { kotlinColours(it.readText()) } +
            resources.associateWith { xmlColours(it.readText()) })
            .filterValues { it > 0 }
            .mapKeys { (file, _) -> file.relativeTo(root).path.replace('\\', '/') }

        val violations = SizeBaseline.compare(baseline, found)
        if (violations.isNotEmpty()) {
            fail(violations.joinToString("\n") +
                "\nUse a theme-engine token or @color; never raise a number in config/hex-baseline.txt.")
        }
    }

    @Test
    fun matcherCountsColoursInKotlin() {
        assertEquals(1, kotlinColours("Color.parseColor(\"#44FFA500\")"))
        assertEquals(2, kotlinColours("val a = 0xFF1E293B.toInt(); val b = Color.rgb(1, 2, 3)"))
        assertEquals(0, kotlinColours("(c and 0x00FFFFFF) or (0xFF shl 24); Color.red(c); \"tab #$\""))
    }

    @Test
    fun matcherCountsColoursInXml() {
        assertEquals(2, xmlColours("<a android:textColor=\"#000000\"/><color name=\"x\">#FFF</color>"))
        assertEquals(0, xmlColours("<a android:textColor=\"@color/black\" android:text=\"No. #1\"/>"))
    }

    private fun kotlinColours(text: String): Int = inKotlin.findAll(text).count { it.value !in notColours }

    private fun xmlColours(text: String): Int = inXml.findAll(text).count()

    private fun filesUnder(dir: File, extension: String): List<File> =
        dir.walkTopDown().filter { it.isFile && it.extension == extension }.sortedBy { it.path }.toList()
}
