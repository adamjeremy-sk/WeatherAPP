// Tests that the string files of all languages have the same texts with the same arguments, and that each text is written so that Android shows it as meant.
package com.weatherapp.libre.rails

import android.icu.text.PluralRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** With Robolectric for the plural rules of Unicode (CLDR), which Android has and Java has not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StringFilesTest {

    private val files = StringFile.all()
    private val english = files.first()
    private val others = files.drop(1)

    private fun assertNone(what: String, faults: List<String>) = assertEquals(what + "\n" + faults.joinToString("\n"), 0, faults.size)

    @Test
    fun thereAreStringFilesToTest() {
        assertEquals("values", english.folder)
        assertTrue("Only ${files.map { it.folder }}", files.size >= 2)
        assertTrue("Only ${english.texts.size} texts read", english.texts.size >= 400)
    }

    @Test
    fun everyLanguageHasTheSameNamesOnceEach() {
        assertNone("A text is missing, one too many, or twice in the file:", files.flatMap { nameFaults(english, it) })
    }

    @Test
    fun everyTextHasTheArgumentsOfTheEnglishOne() {
        assertNone("Other arguments than in English:", files.flatMap { argumentFaults(english, it) })
    }

    @Test
    fun everyPluralHasTheFormsOfItsLanguage() {
        assertNone("Other forms than the language has (the rules of Unicode CLDR):", files.flatMap(::pluralFaults))
    }

    @Test
    fun noTextIsEmptyOrWrittenWrong() {
        assertNone("Not written as Android needs it:", files.flatMap { file -> file.texts.flatMap { text -> writingFaults(text).map { "${file.folder} $text: $it" } } })
    }

    @Test
    fun everyTextHasTheLineBreaksOfTheEnglishOne() {
        assertNone("Other line breaks than in English:", others.flatMap { lineBreakFaults(english, it) })
    }

    @Test
    fun everyDatePatternGivesADate() {
        assertTrue("No date pattern found", english.texts.any(::isDatePattern))
        assertNone("Date patterns that do not work:", files.flatMap { file ->
            file.texts.filter(::isDatePattern).mapNotNull { text -> datePatternFault(text, file.locale)?.let { "${file.folder} $text: $it" } }
        })
    }

    // The checks

    private fun nameFaults(english: StringFile, file: StringFile): List<String> {
        val twice = file.names.groupBy { it }.filterValues { it.size > 1 }.keys.map { "${file.folder} $it is there twice" }
        val places = english.texts.filter { it.form?.toIntOrNull() != null }.map { "$it" }.toSet()
        val placesHere = file.texts.filter { it.form?.toIntOrNull() != null }.map { "$it" }.toSet()
        return twice + (english.names - file.names.toSet()).map { "${file.folder} lacks $it" } +
            (file.names - english.names.toSet()).map { "${file.folder} has $it, which English has not" } +
            (places - placesHere).map { "${file.folder} lacks the item $it" } + (placesHere - places).map { "${file.folder} has the item $it, which English has not" }
    }

    private fun argumentsOf(raw: String): Set<String> =
        SPECIFIER.findAll(raw).filter { it.groupValues[3] != "%" }.map { it.groupValues[1] + it.groupValues[3] }.toSet()

    private fun argumentFaults(english: StringFile, file: StringFile): List<String> {
        val wanted = english.texts.groupBy({ it.name }, { argumentsOf(it.raw) }).mapValues { (_, all) -> all.flatten().toSet() }
        return file.texts.mapNotNull { text ->
            val expected = wanted[text.name] ?: return@mapNotNull null
            val found = argumentsOf(text.raw)
            val withoutSigns = SPECIFIER.replace(text.raw, "")
            when {
                found != expected -> "${file.folder} $text has $found, English $expected"
                expected.isNotEmpty() && '%' in withoutSigns -> "${file.folder} $text has a single %, which has to be %% beside arguments"
                expected.isEmpty() && "%%" in text.raw -> "${file.folder} $text has %% without arguments, and would show both signs"
                else -> null
            }
        }
    }

    private fun pluralFaults(file: StringFile): List<String> {
        val wanted = PluralRules.forLocale(file.locale).keywords.toSet()
        return file.plurals.filter { (_, forms) -> forms.toSet() != wanted || forms.size != wanted.size }
            .map { (name, forms) -> "${file.folder} $name has $forms, the language $wanted" }
    }

    private fun writingFaults(text: WrittenText): List<String> {
        val raw = text.raw
        // Between quotes Android takes everything as it stands, but no text here needs that.
        val afterEscapes = raw.replace(ESCAPE, "")
        return listOfNotNull(
            "it is empty".takeIf { raw.isBlank() },
            "an apostrophe or a quotation mark needs a \\ before it".takeIf { afterEscapes.any { it == '\'' || it == '"' } },
            "a \\ that is no part of \\n, \\', \\\", \\@, \\? or \\\\".takeIf { '\\' in afterEscapes },
            "a line break in the file is a space on the screen; write \\n".takeIf { '\n' in raw },
            "it begins or ends with a space, which Android cuts off".takeIf { raw != raw.trim() },
            "an @ or ? at the beginning needs a \\ before it".takeIf { raw.startsWith("@") || raw.startsWith("?") },
            "an entity that was escaped twice".takeIf { ENTITY in raw }
        )
    }

    private fun lineBreakFaults(english: StringFile, file: StringFile): List<String> {
        fun breaks(text: WrittenText) = text.raw.windowed(2).count { it == "\\n" }
        val wanted = english.texts.associate { it.name to breaks(it) }
        return file.texts.filter { it.name in wanted && breaks(it) != wanted[it.name] }.map { "${file.folder} $it has ${breaks(it)}, English ${wanted[it.name]}" }
    }

    private fun isDatePattern(text: WrittenText): Boolean = text.name.startsWith("date_pattern_")

    private fun datePatternFault(text: WrittenText, locale: Locale): String? {
        val pattern = text.raw.replace("\\'", "'")
        val formatter = try {
            DateTimeFormatter.ofPattern(pattern, locale)
        } catch (e: IllegalArgumentException) {
            return "no pattern: ${e.message}"
        }
        fun shown(year: Int, month: Int, day: Int) = formatter.format(LocalDate.of(year, month, day))
        val letters = pattern.replace(QUOTED, "").filter { it in 'a'..'z' || it in 'A'..'Z' }.toSet()
        val hasYear = "2026" in shown(2026, 3, 9)
        val isMonthAlone = text.name == "date_pattern_month_year"
        return when {
            isMonthAlone && letters != setOf('L', 'y') -> "a month alone is LLLL, with yyyy; words between \\' and \\'"
            !isMonthAlone && (letters - "EMdy".toSet()).isNotEmpty() -> "only E, M (beside a day not L), d and y; words between \\' and \\'"
            !isMonthAlone && shown(2026, 3, 9) == shown(2026, 3, 16) -> "it lacks the day"
            shown(2026, 3, 9) == shown(2026, 11, 9) -> "it lacks the month"
            hasYear != text.name.endsWith("_year") -> if (hasYear) "it has a year" else "it lacks the year"
            else -> null
        }
    }

    // The checks find what they are for

    private fun file(folder: String, vararg entries: String) = StringFile.read(folder, "<resources>${entries.joinToString("")}</resources>")

    private fun string(text: String, name: String = "a") = """<string name="$name">$text</string>"""

    private fun plural(vararg forms: Pair<String, String>) =
        """<plurals name="p">${forms.joinToString("") { (quantity, text) -> """<item quantity="$quantity">$text</item>""" }}</plurals>"""

    @Test
    fun missingExtraAndDoubleNamesAreFound() {
        val source = file("values", string("A"), string("B", "b"), """<string name="url" translatable="false">https://</string>""")
        assertEquals(emptyList<String>(), nameFaults(source, file("values-fr", string("A"), string("B", "b"))))
        assertEquals(
            listOf("values-fr string a is there twice", "values-fr lacks string b", "values-fr has string c, which English has not"),
            nameFaults(source, file("values-fr", string("A"), string("A"), string("C", "c")))
        )
        val three = """<string-array name="l"><item>N</item><item>E</item></string-array>"""
        val two = """<string-array name="l"><item>N</item></string-array>"""
        assertEquals(listOf("values-fr lacks the item l (1)"), nameFaults(file("values", three), file("values-fr", two)))
    }

    @Test
    fun otherArgumentsAreFound() {
        fun faults(englishText: String, text: String) = argumentFaults(file("values", string(englishText)), file("values-de", string(text))).size
        for (good in listOf("%2\$d von %1\$s", "%1\$s %2\$d %%", "%1\$s: %2\$d, noch einmal %1\$s")) assertEquals(good, 0, faults("%1\$s of %2\$d", good))
        for (bad in listOf("%1\$s", "%1\$s %2\$s", "%1\$s %2\$d %3\$d", "%s %d", "%1\$s %2\$d %", "% 1\$s %2\$d")) assertEquals(bad, 1, faults("%1\$s of %2\$d", bad))
        assertEquals(0, faults("100% free", "100 % gratis"))
        assertEquals(1, faults("100% free", "100 %% gratis"))
        val plurals = argumentFaults(
            file("values", plural("one" to "%1\$d day", "other" to "%1\$d days")), file("values-ru", plural("one" to "день", "few" to "%1\$d дня"))
        )
        assertEquals("One stands for 1, 21, 31 too, so it needs the number", listOf("values-ru p (one) has [], English [1\$d]"), plurals)
    }

    @Test
    fun missingAndWrongPluralFormsAreFound() {
        fun forms(folder: String, vararg quantities: String) = pluralFaults(file(folder, plural(*quantities.map { it to "%1\$d" }.toTypedArray()))).size
        assertEquals(0, forms("values", "one", "other"))
        assertEquals(0, forms("values-de", "one", "other"))
        assertEquals(0, forms("values-fr", "one", "many", "other"))
        assertEquals(0, forms("values-es", "one", "many", "other"))
        assertEquals(0, forms("values-pt", "one", "many", "other"))
        assertEquals(0, forms("values-in", "other"))
        assertEquals(0, forms("values-ru", "one", "few", "many", "other"))
        assertEquals(1, forms("values-ru", "one", "other"))
        assertEquals(1, forms("values-in", "one", "other"))
        assertEquals(1, forms("values-de", "one", "one", "other"))
    }

    @Test
    fun wrongWritingIsFound() {
        fun faults(raw: String) = writingFaults(WrittenText("a", null, raw)).size
        for (good in listOf("l\\'heure", "a\\n\\nb", "\\\"x\\\"", "Sun & Moon", "\\@home")) assertEquals(good, 0, faults(good))
        for (bad in listOf("", " ", "l'heure", "\"x\"", "a\nb", "a\\tb", "x ", "@home", "?", "Sun &amp; Moon", "a\\")) assertTrue(bad, faults(bad) >= 1)
    }

    @Test
    fun wrongDatePatternsAreFound() {
        fun fault(pattern: String, name: String = "date_pattern_day") = datePatternFault(WrittenText(name, null, pattern), Locale.forLanguageTag("es"))
        assertEquals(null, fault("d MMM"))
        assertEquals(null, fault("EEE, d \\'de\\' MMM"))
        assertEquals(null, fault("d MMM yyyy", "date_pattern_day_year"))
        for (bad in listOf("d de MMM", "MMM", "d", "d MMM yyyy", "d LLL", "j MMM")) assertTrue(bad, fault(bad) != null)
        assertEquals("it lacks the year", fault("d MMM", "date_pattern_day_year"))
        assertEquals(null, fault("LLLL \\'de\\' yyyy", "date_pattern_month_year"))
        for (bad in listOf("MMMM yyyy", "LLLL", "d LLLL yyyy")) assertTrue(bad, fault(bad, "date_pattern_month_year") != null)
    }

    private companion object {
        val SPECIFIER = Regex("""%(\d+\$)?([-#+0,(]*\d*(?:\.\d+)?)([a-zA-Z%])""")
        val ESCAPE = Regex("""\\[n'"@?\\]|\\u[0-9a-fA-F]{4}""")
        const val ENTITY = "&amp;"
        val QUOTED = Regex("'[^']*'")
    }
}
