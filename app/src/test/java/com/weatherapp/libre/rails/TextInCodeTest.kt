// Tests that no text for the user is written in Kotlin code or in a layout instead of the string files; what looks like one and is none is counted in config/text-baseline.txt.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class TextInCodeTest {

    private val baselinePath = "config/text-baseline.txt"
    private val root = RepoRoot.find()

    private fun filesUnder(dir: String, extension: String): List<File> =
        File(root, dir).walkTopDown().filter { it.isFile && it.extension == extension }.sortedBy { it.path }.toList()

    private fun pathOf(file: File) = file.relativeTo(root).invariantSeparatorsPath

    /** The protected folders have only names and keys, and the debug build's own menu is not translated. */
    @Test
    fun textsInKotlinOnlyShrink() {
        val sources = (filesUnder("app/src/main/java", "kt") + filesUnder("app/src/release", "kt") + filesUnder("theme-engine/src/main", "kt"))
            .filterNot { "/lunar/" in pathOf(it) || "/solar/" in pathOf(it) }
        assertTrue("Only ${sources.size} Kotlin files scanned", sources.size >= 100)
        val found = sources.associate { pathOf(it) to TextScanner.textsIn(it.readText()) }.filterValues { it.isNotEmpty() }
        val baseline = SizeBaseline.parse(File(root, baselinePath).readText())
        val violations = SizeBaseline.compare(baseline, found.mapValues { it.value.size })
        if (violations.isNotEmpty()) {
            val grown = found.filter { (path, texts) -> texts.size > (baseline[path] ?: 0) }
                .flatMap { (path, texts) -> texts.map { "$path:$it" } }
            fail((violations + grown).joinToString("\n") +
                "\nA text for the user belongs in res/values/strings.xml. Only for a name or code that no user sees may the number in $baselinePath" +
                " be set to the new count, by hand and with the reason in the report.")
        }
    }

    @Test
    fun noTextIsWrittenInALayoutOrTheManifest() {
        val files = filesUnder("app/src/main/res", "xml").filterNot { it.parentFile.name.startsWith("values") } + File(root, "app/src/main/AndroidManifest.xml")
        assertTrue("Only ${files.size} files scanned", files.size >= 60)
        assertEquals(emptyList<String>(), files.flatMap { file -> TextScanner.textsInXml(file.readText()).map { "${pathOf(file)}: $it" } })
    }

    // What the scan finds

    private fun assertFound(isText: Boolean, vararg sources: String) {
        for (source in sources) assertEquals(source, isText, TextScanner.textsIn(source).isNotEmpty())
    }

    @Test
    fun wordsAndUnitsAreFound() {
        assertFound(
            true,
            "tv.text = \"Loading\"", "tv.text = \"no data\"", "\"Trace\"", "\"\${h}h \${m}m\"", "\"\$kmh km/h\"", "String.format(l, \"%.1f mm\", mm)",
            "\"%02dm\"", "\"Lat: \$lat\"", "\"Élevé\"", "\"\"\"Two\nwords\"\"\"", "\"\${if (a) \"Good\" else b}\"", "\"Москва\"", "\"45% Cloud Cover\"",
            "\"\$name in effect\"", "showError(\"Search failed today\")", "checkBox(\"Show it\")", "requireAnswer(\"Which place\")", "logError(\"Not found here\")",
            "showException(\"Search failed today\")", "view.check(\"Show it\")", "dialog.error(\"Not found here\")", "MyLog.show(\"Not found here\")"
        )
    }

    @Test
    fun keysSignsAndMessagesForTheLogAreNot() {
        assertFound(
            false,
            "\"tab_\${i}_name\"", "\"\$a • \$b\"", "\"——\"", "\"\$az° (\$letters)\"", "\"https://example.org/a?b=c d\"", "\"yyyy-MM-dd\"", "\"widget_theme\"",
            "Log.w(TAG, \"The file could not be read (\${e.javaClass.simpleName})\")", "throw IOException(\"HTTP Error: \$code\")",
            "// \"Good\"", "Color.parseColor(\"#FF0000\")", "@Suppress(\"UNCHECKED_CAST\")", "\"&latitude=\$latitude\"", "\"%.4f_%.4f\"", "\"🚨 \$event\"", "'x'",
            "error(\"Not found here\")", "check(isThere, \"Not found here\")", "requireNotNull(place, \"No place here\")", "throw AssertionError(\"Not found here\")",
            "throw java.io.IOException(\"Not found here\")", "@SerializedName(\"countryCode\")", "private const val TAG = \"AlertSyncWorker\"", "\"GEM\""
        )
    }

    @Test
    fun aTextIsReportedAtItsLine() {
        assertEquals(listOf("2 \"Good\"", "4 \"no data\""), TextScanner.textsIn("val a = 1\nval b = \"Good\"\n\nval c = \"no data\"\n"))
    }

    @Test
    fun textsInALayoutAreFound() {
        fun view(attribute: String) = TextScanner.textsInXml("""<a xmlns:android="x" xmlns:app="y" xmlns:tools="z"><TextView $attribute /></a>""").size
        for (text in listOf("android:text=\"Now\"", "android:hint=\"a city\"", "app:title=\"A\"", "android:contentDescription=\"Back\"", "android:label=\"App\"")) {
            assertEquals(text, 1, view(text))
        }
        for (none in listOf("android:text=\"@string/a\"", "tools:text=\"Now\"", "android:text=\"💧 \"", "android:text=\"——\"", "android:tag=\"now\"")) assertEquals(none, 0, view(none))
    }
}

