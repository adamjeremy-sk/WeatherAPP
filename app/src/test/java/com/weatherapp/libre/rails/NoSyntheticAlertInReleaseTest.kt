// Rail test: fails when a release build could hold a made-up alert: an isTest = true, a fixture folder or the test harness.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NoSyntheticAlertInReleaseTest {

    @Test
    fun releaseSourcesHoldNoSyntheticAlert() {
        val root = RepoRoot.find()
        val entries = releaseSources.flatMap { File(root, it).walkTopDown().toList() }
        assertTrue("Only ${entries.size} entries scanned", entries.size >= 50)

        val violations = entries.flatMap { entry ->
            val path = entry.relativeTo(root).invariantSeparatorsPath
            when {
                entry.isDirectory -> if (isFixtureFolder(entry.name)) listOf("$path: fixture folder") else emptyList()
                else -> hits(entry.readText()).map { "$path:$it" }
            }
        }.sorted()

        assertEquals("Made-up alerts belong in app/src/debug or app/src/test", "", violations.joinToString("\n"))
    }

    @Test
    fun matcherFindsATestFlagAndTheHarness() {
        val text = "val a = 1\n  isTest = true,\nisTest=true\nimport x.alerts.GlobalAlertTestHarness"
        assertEquals(listOf("2 (isTest = true)", "3 (isTest = true)", "4 (GlobalAlertTestHarness)"), hits(text))
    }

    @Test
    fun matcherIgnoresTheTypedFlag() {
        assertEquals(emptyList<String>(), hits("val isTest: Boolean = false,\nisTest = false\nisTest = alert.isTest\nif (isTest == true)"))
    }

    @Test
    fun matcherKnowsAFixtureFolder() {
        assertTrue(isFixtureFolder("cap_fixtures") && isFixtureFolder("meteoalarm_fixtures") && isFixtureFolder("Fixtures"))
        assertEquals(false, isFixtureFolder("pages"))
    }

    private val releaseSources = listOf("app/src/main", "app/src/release")

    private val testFlag = Regex("""\bisTest\s*=\s*true\b""")

    private fun isFixtureFolder(name: String): Boolean = name.contains("fixture", ignoreCase = true)

    private fun hits(text: String): List<String> = text.lines().flatMapIndexed { i, line ->
        listOfNotNull(
            "${i + 1} (isTest = true)".takeIf { testFlag.containsMatchIn(line) },
            "${i + 1} (GlobalAlertTestHarness)".takeIf { "GlobalAlertTestHarness" in line }
        )
    }
}
