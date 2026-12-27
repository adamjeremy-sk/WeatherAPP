// Tests that the languages that the app names to Android are those it has texts in.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale

class AppLanguagesTest {

    private val main = File(RepoRoot.find(), "app/src/main")

    @Test
    fun theListForAndroidHasTheLanguagesOfTheStringFiles() {
        val list = File(main, "res/xml/locales_config.xml")
        assertTrue("$list is missing", list.isFile)
        val named = StringFile.elements(list).filter { it.tagName == "locale" }.map { it.getAttribute("android:name") }
        val have = StringFile.all().map { it.locale.toLanguageTag() }
        assertEquals("Add a language to res/xml/locales_config.xml together with its folder", have.sorted(), named.sorted())
        assertEquals("The language without a folder of its own comes first", "en", named.first())
    }

    @Test
    fun theManifestNamesTheList() {
        val application: Element = StringFile.elements(File(main, "AndroidManifest.xml")).first { it.tagName == "application" }
        assertEquals("@xml/locales_config", application.getAttribute("android:localeConfig"))
    }

    @Test
    fun aFolderIsReadAsItsLanguage() {
        assertEquals(
            listOf("en", "fr", "id", "pt-BR", "ru"),
            listOf("values", "values-fr", "values-in", "values-pt-rBR", "values-ru").map { StringFile.localeOf(it).toLanguageTag() }
        )
        assertEquals(Locale.ENGLISH, StringFile.localeOf("values"))
    }
}
