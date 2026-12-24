// Fails when a test opens the main screen itself: only the two harnesses give it a network that no request leaves (N-61).
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class MainScreenOpenedByHarnessTest {

    private val harnesses = setOf(
        "com/weatherapp/libre/MainScreenHarness.kt",
        "com/weatherapp/libre/settings/MainScreenSettingsTestBase.kt"
    )

    /** Opening it takes its class (a controller, a scenario, an intent) or a launch function that has it as the type. */
    private val opening = Regex("""\bMainActivity\s*(::|\.)\s*class\b|\b(launch\w*|\w*[sS]cenario\w*)\s*<\s*MainActivity\s*>""")

    @Test
    fun onlyTheHarnessesOpenTheMainScreen() {
        val tests = File(RepoRoot.find(), "app/src/test")
        val opening = tests.walk()
            .filter { it.extension == "kt" || it.extension == "java" }
            .filter { opening.containsMatchIn(it.readText()) }
            .map { it.invariantSeparatorsPath.substringAfter("app/src/test/java/") }
            .toSet()

        assertEquals("Test files that open MainActivity themselves; use a harness", emptySet<String>(), opening - harnesses)
        assertEquals("The scan finds the harnesses", harnesses, opening)
    }

    @Test
    fun scanTellsOpeningFromNaming() {
        val screen = "MainActivity"
        for (text in listOf(
            "Robolectric.buildActivity($screen::class.java)",
            "Robolectric.setupActivity(\n    $screen::class.java\n)",
            "activities.open($screen::class.java)",
            "Intent(context, $screen.class)",
            "launchActivity<$screen>()",
            "ActivityScenario.launch<$screen>(intent)"
        )) assertEquals(text, true, opening.containsMatchIn(text))
        for (text in listOf(
            "lateinit var controller: ActivityController<$screen>",
            "WeakReference<$screen>",
            "$screen.shouldInterceptBack(0, false, tab)"
        )) assertEquals(text, false, opening.containsMatchIn(text))
    }
}
