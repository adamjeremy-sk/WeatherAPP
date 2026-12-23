// Rail test: fails when main code has a suspending Retrofit interface and the R8 rules do not keep the generic types it needs.
package com.weatherapp.libre.rails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Retrofit reads what a suspend function returns from the type argument of its Continuation parameter. Without these
 * rules R8 removes that type argument, and every call fails, in release builds only: no other unit test can see it.
 */
class RetrofitR8RulesTest {

    @Test
    fun rulesKeepTheTypesOfSuspendingRetrofitInterfaces() {
        val root = RepoRoot.find()
        val sources = File(root, "app/src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Only ${sources.size} files scanned", sources.size >= 50)
        val interfaces = sources.filter { hasSuspendingRetrofitCall(it.readText()) }.map { it.relativeTo(root).invariantSeparatorsPath }
        if (interfaces.isEmpty()) return

        assertEquals(
            "app/proguard-rules.pro needs a -keep rule (allowoptimization,allowshrinking,allowobfuscation will do) for these classes, because of $interfaces",
            emptyList<String>(),
            missingClasses(File(root, "app/proguard-rules.pro").readText())
        )
    }

    @Test
    fun theMeteoGateInterfaceIsRecognized() {
        val file = File(RepoRoot.find(), "app/src/main/java/com/weatherapp/libre/alerts/providers/meteoalarm/MeteoGateClient.kt")
        assertTrue(hasSuspendingRetrofitCall(file.readText()))
    }

    @Test
    fun onlyASuspendFunctionWithARetrofitAnnotationCounts() {
        assertTrue(hasSuspendingRetrofitCall("import retrofit2.http.GET\ninterface A {\n    @GET(\"x\")\n    suspend fun a(@Url url: String): B\n}"))
        assertFalse(hasSuspendingRetrofitCall("import retrofit2.http.GET\ninterface A {\n    @GET(\"x\")\n    fun a(): Call<B>\n}"))
        assertFalse(hasSuspendingRetrofitCall("interface A {\n    suspend fun a(): B\n}"))
    }

    @Test
    fun rulesThatDoNotKeepTheClassAreReported() {
        val both = "-keep class kotlin.coroutines.Continuation\n-keep,allowobfuscation class retrofit2.Response\n"
        assertEquals(emptyList<String>(), missingClasses(both))
        assertEquals(listOf("retrofit2.Response"), missingClasses(both.replace("-keep,allowobfuscation", "# -keep")))
        assertEquals(listOf("retrofit2.Response"), missingClasses(both.replace("retrofit2.Response", "retrofit2.ResponseBody")))
        assertEquals(NEEDED, missingClasses(both.replace("-keep", "-keepclassmembers")))
        assertEquals(NEEDED, missingClasses("-dontwarn retrofit2.**\n"))
    }

    private fun hasSuspendingRetrofitCall(source: String): Boolean =
        source.contains("import retrofit2.http.") && Regex("""\bsuspend\s+fun\b""").containsMatchIn(source)

    /** The needed classes that no active -keep rule names; -keepclassmembers does not keep a class's generic types. */
    private fun missingClasses(rules: String): List<String> {
        val kept = KEEP_RULE.findAll(rules).map { it.groupValues[1] }.toSet()
        return NEEDED.filter { it !in kept }
    }

    private companion object {
        val NEEDED = listOf("kotlin.coroutines.Continuation", "retrofit2.Response")
        val KEEP_RULE = Regex("""^[ \t]*-keep(?:,\w+)*[ \t]+(?:class|interface)[ \t]+([\w.$]+)""", RegexOption.MULTILINE)
    }
}
