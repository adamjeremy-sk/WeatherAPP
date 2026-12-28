// The moment that the front page shows when it is not now: a day that plays in 20 seconds, or a moment chosen with the bar.
package com.weatherapp.libre

import android.os.SystemClock
import android.view.View

/**
 * [view] gives the frames. [clock] is the time now, in milliseconds. [onChange] is told each time that [state] or [momentMillis] has changed.
 */
class DayPlayer(private val view: View, private val clock: () -> Long = System::currentTimeMillis, private val onChange: () -> Unit) {

    enum class State { NOW, PLAYING, STANDING }

    var state = State.NOW
        private set

    /** The present when the page left it: the beginning of the bar. The day goes on from there for 24 hours. */
    private var startMillis = 0L

    /** What the globe shows; without a meaning at [State.NOW]. */
    var momentMillis = 0L
        private set

    val isNow: Boolean get() = state == State.NOW

    /** How far [momentMillis] is from the beginning, from 0 to [DAY_MINUTES]. */
    val minutes: Int get() = if (isNow) 0 else ((momentMillis - startMillis) / MINUTE).toInt()

    /** What the texts show: a moment of whole five minutes, so that they can be read while the day plays. */
    val shownMillis: Long get() = momentMillis - Math.floorMod(momentMillis, STEP)

    private var playedFrom = 0L
    private var playedSince = 0L

    private val frame = object : Runnable {
        override fun run() {
            momentMillis = playedFrom + (SystemClock.uptimeMillis() - playedSince) * DAY / PLAY_MILLIS
            goOn(this) { view.postOnAnimation(it) }
        }
    }

    /** With reduced motion nothing glides: an hour at a time, one a second. */
    private val hour = object : Runnable {
        override fun run() {
            momentMillis += HOUR
            goOn(this) { view.postDelayed(it, 1000) }
        }
    }

    private fun goOn(step: Runnable, postAgain: (Runnable) -> Unit) {
        if (momentMillis > startMillis + DAY) return backToNow()
        onChange()
        if (state == State.PLAYING) postAgain(step)
    }

    /** From now, or from where the bar stands; from its end it begins again. */
    fun play() {
        if (state == State.PLAYING) return
        if (isNow || momentMillis > startMillis + DAY - STEP) leaveNow()
        state = State.PLAYING
        playedFrom = momentMillis
        playedSince = SystemClock.uptimeMillis()
        (if (ExpandCollapseHelper.isReducedMotionEnabled(view.context)) hour else frame).run()
    }

    fun pause() {
        if (state != State.PLAYING) return
        stop()
        state = State.STANDING
        momentMillis = maxOf(shownMillis, startMillis)
        onChange()
    }

    /** The bar was moved to [minutes] from its beginning, which is now. */
    fun moveTo(minutes: Int) {
        if (minutes <= 0) return backToNow()
        stop()
        if (isNow) leaveNow()
        state = State.STANDING
        momentMillis = startMillis + minutes.coerceAtMost(DAY_MINUTES) * MINUTE
        momentMillis = maxOf(shownMillis, startMillis)
        onChange()
    }

    fun backToNow() {
        if (isNow) return
        reset()
        onChange()
    }

    /** As [backToNow] for one who draws the present anyway, and so is not told. */
    fun reset() {
        stop()
        state = State.NOW
    }

    private fun leaveNow() {
        startMillis = clock()
        momentMillis = startMillis
    }

    private fun stop() {
        view.removeCallbacks(frame)
        view.removeCallbacks(hour)
    }

    companion object {
        const val DAY_MINUTES = 24 * 60
        const val PLAY_MILLIS = 20_000L
        private const val MINUTE = 60_000L
        private const val STEP = 5 * MINUTE
        private const val HOUR = 60 * MINUTE
        private const val DAY = DAY_MINUTES * MINUTE
    }
}
