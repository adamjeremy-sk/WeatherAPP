// Shifts the clock of the test process alone; Gradle itself keeps the real time, else it cleans its cache as if months had passed.
val at = System.getenv("TEST_TIME"); val zone = System.getenv("TEST_TZ")
if (at != null) allprojects { tasks.withType<Test>().configureEach {
    environment("LD_PRELOAD", "/home/claude/faketime/libfaketime/vendor/libfaketime/src/libfaketime.so.1")
    environment("FAKETIME", "@$at"); environment("FAKETIME_DONT_FAKE_MONOTONIC", "1"); environment("TZ", zone ?: "UTC")
    outputs.upToDateWhen { false }
} }
