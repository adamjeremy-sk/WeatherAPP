// Rail test: fails when main code or resources say how a time of day looks, outside TimeOfDay.kt and the protected solar/.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A time of day that is written past TimeOfDay.kt does not follow the phone's 12/24-hour setting. */
class OneTimePatternTest {

    @Test
    fun onlyTimeOfDaySaysHowATimeLooks() {
        val root = RepoRoot.find()
        val files = File(root, "app/src").listFiles()!!
            .filter { it.name != "test" && it.name != "androidTest" }
            .flatMap { set -> set.walkTopDown().filter { it.extension in setOf("kt", "java", "xml") }.toList() }
        assertTrue("Only ${files.size} files scanned", files.size >= 100)
        val hits = files
            .map { it.relativeTo(root).invariantSeparatorsPath to it }
            .filterNot { (path, _) -> path == ONE_PLACE || path.startsWith(SOLAR) }
            .flatMap { (path, file) -> hitLines(file.readText()).map { "$path:$it" } }
        assertEquals("Use timeOfDay() or timeFormatter() of TimeOfDay.kt", emptyList<String>(), hits)
        assertTrue("The one place has moved", hitLines(File(root, ONE_PLACE).readText()).isNotEmpty())
    }

    @Test
    fun matcherFindsEveryWayToWriteAnHour() {
        val text = listOf(
            "ofPattern(\"HH:mm\")", "\"h:mm a\"", "<string name=\"x\">EEE d MMM • H:mm z</string>", "\"hh:mm\"", "\"kk:mm\"",
            "DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)", "android.text.format.DateFormat.getTimeFormat(context)"
        )
        assertEquals((1..text.size).toList(), hitLines(text.joinToString("\n")))
    }

    @Test
    fun matcherIgnoresDatesAndRatios() {
        assertEquals(emptyList<Int>(), hitLines("ofPattern(\"EEE, MMM d\")\napp:layout_constraintDimensionRatio=\"h,1:1\"\n\"mm\""))
    }

    private fun hitLines(text: String): List<Int> =
        text.lines().mapIndexedNotNull { i, line -> if (TIME_PATTERN.containsMatchIn(line)) i + 1 else null }

    private companion object {
        const val ONE_PLACE = "app/src/main/java/com/weatherapp/libre/TimeOfDay.kt"
        const val SOLAR = "app/src/main/java/com/weatherapp/libre/solar/"
        val TIME_PATTERN = Regex("""(?<![A-Za-z])[HhKk]{1,2}:mm|ofLocalized(Date)?Time|getTimeFormat""")
    }
}
