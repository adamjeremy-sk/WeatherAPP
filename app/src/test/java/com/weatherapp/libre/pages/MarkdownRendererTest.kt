// Tests the markdown parser of the info pages: every known construct, plain text for anything else, and the seven bundled pages.
package com.weatherapp.libre.pages

import com.weatherapp.libre.pages.MarkdownBlock.Heading
import com.weatherapp.libre.pages.MarkdownBlock.ListItem
import com.weatherapp.libre.pages.MarkdownBlock.Paragraph
import com.weatherapp.libre.rails.RepoRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random

class MarkdownRendererTest {

    private fun blocks(markdown: String): List<MarkdownBlock> = MarkdownParser.parse(markdown).blocks

    private fun plain(text: String) = StyledText(text)

    /** Asserts that [markdown] is one paragraph with [text] and [spans]. */
    private fun assertParagraph(markdown: String, text: String, vararg spans: TextSpan) {
        assertEquals(listOf(Paragraph(StyledText(text, spans.toList()))), blocks(markdown))
    }

    /** Asserts that [markdown] is shown as it is written, and that the parser says so. */
    private fun assertPlainFallback(markdown: String) {
        assertParagraph(markdown, markdown)
        assertTrue("No fallback reported for: $markdown", MarkdownParser.parse(markdown).unmatchedMarkup.isNotEmpty())
    }

    @Test
    fun headingsOneToFour() {
        assertEquals(
            listOf(Heading(1, plain("One")), Heading(2, plain("Two")), Heading(3, plain("Three")), Heading(4, plain("Four"))),
            blocks("# One\n\n## Two\n### Three\n\n#### Four\n")
        )
    }

    @Test
    fun otherHashLinesArePlainText() {
        assertPlainFallback("##### Five")
        assertPlainFallback("#NoSpace")
    }

    @Test
    fun blankLinesSplitParagraphs() {
        assertEquals(
            listOf(Paragraph(plain("First line second line")), Paragraph(plain("Next"))),
            blocks("First line\nsecond line\n\n\n  \nNext\r\n")
        )
    }

    @Test
    fun aHeadingOrListEndsAParagraph() {
        assertEquals(
            listOf(Paragraph(plain("Text")), Heading(2, plain("Title")), Paragraph(plain("More")), ListItem(0, "-", plain("item"))),
            blocks("Text\n## Title\nMore\n- item")
        )
    }

    @Test
    fun listItemsHaveDepthAndMarker() {
        assertEquals(
            listOf(
                ListItem(0, "-", plain("a")),
                ListItem(1, "-", plain("b")),
                ListItem(2, "1.", plain("c")),
                ListItem(2, "12.", plain("d")),
                ListItem(0, "1.", plain("e"))
            ),
            blocks("- a\n  - b\n    1. c\n    12. d\n1. e")
        )
    }

    @Test
    fun aDashOrNumberWithoutSpaceIsNoList() {
        assertParagraph("-5 degrees", "-5 degrees")
        assertParagraph("2.5 years", "2.5 years")
    }

    @Test
    fun boldAndItalic() {
        assertParagraph("a **bold** and *slanted* word", "a bold and slanted word", TextSpan(2, 6, TextStyle.BOLD), TextSpan(11, 18, TextStyle.ITALIC))
        assertParagraph("**Label:**9.0/10", "Label:9.0/10", TextSpan(0, 6, TextStyle.BOLD))
    }

    @Test
    fun boldAndItalicNested() {
        assertParagraph("***both***", "both", TextSpan(0, 4, TextStyle.BOLD), TextSpan(0, 4, TextStyle.ITALIC))
        assertParagraph("**a *b* c**", "a b c", TextSpan(0, 5, TextStyle.BOLD), TextSpan(2, 3, TextStyle.ITALIC))
        assertParagraph("*a **b***", "a b", TextSpan(0, 3, TextStyle.ITALIC), TextSpan(2, 3, TextStyle.BOLD))
    }

    @Test
    fun boldInsideAListItem() {
        assertEquals(
            listOf(ListItem(1, "-", StyledText("Name: text", listOf(TextSpan(0, 5, TextStyle.BOLD))))),
            blocks("  - **Name:** text")
        )
    }

    @Test
    fun linkAlone() {
        assertParagraph(
            "See [the page](https://example.org/a.php?x=1&id=B#c).",
            "See the page.",
            TextSpan(4, 12, TextStyle.LINK, "https://example.org/a.php?x=1&id=B#c")
        )
    }

    @Test
    fun linkInsideBoldAndBoldInsideLink() {
        assertParagraph(
            "**see [it](https://example.org/) now**",
            "see it now",
            TextSpan(0, 10, TextStyle.BOLD),
            TextSpan(4, 6, TextStyle.LINK, "https://example.org/")
        )
        assertParagraph(
            "[a **b**](https://example.org/)",
            "a b",
            TextSpan(0, 3, TextStyle.LINK, "https://example.org/"),
            TextSpan(2, 3, TextStyle.BOLD)
        )
    }