/** Finds literals that a user could read. */
private object TextScanner {

    /** Calls whose texts only a developer reads, and notes to the compiler; what stands in their brackets is left out. */
    private val NOT_SHOWN = Regex(
        """((?<!\w)Log\.(v|d|i|w|e|wtf)|\b[A-Z]\w*Exception|@\w+|(?<![\w.])(error|check|checkNotNull|require|requireNotNull|Regex|Error|AssertionError))\s*\($"""
    )

    /** A capital letter followed by small ones, or two words, in any alphabet. */
    private val WORDS = Regex("""(?<![\p{L}\d_./])\p{Lu}\p{Ll}{2,}+(?![\p{Lu}\d_./])|(?<![\p{L}\d_&=/])\p{L}{2,}:? \p{L}{2,}""")

    /** Letters right behind a number: a unit. The mark stands for a number or another text that is put in. */
    private val UNIT = Regex("""$MARK ?(h|m|s|d|km|mi|mm|cm|in|ft|hPa|km/h|mph|m/s|kB|MB|B|bytes|days|min)(?![\p{L}\d_=])""")

    private const val MARK = '\u0001'
    private val FORMAT = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[dfs]""")
    private val ADDRESS = Regex("""^\w+://""")
    private val CLASS_NAME = Regex("""^(\p{Lu}\p{Ll}+\d*){2,}$""")
    private val SHOWN_IN_XML = setOf("text", "hint", "title", "subtitle", "contentDescription", "label", "description", "summary", "helperText", "prefixText", "suffixText", "stateDescription", "tooltipText")

    /** Line and text of each literal. A text inside the template of another is a literal of its own. */
    fun textsIn(source: String): List<String> {
        val found = mutableListOf<Pair<Int, String>>()
        readCode(source, 0, inTemplate = false, isShown = true, found)
        return found.sortedBy { it.first }.map { (at, text) -> "${source.substring(0, at).count { it == '\n' } + 1} \"${text.replace(MARK, '%')}\"" }
    }

    fun textsInXml(xml: String): List<String> = Regex("""([\w:]+)="([^"]*)"""").findAll(xml)
        .filter { it.groupValues[1].substringAfter(':') in SHOWN_IN_XML && !it.groupValues[1].startsWith("tools:") }
        .filter { (it.groupValues[2].firstOrNull() ?: '@') !in "@?" && it.groupValues[2].any(Char::isLetter) }
        .map { it.value }.toList()

    private fun looksLikeAText(literal: String): Boolean {
        if (ADDRESS.containsMatchIn(literal) || CLASS_NAME.matches(literal)) return false
        val text = FORMAT.replace(literal, "$MARK")
        return WORDS.containsMatchIn(text) || UNIT.containsMatchIn(text)
    }

    /** Reads code from [start]; in a template, returns the index of the brace that closes it. */
    private fun readCode(source: String, start: Int, inTemplate: Boolean, isShown: Boolean, found: MutableList<Pair<Int, String>>): Int {
        val brackets = ArrayDeque<Boolean>() // for each open one, whether what is in it can be shown
        var braces = 0
        var i = start
        while (i < source.length) {
            val isShownHere = brackets.lastOrNull() ?: isShown
            i = when {
                source.startsWith("//", i) -> source.indexOf('\n', i).let { if (it < 0) source.length else it }
                source.startsWith("/*", i) -> source.indexOf("*/", i).let { if (it < 0) source.length else it + 2 }
                source.startsWith("\"\"\"", i) -> readString(source, i, raw = true, isShownHere, found)
                source[i] == '"' -> readString(source, i, raw = false, isShownHere, found)
                source[i] == '\'' -> source.indexOf('\'', if (source[i + 1] == '\\') i + 3 else i + 2) + 1
                source[i] == '(' -> {
                    val before = source.substring(maxOf(0, i - 60), i + 1).substringAfterLast('\n')
                    brackets.addLast(isShownHere && !NOT_SHOWN.containsMatchIn(before))
                    i + 1
                }
                source[i] == ')' -> { brackets.removeLastOrNull(); i + 1 }
                source[i] == '{' -> { braces++; i + 1 }
                source[i] == '}' -> { if (inTemplate && braces == 0) return i; braces--; i + 1 }
                else -> i + 1
            }
        }
        return source.length
    }

    /** Reads the string that begins at [start], and returns the index after it. */
    private fun readString(source: String, start: Int, raw: Boolean, isShown: Boolean, found: MutableList<Pair<Int, String>>): Int {
        val quote = if (raw) "\"\"\"" else "\""
        val text = StringBuilder()
        var i = start + quote.length
        while (i < source.length && !source.startsWith(quote, i)) {
            when {
                !raw && source[i] == '\\' -> { text.append(' '); i += if (source[i + 1] == 'u') 6 else 2 }
                source.startsWith("\${", i) -> { text.append(MARK); i = readCode(source, i + 2, inTemplate = true, isShown, found) + 1 }
                source[i] == '$' && source.getOrNull(i + 1)?.let { it.isLetter() || it == '_' } == true -> {
                    text.append(MARK)
                    i++
                    while (i < source.length && (source[i].isLetterOrDigit() || source[i] == '_')) i++
                }
                else -> text.append(source[i++])
            }
        }
        if (isShown && looksLikeAText(text.toString())) found += start to text.toString()
        return i + quote.length
    }
}
