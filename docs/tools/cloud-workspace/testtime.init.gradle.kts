// Shifts the clock of the test process alone; Gradle itself keeps the real time, else it cleans its cache as if months had passed.
val shift: String? = System.getenv("TEST_CLOCK_SHIFT")
if (shift != null) allprojects { tasks.withType<Test>().configureEach {
    environment("LD_PRELOAD", "/home/claude/testtime.so"); environment("CLOCK_SHIFT", shift)
    environment("TZ", System.getenv("TEST_TZ") ?: "UTC")
    outputs.upToDateWhen { false }
} }
