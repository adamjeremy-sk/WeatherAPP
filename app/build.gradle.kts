import java.util.Properties

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val meteoGateApiKey: String = localProperties.getProperty("METEOGATE_API_KEY")
    ?: (project.findProperty("METEOGATE_API_KEY") as String? ?: "")

val releaseStoreFile = localProperties.getProperty("RELEASE_STORE_FILE") ?: System.getenv("RELEASE_STORE_FILE")
val releaseStorePassword = localProperties.getProperty("RELEASE_STORE_PASSWORD") ?: System.getenv("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS") ?: System.getenv("RELEASE_KEY_ALIAS")
val releaseKeyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD") ?: System.getenv("RELEASE_KEY_PASSWORD")

/**
 * RELEASE SIGNING FALLBACK (Fixlist M-2: Resolved by Design)
 *
 * If the release keystore properties are not provided (e.g., in CI environments
 * or by collaborators building from source), the release build intentionally
 * falls back to the debug signing configuration.
 *
 * Rationale: Hard-failing the build when the keystore is missing breaks automated
 * CI pipelines (which need to run `assembleRelease` to verify R8/ProGuard rules)
 * and prevents open-source contributors from generating release-variant APKs.
 *
 * WARNING: A release build signed with the debug key CANNOT be uploaded to the
 * Google Play Console. To build a true production release, ensure the keystore
 * properties are populated in `local.properties` or passed via environment variables.
 */
val hasReleaseKeystore = releaseStoreFile != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null

plugins {
    alias(libs.plugins.android.application)
}

/** The languages of the app: English, and one for each values folder with a strings.xml, in the form of that folder's name. */
val appLanguages: List<String> = listOf("en") + file("src/main/res").listFiles().orEmpty()
    .filter { it.name.startsWith("values-") && File(it, "strings.xml").isFile }.map { it.name.removePrefix("values-") }.sorted()

/** What the libraries have for the countries of these languages, such as Material's texts for French Canada. */
val libraryRegions = listOf("en-rAU", "en-rCA", "en-rGB", "en-rIN", "es-rUS", "fr-rCA", "pt-rBR", "pt-rPT")

android {
    namespace = "com.weatherapp.libre"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.weatherapp.libre"
        minSdk = 33
        targetSdk = 37
        versionCode = 35
        versionName = "1.0.0"

        buildConfigField("String", "METEOGATE_API_KEY", "\"$meteoGateApiKey\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // Texts of the libraries only in the app's languages, so that no screen mixes two and Android does not take one of theirs for the app's.
        localeFilters += appLanguages + libraryRegions.filter { it.substringBefore('-') in appLanguages }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // A test build sits on the phone beside the app from Google Play, with a name and data of its own.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKeystore) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":theme-engine"))
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.app.update.ktx)
    debugImplementation(libs.leakcanary)

    testImplementation(libs.junit)
    testImplementation(libs.xmlpull)
    testImplementation(libs.xpp3)
    testImplementation(libs.kxml2)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}

abstract class VerifyEdgeToEdgeTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val srcDir: DirectoryProperty

    @TaskAction
    fun verify() {
        val bannedKotlin = listOf(
            "statusBarColor",
            "navigationBarColor",
            "setStatusBarColor",
            "setNavigationBarColor",
            "systemUiVisibility",
            "SYSTEM_UI_FLAG",
            "FLAG_TRANSLUCENT_STATUS",
            "FLAG_TRANSLUCENT_NAVIGATION",
            "FLAG_FULLSCREEN"
        )
        val bannedXml = listOf(
            "android:statusBarColor",
            "android:navigationBarColor",
            "android:windowLightStatusBar",
            "android:windowLightNavigationBar",
            "android:windowTranslucentStatus",
            "android:windowTranslucentNavigation"
        )

        var violations = 0
        val dir = srcDir.get().asFile

        if (dir.exists()) {
            dir.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }.forEach { file ->
                val bannedList = if (file.extension == "kt") bannedKotlin else bannedXml
                file.useLines { lines ->
                    lines.forEachIndexed { index, line ->
                        bannedList.forEach { banned ->
                            if (line.contains(banned)) {
                                logger.error("Edge-to-Edge Violation [${file.path}:${index + 1}]: '$line'")
                                violations++
                            }
                        }
                    }
                }
            }
        }

        if (violations > 0) {
            throw GradleException("Edge-to-Edge compliance check failed with $violations violation(s).")
        } else {
            logger.lifecycle("Edge-to-Edge compliance check passed cleanly. 0 violations found.")
        }
    }
}

tasks.register<VerifyEdgeToEdgeTask>("verifyEdgeToEdge") {
    group = "verification"
    description = "Enforces Edge-to-Edge compliance by scanning source code for forbidden deprecated APIs."
    srcDir.set(layout.projectDirectory.dir("src/main"))
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn("verifyEdgeToEdge")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "1g" // For each process: screens that older tests leave open fill Gradle's default of 512 MB.
    // How many test processes run at once: testForks in the computer's own ~/.gradle/gradle.properties. Without it, one.
    maxParallelForks = providers.gradleProperty("testForks").map { it.toInt() }.getOrElse(1)
    inputs.files(
        rootProject.file("config/protected.sha256"),
        rootProject.file("app/proguard-rules.pro"),
        rootProject.file("config/size-baseline.txt"),
        rootProject.file("config/hex-baseline.txt"), rootProject.file("config/catch-baseline.txt"),
        rootProject.file("config/text-baseline.txt")
    ).withPropertyName("railsConfig")
    // Rail tests read these; the release variant's sources are not compiled for a debug test run.
    inputs.files(
        fileTree("src/debug"), fileTree("src/release")
    ).withPropertyName("variantSources")
    inputs.files(
        rootProject.fileTree("website"), fileTree("src/main/assets/pages")
    ).withPropertyName("websitePages")
    // Only the names of the files in the root, for WebsitePrivacyTest and RootFilesTest. RootFilesTest reads git's index:
    // adding a file that already lies there to git changes no name, so it does not run the tests again.
    inputs.property(
        "rootFileNames",
        rootProject.projectDir.listFiles { file -> file.isFile }.orEmpty().map { it.name }
            .filterNot { it in setOf("local.properties", "keystore.properties") || it.endsWith(".jks") || it.endsWith(".keystore") }.sorted()
    )
    inputs.files(
        rootProject.fileTree("docs/sources/meeus-ch47")
    ).withPropertyName("moonTables")
    inputs.files(
        rootProject.file("docs/sources/r2-reference/leap-seconds.list")
    ).withPropertyName("leapSeconds")
    inputs.files(
        rootProject.fileTree("docs/sources/nws-2026-12-24")
    ).withPropertyName("nwsRecordings")
}
