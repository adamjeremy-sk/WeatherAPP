// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.spotless)
}

// The formatter (docs/AGENTS.md rule 19). It runs only when asked: `spotlessCheck` (CI) and `spotlessApply`.
spotless {
    // Keep it out of `check`.
    isEnforceCheck = false
    lineEndings = com.diffplug.spotless.LineEnding.UNIX
    // Spotless reads .editorconfig while Gradle configures. Read here too, it counts as an input of the
    // configuration cache; without this line an edited rule goes unnoticed until the cache is dropped.
    // A running Gradle daemon still keeps the rules it read first: `./gradlew --stop` after an edit.
    providers.fileContents(layout.projectDirectory.file(".editorconfig")).asText.get()

    // Protected files: their hashes are in config/protected.sha256.
    val protectedFolders = listOf("**/lunar/**", "**/solar/**", "**/golden/**")
    val ktlintVersion = libs.versions.ktlint.get()

    kotlin {
        target("app/src/**/*.kt", "theme-engine/src/**/*.kt")
        targetExclude(protectedFolders)
        ktlint(ktlintVersion)
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts", "theme-engine/*.gradle.kts")
        ktlint(ktlintVersion)
    }
}
