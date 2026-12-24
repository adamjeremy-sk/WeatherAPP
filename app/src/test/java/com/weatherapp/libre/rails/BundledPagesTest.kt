// Rail 9 test: fails when a bundled page would not work in both the app and the website that website/build.py makes from it.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class BundledPagesTest {

    private val root = RepoRoot.find()
    private val pages: List<File> = File(root, "app/src/main/assets/pages").listFiles { file -> file.extension == "md" }.orEmpty().sortedBy { it.name }

    @Test
    fun appAndWebsiteHaveTheSamePages() {
        assertNoProblems(BundledPages.unmatched(pages.map { it.nameWithoutExtension }, File(root, "website/build.py").readText()))
    }

    @Test
    fun everyLinkIsAWholeAddress() {
        assertNoProblems(pages.flatMap { page -> BundledPages.wrongLinks(page.readText()).map { "${page.name}:$it" } })
    }

    @Test
    fun noPageContainsRawHtml() {
        assertNoProblems(pages.flatMap { page -> BundledPages.rawHtml(page.readText()).map { "${page.name}:$it" } })
    }

    @Test
    fun pageThatOnlyOneSideKnowsIsNamed() {
        val script = "NAV = [(\"news\", \"News\")]\nBUNDLED_PAGES = [\"about\",\n    \"roadmap\"]\nOWN_PAGES = [\"support\"]\n"
        assertEquals(emptyList<String>(), BundledPages.unmatched(listOf("about", "roadmap"), script))
        assertEquals(
            listOf("support.md is not in BUNDLED_PAGES of build.py", "BUNDLED_PAGES of build.py names roadmap, which has no file"),
            BundledPages.unmatched(listOf("about", "support"), script)
        )
        assertThrows(IllegalStateException::class.java) { BundledPages.unmatched(listOf("about"), "PAGES = [\"about\"]") }
    }

    @Test
    fun linkThatIsNotAWholeAddressIsNamed() {
        val markdown = """
            See [the site](https://www.weatherapplibre.ca/about.html#top) or [write](mailto:someone@example.org).
            [a](about.html), [b](about.md) and [c](#top)
            - [d](//example.org/x) and [e](http://example.org/) and [f](https://)
            [g]: roadmap.html
            [Not a link] (about.html)
        """.trimIndent()
        assertEquals(
            listOf(
                "1: mailto:someone@example.org", "2: about.html", "2: about.md", "2: #top",
                "3: //example.org/x", "3: http://example.org/", "3: https://", "4: roadmap.html"
            ),
            BundledPages.wrongLinks(markdown)
        )
    }

    @Test
    fun rawHtmlIsNamed() {
        val markdown = "One<br>two <b class=\"x\">three</b>\n<!-- note -->\n<img\nsrc=\"a.png\"/>\n5 < 6 > 4, a <- b, <https://example.org/>"
        assertEquals(listOf("1: <br>", "1: <b class=\"x\">", "1: </b>", "2: <!-- note -->", "3: <img src=\"a.png\"/>"), BundledPages.rawHtml(markdown))
    }

    private fun assertNoProblems(problems: List<String>) {
        if (problems.isNotEmpty()) {
            fail(problems.joinToString("\n") + "\nThe app and website/build.py both show app/src/main/assets/pages/*.md: links to https:// only, no HTML.")
        }
    }
}

/** What would go wrong with a bundled page in the app or in website/build.py; each problem in a text starts with its line. */
private object BundledPages {
    private val PAGE_LIST = Regex("""^BUNDLED_PAGES = \[([^]]*)]""", RegexOption.MULTILINE)
    private val PAGE_NAME = Regex("""["']([^"']+)["']""")

    // The address of "[text](address)" or "![text](address)", and of a definition "[name]: address".
    private val LINK = Regex("""(?:]\(\s*|^ {0,3}\[[^]\n]+]:\s*)<?([^\s<>)]*)""", RegexOption.MULTILINE)
    private val WHOLE_ADDRESS = Regex("""https://[^\s/]+\S*""")
    private val HTML = Regex("""<(?:/?[A-Za-z][A-Za-z0-9-]*(?:\s[^<>]*)?/?|[!?][^>]*)>""")

    fun unmatched(pages: List<String>, buildScript: String): List<String> {
        val list = checkNotNull(PAGE_LIST.find(buildScript)) { "No BUNDLED_PAGES in build.py; change this test with it" }
        val named = PAGE_NAME.findAll(list.groupValues[1]).map { it.groupValues[1] }.toList()
        return (pages - named.toSet()).map { "$it.md is not in BUNDLED_PAGES of build.py" } +
            (named - pages.toSet()).map { "BUNDLED_PAGES of build.py names $it, which has no file" }
    }

    /** The app opens a link in the browser, and its renderer knows `https://` only: it shows any other link as raw Markdown. */
    fun wrongLinks(markdown: String): List<String> =
        LINK.findAll(markdown).map { it.groups[1]!! }.filterNot { WHOLE_ADDRESS.matches(it.value) }
            .map { "${lineOf(markdown, it.range.first)}: ${it.value}" }.toList()

    /** build.py does not let HTML through, and the app does not know it: both show the tags as text. */
    fun rawHtml(markdown: String): List<String> =
        HTML.findAll(markdown).map { "${lineOf(markdown, it.range.first)}: ${it.value.replace('\n', ' ')}" }.toList()

    private fun lineOf(text: String, offset: Int): Int = text.substring(0, offset).count { it == '\n' } + 1
}
