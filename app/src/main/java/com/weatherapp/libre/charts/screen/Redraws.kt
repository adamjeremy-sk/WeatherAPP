// Keeps the drawing of the charts calm while answers come: at most four times a second, and once more for the last one.
package com.weatherapp.libre.charts.screen

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Redraws(private val scope: CoroutineScope, private val draw: () -> Unit) {

    private var drawnAt = -GAP_MILLIS
    private var waiting: Job? = null

    /** Something has come: it is drawn now, or as soon as the last drawing is long enough ago. */
    fun request() {
        if (waiting != null) return
        val wait = drawnAt + GAP_MILLIS - SystemClock.uptimeMillis()
        if (wait <= 0) return now()
        waiting = scope.launch {
            delay(wait)
            waiting = null
            now()
        }
    }

    /** For what the user does. */
    fun now() {
        waiting?.cancel()
        waiting = null
        drawnAt = SystemClock.uptimeMillis()
        draw()
    }

    internal companion object {
        const val GAP_MILLIS = 250L
    }
}
