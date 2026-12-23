// Tests that no app code, debug and release variants included, has an empty or comment-only catch, and that main code has no more `catch (e: Exception)` than config/catch-baseline.txt says.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class EmptyCatchTest {

    private val baselinePath = "config/catch-baseline.txt"
    private val countedName = "catch (e: Exception)"

    @Test
    fun noCatchInAppCodeIsEmpty() {
        val variants = sourcesUnder("app/src/debug") + sourcesUnder("app/src/release")
        assertTrue("Only ${variants.size} Kotlin files of the variants scanned", variants.size >= 3)
        val violations = (mainSources() + variants).flatMap { (path, text) ->
            CatchScanner.scan(text).filter { it.isEmpty }.map { "$path:${it.line}" }
        }
        if (violations.isNotEmpty()) {
            fail(violations.joinToString("\n") +
                "\nAn empty catch hides a failure: return a fallback for \"no value\", log a real failure, or remove the try.")
        }
    }

    @Test
    fun catchesOfExceptionOnlyShrink() {
        val baseline = SizeBaseline.parse(File(RepoRoot.find(), baselinePath).readText())
        val count = mainSources().sumOf { (_, text) -> CatchScanner.scan(text).count { it.catchesException } }
        val violations = SizeBaseline.compare(baseline, mapOf(countedName to count))
        if (violations.isNotEmpty()) {
            fail(violations.joinToString("\n") +
                "\nCatch the narrowest exception that can happen; never raise the number in $baselinePath.")
        }
    }

    @Test
    fun emptyCatchIsReportedAtItsLine() {
        val source = "fun f() {\n    try { g() } catch (e: Exception) {}\n    try { g() }\n    catch (_: Throwable) {\n\n    }\n}\n"
        assertEquals(listOf(2, 4), emptyLines(source))
    }

    @Test
    fun commentOnlyCatchIsReported() {
        val source = "try { g() } catch (e: Exception) {\n    // Ignore }\n}\n" +
            "try { g() } catch (e: Exception) { /* a /* nested */ } */ }\n"
        assertEquals(listOf(1, 4), emptyLines(source))
    }

    @Test
    fun catchThatDoesSomethingIsNotReported() {
        val source = "try { g() } catch (e: Exception) { null }\n" +
            "try { g() } catch (e: Exception) { \"}\" }\n" +
            "try { g() } catch (e: Exception) { log('}') }\n" +
            "try { g() } catch (e: Exception) {\n    // why\n    h()\n}\n"
        assertEquals(emptyList<Int>(), emptyLines(source))
    }

    @Test
    fun catchWrittenInACommentOrAStringIsNotCode() {
        val source = "// catch (e: Exception) {}\n" +
            "/* catch (e: Exception) {} */\n" +
            "val a = \"catch (e: Exception) {}\"\n" +
            "val b = \"\"\"\ncatch (e: Exception) {}\n\"\"\"\n"
        assertEquals(emptyList<CatchClause>(), CatchScanner.scan(source))
    }

    @Test
    fun catchInsideAStringTemplateIsCode() {
        val source = "val a = \"x \${ try { g(\"}\") } catch (e: Exception) {} } y\"\n"
        assertEquals(listOf(1), emptyLines(source))
    }

    @Test
    fun onlyCatchesOfExceptionItselfAreCounted() {
        val source = "try { g() } catch (e: Exception) { h() }\n" +
            "try { g() } catch (ignored: java.lang.Exception) { h() }\n" +
            "try { g() } catch (@Suppress(\"x\") _: Exception) { h() }\n" +
            "try { g() } catch (e: RuntimeException) { h() }\n" +
            "try { g() } catch (e: CancellationException) { throw e }\n"
        assertEquals(3, CatchScanner.scan(source).count { it.catchesException })
    }

    private fun emptyLines(source: String): List<Int> = CatchScanner.scan(source).filter { it.isEmpty }.map { it.line }

    /** Path from the repository root and text of every Kotlin file of the two modules' main code. */
    private fun mainSources(): List<Pair<String, String>> {
        val sources = sourcesUnder("app/src/main") + sourcesUnder("theme-engine/src/main")
        assertTrue("Only ${sources.size} Kotlin files scanned", sources.size >= 50)
        return sources
    }

    private fun sourcesUnder(dir: String): List<Pair<String, String>> {
        val root = RepoRoot.find()
        return File(root, dir).walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }
            .map { it.relativeTo(root).invariantSeparatorsPath to it.readText() }.toList()
    }
}

