// Fails when a screen saves the location tabs or their number without calling afterTabsChanged, so a new place would wait for its alerts (N-7).
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class TabSaveFollowUpTest {

    private val saveCall = Regex("""\bsaveTab(Location|Count)\(""")

    /** The numbers of the lines that save tabs, each with whether the rest of its block calls afterTabsChanged. */
    private fun savesByUser(text: String): Map<Int, Boolean> {
        val lines = text.lines()
        fun indentOf(line: String) = line.length - line.trimStart().length
        return lines.indices.filter { saveCall.containsMatchIn(lines[it]) }.mapNotNull { i ->
            val restOfBlock = lines.drop(i + 1).takeWhile { it.isBlank() || indentOf(it) >= indentOf(lines[i]) }
            // The first launch fills the tabs with the default places: not a user action, and no consent was given yet.
            if (restOfBlock.any { "setFirstLaunchCompleted()" in it }) null
            else (i + 1) to restOfBlock.any { it.trimStart().startsWith("afterTabsChanged(") }
        }.toMap()
    }

    @Test
    fun everyTabChangeByTheUserIsFollowedUp() {
        val sources = File(RepoRoot.find(), "app/src/main/java/com/weatherapp/libre")
        val saves = listOf("MainActivity.kt", "SettingsDialogManager.kt").associateWith { savesByUser(File(sources, it).readText()) }

        assertEquals(
            "Saves without afterTabsChanged after them",
            emptyList<String>(),
            saves.flatMap { (file, lines) -> lines.filterValues { !it }.keys.map { "$file:$it" } }
        )
        assertEquals(
            "Saves found: long press and search, tab count card",
            mapOf("MainActivity.kt" to 2, "SettingsDialogManager.kt" to 1),
            saves.mapValues { it.value.size }
        )
    }

    @Test
    fun scanTellsFollowedUpSavesFromForgottenOnes() {
        val text = """
            fun followed() {
                prefs.saveTabLocation(i, place)
                redraw()

                afterTabsChanged(context)
            }
            fun forgotten() {
                prefs.saveTabCount(3)
            }
            fun other() {
                afterTabsChanged(context)
            }
            fun commentedOut() {
                prefs.saveTabCount(3)
                // afterTabsChanged(context)
            }
            fun firstLaunch() {
                prefs.saveTabCount(3)
                prefs.setFirstLaunchCompleted()
            }
        """.trimIndent()
        assertEquals(mapOf(2 to true, 8 to false, 14 to false), savesByUser(text))
    }
}
