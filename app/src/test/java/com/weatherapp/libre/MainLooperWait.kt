// Test helper: waits on the main thread for work that ends on another one.
package com.weatherapp.libre

import android.os.Looper
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** Runs what is posted to the main thread, delays included, until [isDone]; fails after 30 seconds. */
fun idleMainLooperUntil(isDone: () -> Boolean) {
    val deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos()
    while (true) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        if (isDone()) return
        check(System.nanoTime() < deadline) { "still not done after 30 seconds" }
        Thread.sleep(10)
    }
}
