// Rail test (Adam, 2026-12-23): fails when git tracks any other file in the repository root than the agreed ones, or lacks one of them.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class RootFilesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun rootHoldsOnlyTheAgreedFiles() {
        val root = RepoRoot.find()
        val problems = trackedInRoot(root)?.let { problems(it) }
            ?: problems(root.listFiles { file -> file.isFile }.orEmpty().map { it.name }.filterNot(::isUsuallyUntracked))
        if (problems.isNotEmpty()) {
            fail(problems.joinToString("\n") + "\nDocuments belong in docs/, the website in website/. A new file in the root needs Adam's word and a place in this list.")
        }
    }

    @Test
    fun extraAndMissingFilesAreNamed() {
        assertEquals(emptyList<String>(), problems(agreed.toList()))
        assertEquals(
            listOf("CNAME: not agreed for the root", "index.html: not agreed for the root", "LICENSE: missing"),
            problems(agreed - "LICENSE" + "index.html" + "CNAME")
        )
    }

    @Test
    fun withoutAnIndexTheUsualUntrackedFilesAreLeftOut() {
        assertNull(trackedInRoot(tempFolder.root))
        val present = listOf("README.md", "local.properties", "app.iml", "index.html", "local.properties.txt")
        assertEquals(listOf("README.md", "index.html", "local.properties.txt"), present.filterNot(::isUsuallyUntracked))
    }

    private val agreed = setOf(
        "README.md", "LICENSE", "NOTICE", "build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat",
        ".gitignore", ".aiexclude", ".editorconfig"
    )

    private fun problems(files: Collection<String>): List<String> =
        (files - agreed).sorted().map { "$it: not agreed for the root" } + (agreed - files.toSet()).sorted().map { "$it: missing" }

    /** The files directly in [root] that are in git's index, or null without a repository or a git that can read it. */
    private fun trackedInRoot(root: File): List<String>? {
        if (!File(root, ".git").exists()) return null
        val process = try {
            ProcessBuilder("git", "ls-files", "-z").directory(root).start()
        } catch (e: IOException) {
            println("RootFilesTest: git does not start (${e.message}), so the files on disk are compared")
            return null
        }
        val paths = process.inputStream.bufferedReader().use { it.readText() }.split('\u0000')
        if (process.waitFor() != 0) {
            println("RootFilesTest: git cannot read the index, so the files on disk are compared")
            return null
        }
        return paths.filter { it.isNotEmpty() && '/' !in it }
    }

    /** Files that .gitignore, git or the system keep in a root without tracking them; only their names are looked at. */
    private fun isUsuallyUntracked(name: String): Boolean =
        name in setOf("local.properties", "keystore.properties", ".git", ".DS_Store") ||
            name.substringAfterLast('.', "") in setOf("iml", "jks", "keystore", "log")
}