    @Test
    fun unmatchedMarkupIsPlainText() {
        assertPlainFallback("**unclosed")
        assertPlainFallback("closed only**")
        assertPlainFallback("*unclosed")
        assertPlainFallback("3 * 4")
        assertPlainFallback("****")
        assertPlainFallback("a stray ]() here")
        assertPlainFallback("[no target]()")
        assertPlainFallback("[](https://example.org/)")
        assertPlainFallback("[relative](about.html)")
        assertPlainFallback("[other scheme](javascript:alert)")
        assertPlainFallback("[not secure](http://example.org/)")
        assertPlainFallback("[app link](intent://example.org/#Intent;end)")
        assertPlainFallback("[unclosed](https://example.org/")
    }

    @Test
    fun unmatchedMarkupLeavesTheRestStyled() {
        assertParagraph("**open and *slanted*", "**open and slanted", TextSpan(11, 18, TextStyle.ITALIC))
        assertParagraph("**a *b** c", "a *b c", TextSpan(0, 4, TextStyle.BOLD))
        assertParagraph("**a [b** c](https://example.org/)", "a [b c](https://example.org/)", TextSpan(0, 4, TextStyle.BOLD))
    }

    @Test
    fun unknownSyntaxIsPlainText() {
        for (text in listOf("`code`", "> quote", "| a | b |", "~~old~~", "<b>html</b>", "a_b_c", "[note] text")) {
            assertParagraph(text, text)
        }
    }

    @Test
    fun emptyTextHasNoBlocks() {
        assertEquals(emptyList<MarkdownBlock>(), blocks(""))
        assertEquals(emptyList<MarkdownBlock>(), blocks("\n \n"))
    }

    @Test
    fun randomTextDoesNotThrowAndKeepsItsSpansInRange() {
        val random = Random(20261221L)
        val printable = String(CharArray(10_000) { (32 + random.nextInt(95)).toChar() })
        val markup = String(CharArray(10_000) { "*[]()# -1.\nahttps://"[random.nextInt(20)] })
        for (text in listOf(printable, printable.chunked(40).joinToString("\n"), markup, "*".repeat(10_000), "[".repeat(10_000), "*a".repeat(5_000))) {
            for (block in blocks(text)) {
                for (span in block.content.spans) {
                    assertTrue("$span in ${block.content.text.length} characters", span.start in 0 until span.end && span.end <= block.content.text.length)
                }
            }
        }
    }

    // U+0085 is a character that "." does not match, so a pattern that can split the spaces in many ways tries them all.
    @Test(timeout = 5_000)
    fun aLongRunOfSpacesIsReadInLinearTime() {
        val spaces = " ".repeat(100_000)
        for (start in listOf("#", "-", "1.", "")) assertEquals(1, blocks("$start$spaces\u0085").size)
    }

    @Test
    fun theSevenPagesParseWithoutFallback() {
        val folder = File(RepoRoot.find(), "app/src/main/assets/pages")
        val pages = folder.listFiles().orEmpty().sortedBy { it.name }
        assertEquals(
            listOf("about.md", "almanac.md", "changelog.md", "licenses.md", "privacypolicy.md", "roadmap.md", "usermanual.md"),
            pages.map { it.name }
        )
        for (page in pages) {
            val source = page.readText()
            val document = MarkdownParser.parse(source)
            assertEquals("${page.name}: markup shown as plain text", emptyList<String>(), document.unmatchedMarkup)
            assertTrue("${page.name} starts with its title", (document.blocks.first() as? Heading)?.level == 1)
            assertEquals("${page.name}: headings", count("(?m)^#", source), document.blocks.count { it is Heading })
            assertEquals("${page.name}: list items", count("(?m)^ *(-|\\d+\\.) ", source), document.blocks.count { it is ListItem })
            val spans = document.blocks.flatMap { it.content.spans }
            assertEquals("${page.name}: links", count("\\]\\(https://", source), spans.count { it.style == TextStyle.LINK })
            assertEquals("${page.name}: bold", count("\\*\\*", source), 2 * spans.count { it.style == TextStyle.BOLD })
            assertFalse("${page.name} shows markup", document.blocks.any { "**" in it.content.text || "](" in it.content.text })
        }
    }

    @Test
    fun bundledPolicySaysThatThePagesMakeNoRequest() {
        val policy = File(RepoRoot.find(), "app/src/main/assets/pages/privacypolicy.md").readText()
        assertTrue("screens are bundled with the app and make no network request." in policy)
        assertFalse("cache it locally for 7 days" in policy)
    }

    @Test
    fun noWordIsGluedToABoldTextOrLinkInTheSevenPages() {
        val glued = File(RepoRoot.find(), "app/src/main/assets/pages").listFiles().orEmpty().sortedBy { it.name }.flatMap { page ->
            MarkdownParser.parse(page.readText()).blocks.flatMap { block ->
                val text = block.content.text
                block.content.spans.filter { span ->
                    text.getOrNull(span.end)?.isLetterOrDigit() == true || text.getOrNull(span.start - 1)?.isLetterOrDigit() == true
                }.map { "${page.name}: $text" }
            }
        }
        assertEquals(emptyList<String>(), glued)
    }

    private fun count(pattern: String, text: String): Int = Regex(pattern).findAll(text).count()
}
