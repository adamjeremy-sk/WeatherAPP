// Tests that no file of the website, nor a page that it shares with the app, loads content from another host or contains an analytics snippet.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WebsitePrivacyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun noPageLoadsThirdPartyContent() {
        val root = RepoRoot.find()
        val violations = websiteFiles(root).flatMap { file -> scan(file).map { "${file.relativeTo(root).invariantSeparatorsPath}:$it" } } +
            bundledPages(root).flatMap { page -> PageScanner.scanMarkdown(page.readText()).map { "${page.name}:$it" } }
        if (violations.isNotEmpty()) {
            val msg = violations.joinToString("\n") +
                "\nA page may load only its own files: remove the snippet, or copy the file into the site. A link the reader clicks (<a href>) is fine."
            fail(msg)
        }
    }

    /** The film is the one thing from another server, and only a click may bring it: its address stands in the link, and no page has a frame. */
    @Test
    fun onlyTheFilmComesFromAnotherServerAndOnlyAfterAClick() {
        val pages = websiteFiles(RepoRoot.find())
        val players = pages.flatMap { Regex("data-player=\"([^\"?]*)").findAll(it.readText()).map { match -> match.groupValues[1] } }
        assertEquals(listOf("https://www.youtube-nocookie.com/embed/QSg6KwymtqI"), players)
        assertEquals(emptyList<String>(), pages.filter { it.readText().contains("<iframe", ignoreCase = true) }.map { it.name })
        assertTrue(pages.single { it.name == "home.html" }.readText().contains(".addEventListener(\"click\""))
    }

    @Test
    fun filesOfEveryKindAreScanned() {
        val root = RepoRoot.find()
        val names = websiteFiles(root).map { it.relativeTo(root).invariantSeparatorsPath }
        val expected = listOf("home.html", "frame.html", "pages/form.html", "style.css", "sky.js", "images/mark.svg").map { "website/$it" }
        assertEquals("Not scanned; found $names", emptyList<String>(), expected - names.toSet())
        assertTrue("No bundled page found", bundledPages(root).isNotEmpty())
    }

    @Test
    fun externalScriptIsReported() {
        assertFindings(
            """<script async src="https://cdn.example.com/a.js"></script>""",
            "1: <script src> https://cdn.example.com/a.js"
        )
    }

    @Test
    fun externalImageIsReported() {
        assertFindings(
            """<p>Text</p><img alt="a > b" src="http://img.example.com/pixel.gif">""",
            "1: <img src> http://img.example.com/pixel.gif"
        )
    }

    @Test
    fun externalStylesheetAndIconAreReported() {
        assertFindings(
            """
            <link rel="stylesheet" href="https://fonts.example.com/css">
            <link rel="icon" href="https://cdn.example.com/icon.png">
            """.trimIndent(),
            "1: <link href> https://fonts.example.com/css",
            "2: <link href> https://cdn.example.com/icon.png"
        )
    }

    @Test
    fun protocolRelativeAddressIsReported() {
        assertFindings(
            """<script src="//cdn.example.com/a.js"></script>""",
            "1: <script src> //cdn.example.com/a.js"
        )
    }

    @Test
    fun singleQuotedAndUnquotedAttributesAreReported() {
        assertFindings(
            """
            <img src='https://one.example.com/a.png'>
            <IMG SRC=HTTPS://two.example.com/b.png>
            <img src = https://three.example.com/c.png />
            """.trimIndent(),
            "1: <img src> https://one.example.com/a.png",
            "2: <img src> HTTPS://two.example.com/b.png",
            "3: <img src> https://three.example.com/c.png"
        )
    }

    @Test
    fun tagSplitAcrossLinesIsReportedAtTheAddress() {
        assertFindings(
            "<noscript><img\r\nclass=\"pixel\"\r\nsrc=\"https://img.example.com/p.gif\"\r\nalt=\"\"></noscript>",
            "3: <img src> https://img.example.com/p.gif"
        )
    }

    @Test
    fun otherLoadingTagsAreReported() {
        assertFindings(
            """
            <iframe src="https://a.example.com/"></iframe>
            <form action="https://b.example.com/send"></form>
            <video poster="https://c.example.com/p.jpg"><source src="https://d.example.com/v.mp4"></video>
            <audio src="https://e.example.com/s.mp3"></audio>
            <img src="logo.png" srcset="logo.png 1x, https://f.example.com/logo.png 2x">
            """.trimIndent(),
            "1: <iframe src> https://a.example.com/",
            "2: <form action> https://b.example.com/send",
            "3: <video poster> https://c.example.com/p.jpg",
            "3: <source src> https://d.example.com/v.mp4",
            "4: <audio src> https://e.example.com/s.mp3",
            "5: <img srcset> https://f.example.com/logo.png"
        )
    }

    @Test
    fun externalAddressInCssIsReported() {
        assertFindings(
            """
            <style>
            @import "https://a.example.com/base.css";
            @import url(https://b.example.com/more.css);
            body { background: url('//c.example.com/bg.png'), url("bg.png"); }
            </style>
            <p style="background: url(https://d.example.com/p.png)">Text</p>
            """.trimIndent(),
            "2: @import https://a.example.com/base.css",
            "3: url() https://b.example.com/more.css",
            "4: url() //c.example.com/bg.png",
            "6: url() https://d.example.com/p.png"
        )
    }

    @Test
    fun externalAddressInScriptIsReported() {
        assertFindings(
            """
            <script>
            fetch('https://a.example.com/hit');
            const request = new XMLHttpRequest();
            request.open("GET", "https://b.example.com/hit");
            for (let i = 0; i < 3; i++) { tag.src = `//c.example.com/t.js`; }
            fetch("pages.json"); // relative
            </script>
            <body onload="fetch('https://d.example.com/hit')">
            <img src="https://e.example.com/after.gif">
            """.trimIndent(),
            "2: script https://a.example.com/hit",
            "4: script https://b.example.com/hit",
            "5: script //c.example.com/t.js",
            "8: <body onload> https://d.example.com/hit",
            "9: <img src> https://e.example.com/after.gif"
        )
    }

    @Test
    fun documentWriteIsReported() {
        assertFindings("<script>\ndocument.write(\"<p>Hello</p>\");\n</script>", "2: document.write(")
    }

    @Test
    fun metaRefreshToAnotherHostIsReported() {
        assertFindings(
            """
            <meta http-equiv="refresh" content="0; url=https://a.example.com/">
            <META content="5;URL='//b.example.com/x'" HTTP-EQUIV=Refresh>
            <meta http-equiv="refresh" content="0; url=about.html">
            <meta http-equiv="refresh" content="30">
            <meta http-equiv="refresh" content="0; url=https://www.weatherapplibre.ca/about.html">
            <meta property="og:url" content="https://c.example.com/">
            """.trimIndent(),
            "1: <meta content> https://a.example.com/",
            "2: <meta content> //b.example.com/x"
        )
    }

    @Test
    fun statcounterCodeIsReportedInAnyCase() {
        assertFindings(
            """
            <!-- var SC_Project=1; -->
            <p>See StatCounter.com</p>
            <a href="https://statcounter.com/">Web counter</a>
            """.trimIndent(),
            "1: sc_project",
            "2: statcounter.com",
            "3: statcounter.com"
        )
    }

    @Test
    fun namingStatcounterInTextIsAllowed() {
        assertFindings("<p>We removed Statcounter. No page contains the STATCOUNTER code any more.</p>")
    }

    // The snippet exactly as it stood at the bottom of every page before gate R1.3 (about.html at commit 54364e2).
    // ${' '} is a space at the end of a line, written so that no editor can strip it.
    @Test
    fun originalStatcounterSnippetIsReported() {
        assertFindings(
            """
            <!-- Default Statcounter code for WeatherAPP Libre
            https://www.weatherapplibre.ca -->
            <script type="text/javascript">
            var sc_project=13358478;${' '}
            var sc_invisible=0;${' '}
            var sc_security="2de86961";${' '}
            var scJsHost = "https://";
            document.write("<sc"+"ript type='text/javascript' src='" + scJsHost+
            "statcounter.com/counter/counter.js'></"+"script>");
            </script>
            <noscript><div class="statcounter"><a title="Web Analytics Made Easy -
            Statcounter" href="https://statcounter.com/" target="_blank"><img
            class="statcounter" src="https://c.statcounter.com/13358478/0/2de86961/0/"
            alt="Web Analytics Made Easy - Statcounter"
            referrerPolicy="no-referrer-when-downgrade"></a></div></noscript>
            <!-- End of Statcounter Code -->
            """.trimIndent(),
            "4: sc_project",
            "7: script https://",
            "8: document.write(",
            "9: statcounter.com",
            "12: statcounter.com",
            "13: <img src> https://c.statcounter.com/13358478/0/2de86961/0/",
            "13: statcounter.com"
        )
    }

    @Test
    fun linksAndPlainTextAreAllowed() {
        assertFindings(
            """
            <a class="button" href="https://github.com/example" target="_blank">Source</a>
            <a href='//example.com'>https://example.com</a>
            <p>See https://example.com/page for details.</p>
            """.trimIndent()
        )
    }

    @Test
    fun relativeFilesAreAllowed() {
        assertFindings(
            """
            <link rel="icon" type="image/png" href="logo.png">
            <img src="logo.png" alt="Logo"><img src="/images/1.png"><img src="data:image/png;base64,AAAA">
            <script src="carousel.js"></script>
            """.trimIndent()
        )
    }

    @Test
    fun ownHostsAreAllowedButLookalikesAreNot() {
        assertFindings(
            """
            <link rel="canonical" href="https://www.weatherapplibre.ca/about.html">
            <meta property="og:image" content="https://weatherapplibre.ca/logo.png">
            <img src="https://weatherapplibre.ca/logo.png"><script src="//www.weatherapplibre.ca/a.js"></script>
            <img src="https://weatherapplibre.ca.example.com/logo.png">
            """.trimIndent(),
            "4: <img src> https://weatherapplibre.ca.example.com/logo.png"
        )
    }

    @Test
    fun addressWithEscapedSlashesIsReported() {
        assertFindings(
            """
            <script>
            load("https:\/\/a.example.com\/t.js");
            tag.src = '\/\/b.example.com\/u.js';
            load("https:\/\/www.weatherapplibre.ca\/own.js");
            </script>
            <body onload="load('https:\/\/c.example.com\/hit')">
            """.trimIndent(),
            """2: script https:\/\/a.example.com\/t.js""",
            """3: script \/\/b.example.com\/u.js""",
            """6: <body onload> https:\/\/c.example.com\/hit"""
        )
    }

    @Test
    fun webSocketAddressIsReported() {
        assertFindings(
            """
            <script>
            new WebSocket("wss://a.example.com/live");
            new WebSocket('ws://b.example.com/live');
            new WebSocket("wss:\/\/c.example.com\/live");
            new WebSocket("wss://www.weatherapplibre.ca/live");
            </script>
            """.trimIndent(),
            "2: script wss://a.example.com/live",
            "3: script ws://b.example.com/live",
            """4: script wss:\/\/c.example.com\/live"""
        )
    }

    @Test
    fun namespacesAndTheAddressOfThePageItselfAreNotLoaded() {
        assertFindings(
            """
            <link rel="canonical" href="https://a.example.com/about.html">
            <meta property="og:image" content="https://a.example.com/share.png">
            <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"></svg>
            <script>
            var NS = "http://www.w3.org/2000/svg";
            load("http://www.w3.org/2000/svg/a.js");
            </script>
            <link rel="canonical stylesheet" href="https://b.example.com/a.css">
            <img src="http://www.w3.org/2000/svg">
            """.trimIndent(),
            "6: script http://www.w3.org/2000/svg/a.js",
            "8: <link href> https://b.example.com/a.css",
            "9: <img src> http://www.w3.org/2000/svg"
        )
    }

    @Test
    fun stylesheetScriptAndSvgFilesAreScannedAsWhatTheyAre() {
        createFiles(
            "website/a.css" to "p {}\n@import \"https://a.example.com/a.css\";",
            "website/sub/b.js" to "var x;\nfetch('https://b.example.com/hit');",
            "website/sub/c.SVG" to "<svg>\n<image href=\"https://c.example.com/c.png\"/></svg>",
            "website/d.html" to "<p>'https://d.example.com/'</p>",
            "website/e.md" to "text",
            "other/f.js" to "fetch('https://f.example.com/hit');"
        )
        assertEquals(
            listOf("a.css 2: @import https://a.example.com/a.css", "b.js 2: script https://b.example.com/hit", "c.SVG 2: <image href> https://c.example.com/c.png"),
            websiteFiles(tempFolder.root).flatMap { file -> scan(file).map { "${file.name} $it" } }
        )
    }

    @Test
    fun imageFromAnotherHostInMarkdownIsReported() {
        val markdown = """
            [A link](https://a.example.com/) and ![own](https://www.weatherapplibre.ca/logo.png)
            ![b](https://b.example.com/b.png) ![c]( <//c.example.com/c.png> "Title")
            ![d][picture]

            [picture]: https://d.example.com/d.png
        """.trimIndent()
        assertEquals(
            listOf("2: image https://b.example.com/b.png", "2: image //c.example.com/c.png", "5: image https://d.example.com/d.png"),
            PageScanner.scanMarkdown(markdown)
        )
        assertEquals(emptyList<String>(), PageScanner.scanMarkdown("[d][source]\n\n[source]: https://d.example.com/"))
    }

    @Test
    fun rootHoldsNoWebsiteFile() {
        assertEquals("The website is in website/, not in the root", emptyList<String>(), websiteFilesInRoot(RepoRoot.find()))
    }

    @Test
    fun websiteFilesInTheRootAreNamed() {
        createFiles("index.html" to "", "site.js" to "", "style.css" to "", "Logo.PNG" to "", "CNAME" to "", "README.md" to "", "website/home.html" to "")
        assertEquals(listOf("CNAME", "Logo.PNG", "index.html", "site.js", "style.css"), websiteFilesInRoot(tempFolder.root))
    }

    private fun createFiles(vararg files: Pair<String, String>) {
        for ((path, text) in files) {
            val file = File(tempFolder.root, path)
            file.parentFile?.mkdirs()
            file.writeText(text)
        }
    }

    private fun websiteFiles(root: File): List<File> =
        File(root, "website").walkTopDown().filter { it.isFile && it.extension.lowercase() in setOf("html", "css", "js", "svg") }.sortedBy { it.path }.toList()

    private fun bundledPages(root: File): List<File> =
        File(root, "app/src/main/assets/pages").listFiles { file -> file.extension == "md" }.orEmpty().sortedBy { it.name }

    private fun websiteFilesInRoot(root: File): List<String> =
        root.listFiles { file -> file.isFile && (file.name == "CNAME" || file.extension.lowercase() in setOf("html", "css", "js", "png")) }
            .orEmpty().map { it.name }.sorted()

    /** Scans a stylesheet or a script as website/build.py uses it: inside a page. The tag adds no line, so line numbers are the file's. */
    private fun scan(file: File): List<String> = PageScanner.scan(
        when (file.extension.lowercase()) {
            "css" -> "<style>${file.readText()}</style>"
            "js" -> "<script>${file.readText()}</script>"
            else -> file.readText()
        }
    )

    private fun assertFindings(html: String, vararg expected: String) {
        assertEquals(expected.toList(), PageScanner.scan(html))
    }
}

