// Rail 9 test: fails when a website page has a heading or link that the page bundled with the app lacks.
package com.weatherapp.libre.rails

import com.weatherapp.libre.pages.MarkdownBlock
import com.weatherapp.libre.pages.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class InfoPageSyncTest {

    private val pages = listOf("about", "almanac", "changelog", "licenses", "privacypolicy", "roadmap", "usermanual")

    @Test
    fun bundledPagesHaveEveryHeadingAndLinkOfTheWebsite() {
        val root = RepoRoot.find()
        val problems = pages.flatMap { page ->
            val html = File(root, "$page.html").readText()
            assertTrue("$page.html: only ${InfoPageSync.headings(html).size} headings read", InfoPageSync.headings(html).size >= 5)
            InfoPageSync.compare(page, html, File(root, "app/src/main/assets/pages/$page.md").readText())
        }
        if (problems.isNotEmpty()) {
            fail(problems.joinToString("\n") + "\nChange app/src/main/assets/pages/<page>.md together with <page>.html.")
        }
    }

    @Test
    fun fixturePairInSyncHasNoProblem() {
        assertEquals(emptyList<String>(), compareFixture("in-sync"))
    }

    @Test
    fun deletedHeadingIsNamed() {
        assertEquals(listOf("missing-heading: missing heading 'Deleted heading'"), compareFixture("missing-heading"))
    }

    @Test
    fun missingLinkAndMissingRepeatAreNamed() {
        val html = "<main><h4>Fixed</h4><h4>Fixed</h4><a href=\"https://example.org/a\">a</a></main>"
        assertEquals(
            listOf("page: missing heading 'Fixed'", "page: missing link 'https://example.org/a'"),
            InfoPageSync.compare("page", html, "#### Fixed\n\nText with https://example.org/a in it.")
        )
    }

    @Test
    fun headingsAndLinksAreReadFromMainOnly() {
        val html = fixture("in-sync.html")
        assertEquals(listOf("1. Forecasts & Alerts", "What's new", "Fixed", "Fixed"), InfoPageSync.headings(html))
        assertEquals(listOf("https://example.org/api?a=1&b=2", "https://example.org/more"), InfoPageSync.links(html))
    }

    @Test
    fun unknownEntityAndPageWithoutMainFail() {
        assertThrows(IllegalStateException::class.java) { InfoPageSync.headings("<main><h2>&unknown;</h2></main>") }
        assertThrows(IllegalStateException::class.java) { InfoPageSync.headings("<h2>No main</h2>") }
    }

    private fun compareFixture(name: String): List<String> = InfoPageSync.compare(name, fixture("$name.html"), fixture("$name.md"))

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/pages/$name")) { "No fixture $name" }.bufferedReader().use { it.readText() }
}

/** Reads the headings and links of a website page's `<main>` and looks for each of them in the bundled markdown. */
private object InfoPageSync {
    private val MAIN = Regex("""<main\b[^>]*>(.*?)</main>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val NOT_SHOWN = Regex(
        """<!--.*?-->|<(svg|script|style)\b.*?</\1\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val HEADING = Regex("""<h([1-4])\b[^>]*>(.*?)</h\1\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val LINK = Regex("""<a\s(?:[^>]*?\s)?href\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""<[^>]*>""")
    private val MARKDOWN_LINK = Regex("""]\(([^\s()]*)\)""")
    private val ENTITY = Regex("""&(#\d+|#[xX][0-9a-fA-F]+|\w+);""")
    private val NAMED_ENTITIES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0", "deg" to "°", "copy" to "©",
        "ndash" to "–", "mdash" to "—", "hellip" to "…", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”"
    )

    /** One "<page>: missing ..." message for each heading and link of [html] that [markdown] lacks, counting repeats. */
    fun compare(page: String, html: String, markdown: String): List<String> {
        val bundledHeadings = MarkdownParser.parse(markdown).blocks.filterIsInstance<MarkdownBlock.Heading>().map { it.content.text }
        val bundledLinks = MARKDOWN_LINK.findAll(markdown).map { it.groupValues[1] }.toList()
        return missing(headings(html), bundledHeadings).map { "$page: missing heading '$it'" } +
            missing(links(html), bundledLinks).map { "$page: missing link '$it'" }
    }

    fun headings(html: String): List<String> =
        HEADING.findAll(shownMain(html)).map { decode(TAG.replace(it.groupValues[2], "")) }.toList()

    fun links(html: String): List<String> =
        LINK.findAll(shownMain(html)).map { decode(it.groupValues[1] + it.groupValues[2]) }.toList()

    private fun shownMain(html: String): String {
        val main = checkNotNull(MAIN.find(html)) { "No <main> in the page" }
        return NOT_SHOWN.replace(main.groupValues[1], "")
    }

    private fun missing(expected: List<String>, present: List<String>): List<String> {
        val left = present.toMutableList()
        return expected.filterNot { left.remove(it) }
    }

    /** Decodes entities and collapses white space. An entity this test does not know fails it, rather than being guessed. */
    private fun decode(text: String): String =
        ENTITY.replace(text) { character(it.groupValues[1]) }.replace(Regex("[\\s\u00A0]+"), " ").trim()

    private fun character(entity: String): String = when {
        entity.startsWith("#x", ignoreCase = true) -> String(Character.toChars(entity.drop(2).toInt(16)))
        entity.startsWith("#") -> String(Character.toChars(entity.drop(1).toInt()))
        else -> checkNotNull(NAMED_ENTITIES[entity]) { "Unknown entity &$entity; add it to this test" }
    }
}
