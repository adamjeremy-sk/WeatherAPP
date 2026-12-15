// Tests that every SharedPreferences file and WebView storage are excluded from every backup and device-transfer channel, and that the manifest uses those rules.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BackupRulesTest {

    private companion object {
        /** Excludes everything in shared_prefs: Android leaves a `<name>.xml.bak` there when the process dies during a write. */
        const val WHOLE_PREFS_FOLDER = "."
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }

    /** One `getSharedPreferences(` call; [name] is the prefs file it opens, or null when the argument cannot be resolved. */
    private data class PrefsCall(val path: String, val line: Int, val argument: String, val name: String?)

    /** Finds the calls in Kotlin sources (path to text). Whatever it does not understand gets a null name, never a guess. */
    private object PrefsScanner {
        private val CALL = Regex("""\bgetSharedPreferences\s*\(\s*""")
        private val LITERAL_ARGUMENT = Regex(""""([^"\\$]+)"\s*[,)]""")
        private val CONSTANT_ARGUMENT = Regex("""(?:(\w+(?:\s*\.\s*\w+)*)\s*\.\s*)?(\w+)\s*[,)]""")
        private val LITERAL_VALUE = Regex(""""([^"\\$]+)"\s*(?:;|//.*)?""")

        fun scan(sources: Map<String, String>): List<PrefsCall> = sources.flatMap { (path, text) ->
            CALL.findAll(text).map { call ->
                val argumentStart = call.range.last + 1
                PrefsCall(
                    path = path,
                    line = text.substring(0, call.range.first).count { it == '\n' } + 1,
                    argument = text.substring(argumentStart).lineSequence().first().trim(),
                    name = resolve(sources, text, argumentStart)
                )
            }.toList()
        }

        private fun resolve(sources: Map<String, String>, text: String, argumentStart: Int): String? {
            LITERAL_ARGUMENT.matchAt(text, argumentStart)?.let { return it.groupValues[1] }
            val constant = CONSTANT_ARGUMENT.matchAt(text, argumentStart) ?: return null
            val owner = constant.groupValues[1].substringAfterLast('.').trim()
            val candidates = if (owner.isEmpty()) listOf(text) else sources.values.filter { declares(owner, it) }
            // Two declarations with different values are ambiguous, so they do not resolve.
            return candidates.flatMap { constantValues(constant.groupValues[2], it) }.distinct().singleOrNull()
        }

        private fun declares(owner: String, text: String): Boolean =
            Regex("""(?m)^[ \t]*(?:\w+[ \t]+)*(?:object|class|interface)[ \t]+$owner\b""").containsMatchIn(text)

        private fun constantValues(name: String, text: String): List<String?> =
            Regex("""(?m)^[ \t]*(?:\w+[ \t]+)*const[ \t]+val[ \t]+$name\b[^=\n]*=\s*(.*)$""").findAll(text)
                .map { LITERAL_VALUE.matchEntire(it.groupValues[1].trim())?.groupValues?.get(1) }
                .toList()
    }

    /** Each exclusion list and the XML file that holds it. */
    private val exclusionLists = mapOf(
        "full-backup-content" to "app/src/main/res/xml/backup_rules.xml",
        "cloud-backup" to "app/src/main/res/xml/data_extraction_rules.xml",
        "device-transfer" to "app/src/main/res/xml/data_extraction_rules.xml"
    )

    private fun appSources(): Map<String, String> {
        val root = RepoRoot.find()
        return File(root, "app/src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(root).invariantSeparatorsPath to it.readText() }
    }

    /** The prefs files that [sources] open. An argument that cannot be resolved fails the test; it is never skipped. */
    private fun openedNames(sources: Map<String, String>): Set<String> {
        val calls = PrefsScanner.scan(sources)
        val unresolved = calls.filter { it.name == null }
        if (unresolved.isNotEmpty()) {
            fail(
                unresolved.joinToString("\n") { "UNRESOLVED ${it.path}:${it.line} getSharedPreferences(${it.argument}" } +
                    "\nUse a string literal or a const val, so that the backup rules can be checked."
            )
        }
        return calls.mapNotNull { it.name }.toSet()
    }

    private fun excludedPaths(listName: String, xmlPath: String, domain: String): Set<String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(RepoRoot.find(), xmlPath))
        val lists = document.getElementsByTagName(listName)
        assertEquals("Number of <$listName> elements in $xmlPath", 1, lists.length)
        val excludes = (lists.item(0) as Element).getElementsByTagName("exclude")
        return (0 until excludes.length).map { excludes.item(it) as Element }
            .filter { it.getAttribute("domain") == domain }
            .map { it.getAttribute("path") }
            .toSet()
    }

    /** One message per list that does not exclude [path] in [domain]. */
    private fun listsMissing(path: String, domain: String): List<String> =
        exclusionLists.filter { (listName, xmlPath) -> path !in excludedPaths(listName, xmlPath, domain) }
            .map { (listName, xmlPath) -> "MISSING $domain $path in <$listName> of $xmlPath" }

    /** One message per backup attribute that `<application>` in [manifest] does not point at our rules. */
    private fun missingBackupAttributes(manifest: String): List<String> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val applications = factory.newDocumentBuilder().parse(manifest.byteInputStream()).getElementsByTagName("application")
        assertEquals("Number of <application> elements", 1, applications.length)
        val application = applications.item(0) as Element
        return listOf("dataExtractionRules" to "@xml/data_extraction_rules", "fullBackupContent" to "@xml/backup_rules")
            .filter { (name, value) -> application.getAttributeNS(ANDROID_NAMESPACE, name) != value }
            .map { (name, value) -> "MISSING android:$name=\"$value\"" }
    }

    @Test
    fun everyPrefsFileIsExcludedFromEveryBackupList() {
        val needed = openedNames(appSources()).map { "$it.xml" }.sorted()
        val missing = exclusionLists.flatMap { (listName, xmlPath) ->
            (needed - excludedPaths(listName, xmlPath, "sharedpref")).map { "MISSING $it in <$listName> of $xmlPath" }
        }
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }

    @Test
    fun everyExcludedPathIsAPrefsFileTheAppOpens() {
        val allowed = openedNames(appSources()).map { "$it.xml" }.toSet() + WHOLE_PREFS_FOLDER
        val stale = exclusionLists.flatMap { (listName, xmlPath) ->
            (excludedPaths(listName, xmlPath, "sharedpref") - allowed).sorted().map { "STALE $it in <$listName> of $xmlPath" }
        }
        assertTrue(stale.joinToString("\n"), stale.isEmpty())
    }

    @Test
    fun wholePrefsFolderIsExcludedFromEveryList() {
        val missing = listsMissing(WHOLE_PREFS_FOLDER, "sharedpref")
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }

    /** Android keeps WebView cookies and DOM storage in `app_webview`, in the app's data directory (domain `root`). */
    @Test
    fun webViewStorageIsExcludedFromEveryList() {
        val missing = listsMissing("app_webview", "root")
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }

    @Test
    fun manifestUsesTheBackupRules() {
        val missing = missingBackupAttributes(File(RepoRoot.find(), "app/src/main/AndroidManifest.xml").readText())
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }

    @Test
    fun manifestThatDoesNotUseTheBackupRulesIsReported() {
        fun manifest(attributes: String) =
            """<manifest xmlns:android="$ANDROID_NAMESPACE"><application $attributes/></manifest>"""
        val extraction = "android:dataExtractionRules=\"@xml/data_extraction_rules\""
        val fullBackup = "android:fullBackupContent=\"@xml/backup_rules\""

        assertEquals(emptyList<String>(), missingBackupAttributes(manifest("$extraction $fullBackup")))
        assertEquals(listOf("MISSING $extraction"), missingBackupAttributes(manifest(fullBackup)))
        assertEquals(listOf("MISSING $fullBackup"), missingBackupAttributes(manifest(extraction)))
        assertEquals(
            listOf("MISSING $extraction", "MISSING $fullBackup"),
            missingBackupAttributes(manifest("android:dataExtractionRules=\"@xml/other\" android:fullBackupContent=\"true\""))
        )
    }

    @Test
    fun scannerFindsTheKnownPrefsFiles() {
        val known = setOf(
            "weather_location_prefs",
            "weather_widget_prefs",
            "global_alert_cache_prefs",
            "alert_log_prefs",
            "eccc_memo_prefs"
        )
        val opened = openedNames(appSources())
        assertTrue("The scanner found no prefs file", opened.isNotEmpty())
        assertEquals("Known prefs files the scanner did not find", emptySet<String>(), known - opened)
    }

    @Test
    fun scannerReadsLiteralArgumentAcrossWhitespaceAndLineBreaks() {
        val source = """
            class A(context: Context) {
                val one = context.getSharedPreferences("one_prefs", Context.MODE_PRIVATE)
                val two = context.getSharedPreferences(
                    "two_prefs",
                    Context.MODE_PRIVATE
                )
                val three = context.getSharedPreferences( "three_prefs" , 0)
            }
        """.trimIndent()
        val calls = PrefsScanner.scan(mapOf("A.kt" to source))
        assertEquals(listOf("one_prefs", "two_prefs", "three_prefs"), calls.map { it.name })
        assertEquals(listOf(2, 3, 7), calls.map { it.line })
    }

    @Test
    fun scannerResolvesUnqualifiedConstantInItsOwnFile() {
        fun source(owner: String, value: String) = """
            object $owner {
                // const val PREFS_NAME = "old_prefs"
                private const val PREFS_NAME = "$value"
                fun open(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
        """.trimIndent()
        val calls = PrefsScanner.scan(mapOf("A.kt" to source("A", "a_prefs"), "B.kt" to source("B", "b_prefs")))
        assertEquals(listOf("A.kt" to "a_prefs", "B.kt" to "b_prefs"), calls.map { it.path to it.name })
    }

    @Test
    fun scannerResolvesQualifiedConstantInTheFileOfTheNamedObject() {
        val owner = """
            internal object Owner {
                internal const val PREFS_NAME: String = "owner_prefs"
            }
        """.trimIndent()
        val user = """
            object User {
                private const val PREFS_NAME = "user_prefs"
                fun short(context: Context) = context.getSharedPreferences(Owner.PREFS_NAME, 0)
                fun full(context: Context) = context.getSharedPreferences(
                    com.example.Owner.PREFS_NAME, 0)
            }
        """.trimIndent()
        val calls = PrefsScanner.scan(mapOf("User.kt" to user, "Owner.kt" to owner))
        assertEquals(listOf("owner_prefs", "owner_prefs"), calls.map { it.name })
    }

    @Test
    fun unresolvableArgumentFailsAndNamesFileAndLine() {
        val other = """
            object Other {
                const val OTHER_PREFS = "other_prefs"
            }
        """.trimIndent()
        val arguments = listOf(
            "name",                      // a variable
            "OTHER_PREFS",               // a constant of another file, without its qualifier
            "Missing.PREFS_NAME",        // an object that does not exist
            "\"prefs_\" + user",         // a concatenation
            "\"prefs_\$user\"",          // a string template
            "prefsName()"                // a function call
        )
        for (argument in arguments) {
            val source = "class A {\n    fun open(context: Context, name: String) =\n" +
                "        context.getSharedPreferences($argument, Context.MODE_PRIVATE)\n}\n"
            val error = assertThrows(argument, AssertionError::class.java) {
                openedNames(mapOf("dir/A.kt" to source, "dir/Other.kt" to other))
            }
            assertTrue("Message for $argument: ${error.message}", error.message.orEmpty().contains("dir/A.kt:3 "))
        }
    }
}
