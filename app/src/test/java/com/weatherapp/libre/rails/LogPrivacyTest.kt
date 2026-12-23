// Tests that no log call in the app's code, debug and release variants included, prints a coordinate, a place name, or a URL or key that carries them.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class LogPrivacyTest {

    @Test
    fun noLogCallInAppCodePrintsALocation() {
        val root = RepoRoot.find()
        val files = listOf("main", "debug", "release").flatMap { variant ->
            val sourceRoot = File(root, "app/src/$variant/java")
            val found = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.toList()
            assertTrue("No Kotlin file found under $sourceRoot", found.isNotEmpty())
            found
        }
        val violations = files.flatMap { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            LogCallScanner.scan(file.readText()).map { "$path:$it" }
        }
        if (violations.isNotEmpty()) {
            val msg = violations.joinToString("\n") +
                "\nA log line may not print a coordinate, a place name, or a URL or key that carries them: log a tab index, an alert id or a host instead."
            fail(msg)
        }
    }

    @Test
    fun callSpreadOverThreeLinesIsReportedAtTheLineOfTheCall() {
        val source = "class A {\n" +
            "    fun f(location: LocationItem) {\n" +
            "        Log.d(TAG, \"Refreshing :) \" +\n" +
            "            \"for \" +\n" +
            "            \"\${location.latitude}\")\n" +
            "    }\n" +
            "}\n"
        assertEquals(listOf("3 (latitude)"), LogCallScanner.scan(source))
    }

    @Test
    fun callPrintingOnlyAnAlertIdIsNotReported() {
        val source = "        Log.w(TAG, \"Dismissing alert \${alert.id} (top)\")\n"
        assertEquals(emptyList<String>(), LogCallScanner.scan(source))
    }

    @Test
    fun callPrintingACacheKeyIsReported() {
        val source = "        Log.w(\"WeatherRepository\", \"Failed to parse persistent cache JSON for key \$cacheKey\", e)\n"
        assertEquals(listOf("1 (\$cacheKey)"), LogCallScanner.scan(source))
    }

    @Test
    fun callPrintingAnAlertIdIsStillNotReported() {
        val source = "        Log.d(TAG, \"Dismissing top alert \${alert.id}\")\n"
        assertEquals(emptyList<String>(), LogCallScanner.scan(source))
    }

    @Test
    fun wholeLocationVariableIsReported() {
        val source = "        Log.w(TAG, \"Alert sync failed for \$loc\", result.cause)\n"
        assertEquals(listOf("1 (\$loc)"), LogCallScanner.scan(source))
    }

    @Test
    fun wholeLocationInBracesIsReported() {
        val source = "        Log.d(TAG, \"Discarding stale weather response for \${targetLocation}\")\n"
        assertEquals(listOf("1 (\${targetLocation})"), LogCallScanner.scan(source))
    }

    @Test
    fun wholeAlertVariableIsReported() {
        val source = "        Log.d(TAG, \"Dismissing \$alert\")\n"
        assertEquals(listOf("1 (\$alert)"), LogCallScanner.scan(source))
    }

    @Test
    fun nameAfterACallIsReported() {
        val source = "        Log.w(TAG, \"Sync failed for \${prefs.getTabLocation(i).name}\")\n"
        assertEquals(listOf("1 ().name)"), LogCallScanner.scan(source))
    }

    @Test
    fun simpleTemplateOfAnAlertFollowedByADotIsReported() {
        val source = "        Log.d(TAG, \"Dismissing \$alert.id\")\n"
        assertEquals(listOf("1 (\$alert)"), LogCallScanner.scan(source))
    }

    @Test
    fun listOfAlertsIsReported() {
        val source = "        Log.d(TAG, \"Showing \$alerts\")\n"
        assertEquals(listOf("1 (\$alerts)"), LogCallScanner.scan(source))
    }

    @Test
    fun listOfAlertsInBracesIsReported() {
        val source = "        Log.d(TAG, \"Cached \${cachedAlerts}\")\n"
        assertEquals(listOf("1 (\${cachedAlerts})"), LogCallScanner.scan(source))
    }

    @Test
    fun listOfLocationsIsReported() {
        val source = "        Log.d(TAG, \"Syncing \$tabLocations\")\n"
        assertEquals(listOf("1 (\$tabLocations)"), LogCallScanner.scan(source))
    }

    @Test
    fun alertCountAndAlertIdAreNotReported() {
        val source = "        Log.d(TAG, \"Showing \$alertCount alerts, first \${alert.id}\")\n"
        assertEquals(emptyList<String>(), LogCallScanner.scan(source))
    }
}

/** Finds the log calls in a Kotlin source whose arguments print a location, with the line each call starts on. */
private object LogCallScanner {

