// Rail test: fails when an image in a layout has neither a description nor importantForAccessibility="no".
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ImageDescriptionTest {

    @Test
    fun everyImageIsDescribedOrMarkedDecorative() {
        val root = RepoRoot.find()
        val layouts = File(root, "app/src/main/res").listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("layout") }
            .flatMap { dir -> dir.listFiles().orEmpty().filter { it.extension == "xml" } }
            .sortedBy { it.path }
        assertTrue("Only ${layouts.size} layouts scanned", layouts.size >= 50)
        val hits = layouts.flatMap { file ->
            unlabeledImages(file.readText()).map { id -> "${file.relativeTo(root).path}: $id" }
        }
        if (hits.isNotEmpty()) {
            fail("${hits.size} image(s) with no contentDescription and not importantForAccessibility=\"no\":\n" + hits.joinToString("\n"))
        }
    }

    @Test
    fun checkFindsImagesOfAnyClassWithNeither() {
        val xml = layout(
            """<ImageView android:id="@+id/a" />""",
            """<ImageButton android:id="@+id/b" android:contentDescription="@null" />""",
            """<com.example.ShapeableImageView android:contentDescription="" />""",
            """<androidx.appcompat.widget.AppCompatImageButton android:id="@+id/d" android:importantForAccessibility="yes" />"""
        )
        assertEquals(listOf("@+id/a", "@+id/b", "(no id) com.example.ShapeableImageView", "@+id/d"), unlabeledImages(xml))
    }

    @Test
    fun checkAcceptsDescribedDecorativeAndOtherViews() {
        val xml = layout(
            """<ImageView android:contentDescription="@string/cd_back" />""",
            """<ImageButton android:importantForAccessibility="no" />""",
            """<TextView android:id="@+id/t" />"""
        )
        assertEquals(emptyList<String>(), unlabeledImages(xml))
    }

    private fun layout(vararg views: String): String =
        """<FrameLayout xmlns:android="$ANDROID">${views.joinToString("")}</FrameLayout>"""

    private fun unlabeledImages(xml: String): List<String> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val document = factory.newDocumentBuilder().parse(xml.byteInputStream())
        val all = document.getElementsByTagName("*")
        return (0 until all.length).map { all.item(it) as Element }
            .filter { it.tagName.endsWith("ImageView") || it.tagName.endsWith("ImageButton") }
            .filter { it.getAttributeNS(ANDROID, "contentDescription") in listOf("", "@null") }
            .filter { it.getAttributeNS(ANDROID, "importantForAccessibility") != "no" }
            .map { it.getAttributeNS(ANDROID, "id").ifEmpty { "(no id) ${it.tagName}" } }
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
