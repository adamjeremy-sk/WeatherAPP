// Test helper: reads the string files of the app, one for each language, for the rail tests.
package com.weatherapp.libre.rails

import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** One text as a translator writes it: [form] is the quantity of a plural or the place in a list, null for a single text. */
internal data class WrittenText(val name: String, val form: String?, val raw: String) {
    override fun toString() = if (form == null) name else "$name ($form)"
}

/** The texts of one language. [folder] is the name of its values folder. */
internal class StringFile(val folder: String, private val elements: List<Element>) {

    val locale: Locale = localeOf(folder)

    private val translatable = elements.filter { it.getAttribute("translatable") != "false" }

    /** The kind and name of every entry that a translator has to write. */
    val names: List<String> = translatable.map { "${it.tagName} ${it.getAttribute("name")}" }

    val texts: List<WrittenText> = translatable.flatMap { entry ->
        val name = entry.getAttribute("name")
        when (entry.tagName) {
            "plurals" -> items(entry).map { WrittenText(name, it.getAttribute("quantity"), it.textContent) }
            "string-array" -> items(entry).mapIndexed { place, item -> WrittenText(name, "$place", item.textContent) }
            else -> listOf(WrittenText(name, null, entry.textContent))
        }
    }

    /** The quantities that each plural has. */
    val plurals: Map<String, List<String>> =
        translatable.filter { it.tagName == "plurals" }.associate { entry -> entry.getAttribute("name") to items(entry).map { it.getAttribute("quantity") } }

    companion object {

        /** Every folder of the app that has a string file, the one in English first. */
        fun all(): List<StringFile> =
            File(RepoRoot.find(), "app/src/main/res").listFiles().orEmpty()
                .filter { (it.name == "values" || it.name.startsWith("values-")) && File(it, "strings.xml").isFile }
                .sortedBy { it.name }
                .map { read(it.name, File(it, "strings.xml").readText()) }

        fun read(folder: String, xml: String): StringFile {
            val root = parse(xml)
            return StringFile(folder, children(root).filter { it.tagName in setOf("string", "plurals", "string-array") })
        }

        /** "values-pt-rBR" is pt-BR, "values" is English, and Android's old "in" is Indonesian. */
        fun localeOf(folder: String): Locale =
            if (folder == "values") Locale.ENGLISH else Locale.forLanguageTag(folder.removePrefix("values-").replace("-r", "-"))

        /** Every element of an XML file. */
        fun elements(file: File): List<Element> {
            val all = parse(file.readText()).ownerDocument.getElementsByTagName("*")
            return (0 until all.length).map { all.item(it) as Element }
        }

        private fun parse(xml: String): Element =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream()).documentElement

        private fun children(parent: Element): List<Element> =
            (0 until parent.childNodes.length).mapNotNull { parent.childNodes.item(it) as? Element }

        private fun items(entry: Element): List<Element> = children(entry).filter { it.tagName == "item" }
    }
}