    // Log.v, d, i, w, e and wtf, also written android.util.Log.x; not a method of another class whose name ends in "Log".
    private val LOG_CALL = Regex("""(?<![\w.])(?:android\.util\.)?Log\.(?:v|d|i|w|e|wtf)\s*\(""")
    private val LOCATION_WORD = Regex("""\b(?:latitude|longitude|lat|lon|displayName|admin1)\b""")
    // ".name" right after an identifier; the identifier counts when it contains "loc" in any case (loc, targetLocation).
    private val NAME_AFTER_IDENTIFIER = Regex("""(?<!\w)([A-Za-z_]\w*)\??\.name\b""")
    // A string template of a variable named url or ending in Url: $url, ${url}, $capUrl, ${hourUrl}.
    private val URL_TEMPLATE = Regex("""\$\{?\s*(?:url|\w*Url)\b""")
    // Cache and memo keys hold coordinates: a template of a variable named key or ending in Key or Prefix ($key, ${cacheKey}, $memoPrefix).
    private val KEY_TEMPLATE = Regex("""\$\{?\s*(?:key|\w*Key|\w*Prefix)\b""")
    // A whole location or alert, or a list of them, whose data-class toString() prints coordinates.
    private const val OBJECT_NAME = """(?:loc|locations?|alerts?|\w*(?:Loc|Locations?|Alerts?))\b"""
    // Simple form: Kotlin ends the template at the name, so "$alert.id" prints the whole alert: $loc, $alert.id, $tabLocations.
    private val OBJECT_TEMPLATE = Regex("""\$$OBJECT_NAME""")
    // Brace form: member access is allowed (${alert.id}, ${alert?.id}); ${targetLocation} and ${cachedAlerts} are not.
    private val OBJECT_IN_BRACES = Regex("""\$\{\s*$OBJECT_NAME(?!\s*\??\.)(?:\s*\})?""")
    // ".name" right after a call or an index, whose receiver the scan cannot see: getTabLocation(i).name, tabs[i].name.
    private val NAME_AFTER_CALL = Regex("""[)\]]\??\.name\b""")

    /** Returns one "line (what it prints)" entry per offending call, in source order. */
    fun scan(source: String): List<String> = LOG_CALL.findAll(source).mapNotNull { call ->
        val argumentsStart = call.range.last + 1
        val close = closingIndex(source, argumentsStart, '(', ')')
        val arguments = source.substring(argumentsStart, if (close < 0) source.length else close)
        val found = LOCATION_WORD.findAll(arguments).map { it.value } +
            NAME_AFTER_IDENTIFIER.findAll(arguments).filter { it.groupValues[1].contains("loc", ignoreCase = true) }.map { it.value } +
            URL_TEMPLATE.findAll(arguments).map { it.value } +
            KEY_TEMPLATE.findAll(arguments).map { it.value } +
            OBJECT_TEMPLATE.findAll(arguments).map { it.value } +
            OBJECT_IN_BRACES.findAll(arguments).map { it.value } +
            NAME_AFTER_CALL.findAll(arguments).map { it.value }
        val what = found.distinct().toList()
        if (what.isEmpty()) null else "${lineOf(source, call.range.first)} (${what.joinToString(", ")})"
    }.toList()

    /** Index of the [close] that matches an [open] just before [start], or -1; strings, characters and comments are skipped. */
    private fun closingIndex(text: String, start: Int, open: Char, close: Char): Int {
        var depth = 1
        var i = start
        while (i < text.length) {
            val c = text[i]
            i = when {
                text.startsWith("//", i) -> text.indexOf('\n', i).let { if (it < 0) text.length else it }
                text.startsWith("/*", i) -> text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 }
                text.startsWith("\"\"\"", i) -> endOfString(text, i + 3, raw = true)
                c == '"' -> endOfString(text, i + 1, raw = false)
                c == '\'' -> endOfChar(text, i + 1)
                c == open -> { depth++; i + 1 }
                c == close -> { depth--; if (depth == 0) return i; i + 1 }
                else -> i + 1
            }
        }
        return -1
    }

    /** Index just after the string literal whose text starts at [start]; a template is skipped with all it contains. */
    private fun endOfString(text: String, start: Int, raw: Boolean): Int {
        var i = start
        while (i < text.length) {
            i = when {
                raw && text.startsWith("\"\"\"", i) -> {
                    // A raw string may end with more than three quotes: the last three close it.
                    var end = i + 3
                    while (end < text.length && text[end] == '"') end++
                    return end
                }
                !raw && text[i] == '"' -> return i + 1
                !raw && text[i] == '\\' -> i + 2
                text.startsWith("\${", i) -> closingIndex(text, i + 2, '{', '}').let { if (it < 0) text.length else it + 1 }
                else -> i + 1
            }
        }
        return text.length
    }

    /** Index just after the character literal whose text starts at [start], such as 'a', '\'' or '\n'. */
    private fun endOfChar(text: String, start: Int): Int {
        if (start >= text.length) return text.length
        val end = text.indexOf('\'', if (text[start] == '\\') start + 2 else start + 1)
        return if (end < 0) text.length else end + 1
    }

    private fun lineOf(text: String, offset: Int): Int = text.substring(0, offset).count { it == '\n' } + 1
}
