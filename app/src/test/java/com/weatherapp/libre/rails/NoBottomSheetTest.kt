// Rail 4 test: fails when main code or resources use a bottom sheet, because every screen of the app is a full-screen dialog.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class NoBottomSheetTest {

    @Test
    fun mainCodeAndResourcesUseNoBottomSheet() {
        val root = RepoRoot.find()
        val files = filesUnder(File(root, "app/src/main/java"), "kt") + filesUnder(File(root, "app/src/main/res"), "xml")
        assertTrue("Only ${files.size} files scanned", files.size >= 50)
        val hits = files.flatMap { file ->
            hitLines(file.readText()).map { n -> "${file.relativeTo(root).path}:$n" }
        }
        if (hits.isNotEmpty()) {
            fail("Bottom sheet found (rail 4: no bottom sheets anywhere):\n" + hits.joinToString("\n"))
        }
    }

    @Test
    fun matcherFindsBothSpellingsIgnoringCase() {
        val text = "val a = 1\nimport x.BottomSheetDialog\nfine\n<!-- Handle bar for bottom_sheet -->"
        assertEquals(listOf(2, 4), hitLines(text))
    }

    @Test
    fun matcherIgnoresCleanText() {
        assertEquals(emptyList<Int>(), hitLines("val dialog = Dialog(activity)\nbottom bar and sheet apart"))
    }

    private fun hitLines(text: String): List<Int> =
        text.lines().mapIndexedNotNull { i, line ->
            val l = line.lowercase()
            if (l.contains("bottomsheet") || l.contains("bottom_sheet")) i + 1 else null
        }

    private fun filesUnder(dir: File, extension: String): List<File> =
        dir.walkTopDown().filter { it.isFile && it.extension == extension }.sortedBy { it.path }.toList()
}