private data class CatchClause(val line: Int, val isEmpty: Boolean, val catchesException: Boolean)

/** Finds the catch clauses of a Kotlin source. */
private object CatchScanner {

    private val CATCH = Regex("""(?<![\w.`])catch\s*\(""")
    private val OF_EXCEPTION = Regex(""":\s*(?:java\.lang\.|kotlin\.)?Exception\s*,?\s*$""")

    fun scan(source: String): List<CatchClause> {
        val code = codeOnly(source)
        return CATCH.findAll(code).map { match ->
            val parameterEnd = closingIndex(code, match.range.last, '(', ')')
            val bodyStart = code.indexOf('{', parameterEnd)
            val bodyEnd = closingIndex(code, bodyStart, '{', '}')
            CatchClause(
                line = code.substring(0, match.range.first).count { it == '\n' } + 1,
                // A string or character literal keeps its quotes in the code, so a body that is one is not blank.
                isEmpty = code.substring(bodyStart + 1, bodyEnd).isBlank(),
                catchesException = OF_EXCEPTION.containsMatchIn(code.substring(match.range.last + 1, parameterEnd))
            )
        }.toList()
    }

    private fun closingIndex(code: String, openAt: Int, open: Char, close: Char): Int {
        var depth = 0
        for (i in openAt until code.length) {
            if (code[i] == open) depth++
            if (code[i] == close && --depth == 0) return i
        }
        throw IllegalStateException("No closing $close for the $open at offset $openAt")
    }

    /** [source] with the text of comments and literals turned into spaces; offsets and line breaks stay. */
    private fun codeOnly(source: String): String {
        val code = source.toCharArray()
        skipCode(source, code, 0, inTemplate = false)
        return String(code)
    }

    /** Reads code from [start]; in a template, returns the index of the brace that closes it. */
    private fun skipCode(source: String, code: CharArray, start: Int, inTemplate: Boolean): Int {
        var depth = 0
        var i = start
        while (i < source.length) {
            val c = source[i]
            i = when {
                source.startsWith("//", i) -> blank(code, i, source.indexOf('\n', i).let { if (it < 0) source.length else it })
                source.startsWith("/*", i) -> blank(code, i, endOfComment(source, i))
                source.startsWith("\"\"\"", i) -> skipString(source, code, i + 3, raw = true)
                c == '"' -> skipString(source, code, i + 1, raw = false)
                c == '\'' -> {
                    val end = source.indexOf('\'', if (source[i + 1] == '\\') i + 3 else i + 2)
                    blank(code, i + 1, end) + 1
                }
                c == '{' -> { depth++; i + 1 }
                c == '}' -> { if (inTemplate && depth == 0) return i; depth--; i + 1 }
                else -> i + 1
            }
        }
        return source.length
    }

    /** Blanks the string whose text starts at [start], not its templates, and returns the index after it. */
    private fun skipString(source: String, code: CharArray, start: Int, raw: Boolean): Int {
        var i = start
        while (i < source.length) {
            when {
                raw && source.startsWith("\"\"\"", i) -> {
                    // A raw string may end with more than three quotes: the last three close it.
                    var end = i + 3
                    while (end < source.length && source[end] == '"') end++
                    return end
                }
                !raw && source[i] == '"' -> return i + 1
                !raw && source[i] == '\\' -> i = blank(code, i, i + 2)
                source.startsWith("\${", i) -> i = skipCode(source, code, i + 2, inTemplate = true) + 1
                else -> i = blank(code, i, i + 1)
            }
        }
        return source.length
    }

    private fun endOfComment(source: String, start: Int): Int {
        var depth = 0
        var i = start
        while (i < source.length) {
            when {
                source.startsWith("/*", i) -> { depth++; i += 2 }
                source.startsWith("*/", i) -> { depth--; i += 2; if (depth == 0) return i }
                else -> i++
            }
        }
        return source.length
    }

    private fun blank(code: CharArray, from: Int, to: Int): Int {
        for (i in from until minOf(to, code.size)) if (code[i] != '\n') code[i] = ' '
        return to
    }
}