/** Finds what a browser would load from another host when it opens a page. Commented-out markup counts too, so a disabled snippet cannot stay. */
private object PageScanner {

    private class Finding(val offset: Int, val what: String)

    private val OWN_HOSTS = setOf("weatherapplibre.ca", "www.weatherapplibre.ca")
    private val LOADING_ATTRIBUTES = setOf("src", "data", "poster", "background", "action", "formaction")
    private val ADDRESS_LIST_ATTRIBUTES = setOf("srcset", "imagesrcset")
    private val LINK_ATTRIBUTES = setOf("href", "xlink:href")
    private val CLICKED_TAGS = setOf("a", "area")

    // The name of a kind of markup, which a script needs to make an SVG element; nothing is loaded from it.
    private const val SVG_NAMESPACE = "http://www.w3.org/2000/svg"

    private const val ATTRIBUTE_VALUE = """\s*+=\s*+(?:"([^"]*+)"|'([^']*+)'|([^\s>"'][^\s>]*+))"""
    private val ATTRIBUTE = Regex("""([^\s/>=]++)$ATTRIBUTE_VALUE""")
    private val TAG = Regex("""<([a-z][^\s/>]*+)((?:[\s/]++|[^\s/>=]++(?:$ATTRIBUTE_VALUE)?+|=)*+)>""", RegexOption.IGNORE_CASE)
    private val EXTERNAL = Regex("""^(?:(?:https?|wss?):)?//(?:[^/?#]*@)?([^/?#:]*)""", RegexOption.IGNORE_CASE)
    private val CSS_URL = Regex("""url\(\s*["']?\s*([^"')\s]+)""", RegexOption.IGNORE_CASE)
    private val CSS_IMPORT = Regex("""@import\s+["']\s*([^"'\s]+)""", RegexOption.IGNORE_CASE)
    private val SCRIPT = Regex("""<script\b[^>]*>(.*?)(?:</script|\z)""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    // A script may write each "/" as "\/", which means the same.
    private val QUOTED_ADDRESS =
        Regex("""["'`]((?:(?:https?|wss?):(?:\\?/){2}|(?:\\?/){2}(?=[\w-]+\.))[^"'`\s]*)""", RegexOption.IGNORE_CASE)
    private val DOCUMENT_WRITE = Regex("""document\s*\.\s*write(?:ln)?\s*\(""", RegexOption.IGNORE_CASE)
    private val REFRESH_TARGET = Regex("""^[\s\d.]*[;,]?\s*(?:url\s*=\s*)?["']?([^"']*)""", RegexOption.IGNORE_CASE)

    // The code, not the name: a page may say in plain text that Statcounter was removed.
    private val STATCOUNTER_CODE = Regex("""statcounter\.com|sc_project""", RegexOption.IGNORE_CASE)

    private val MARKDOWN_IMAGE = Regex("""!\[[^]]*]\(\s*<?([^\s<>)]+)""")
    private val MARKDOWN_NAMED_IMAGE = Regex("""!\[[^]]*](?!\()""")
    private val MARKDOWN_DEFINITION = Regex("""^ {0,3}\[[^]\n]+]:\s*<?([^\s<>]+)""", RegexOption.MULTILINE)

    /** Like [scan], for the images of a Markdown page. If one is given by name, every address that has a name counts as an image. */
    fun scanMarkdown(markdown: String): List<String> {
        val named = if (MARKDOWN_NAMED_IMAGE.containsMatchIn(markdown)) addresses(MARKDOWN_DEFINITION, markdown, 0, "image") else emptyList()
        return (addresses(MARKDOWN_IMAGE, markdown, 0, "image") + named).sortedBy { it.offset }.map { "${lineOf(markdown, it.offset)}: ${it.what}" }
    }

    /** Returns one "line: what was found" entry per violation, in page order. */
    fun scan(html: String): List<String> {
        val findings = inTags(html) +
            addresses(CSS_URL, html, 0, "url()") +
            addresses(CSS_IMPORT, html, 0, "@import") +
            inScripts(html) +
            DOCUMENT_WRITE.findAll(html).map { Finding(it.range.first, "document.write(") } +
            STATCOUNTER_CODE.findAll(html).map { Finding(it.range.first, it.value.lowercase()) }
        return findings.sortedBy { it.offset }.map { "${lineOf(html, it.offset)}: ${it.what}" }.distinct()
    }

    // Every "<name" is tried on its own, so a stray "<" in a script or in text cannot hide the tag after it.
    private fun inTags(html: String): List<Finding> =
        generateSequence(TAG.find(html)) { TAG.find(html, it.range.first + 1) }.flatMap { tag ->
            val tagName = tag.groupValues[1].lowercase()
            val attributes = ATTRIBUTE.findAll(tag.groupValues[2]).toList()
            val canonical = tagName == "link" && attributes.any { nameOf(it) == "rel" && valueOf(it).trim().lowercase() == "canonical" }
            val refreshes = tagName == "meta" && attributes.any { nameOf(it) == "http-equiv" && valueOf(it).trim().lowercase() == "refresh" }
            if (canonical) emptyList() else attributes.flatMap { attribute ->
                val name = nameOf(attribute)
                loadedAddresses(tagName, name, valueOf(attribute), refreshes).filter(::isExternal).map {
                    Finding(tag.groups[2]!!.range.first + attribute.range.first, "<$tagName $name> $it")
                }
            }
        }.toList()

    private fun nameOf(attribute: MatchResult): String = attribute.groupValues[1].lowercase()

    private fun valueOf(attribute: MatchResult): String = attribute.groupValues.drop(2).joinToString("")

    private fun loadedAddresses(tag: String, attribute: String, value: String, refreshes: Boolean): List<String> = when {
        refreshes && attribute == "content" -> listOf(REFRESH_TARGET.find(value)!!.groupValues[1].trim())
        attribute in LOADING_ATTRIBUTES -> listOf(value.trim())
        attribute in ADDRESS_LIST_ATTRIBUTES -> value.split(',', ' ', '\t', '\r', '\n')
        attribute in LINK_ATTRIBUTES && tag !in CLICKED_TAGS -> listOf(value.trim())
        attribute.startsWith("on") -> QUOTED_ADDRESS.findAll(value).map { it.groupValues[1] }.toList()
        else -> emptyList()
    }

    // Any quoted external address in a script counts: fetch, XMLHttpRequest and script tags built by code all need one.
    private fun inScripts(html: String): List<Finding> = SCRIPT.findAll(html).flatMap { script ->
        val body = script.groups[1]!!
        addresses(QUOTED_ADDRESS, body.value, body.range.first, "script").filter { it.what != "script $SVG_NAMESPACE" }
    }.toList()

    private fun addresses(pattern: Regex, text: String, textOffset: Int, label: String): List<Finding> =
        pattern.findAll(text).map { it.groups[1]!! }.filter { isExternal(it.value) }
            .map { Finding(textOffset + it.range.first, "$label ${it.value}") }.toList()

    private fun isExternal(address: String): Boolean {
        val host = EXTERNAL.find(address.replace("\\/", "/"))?.groupValues?.get(1) ?: return false
        return host.lowercase() !in OWN_HOSTS
    }

    private fun lineOf(html: String, offset: Int): Int = html.substring(0, offset).count { it == '\n' } + 1
}
