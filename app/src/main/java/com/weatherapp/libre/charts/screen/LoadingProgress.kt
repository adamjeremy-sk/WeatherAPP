// What the bar of the charts says: how many requests are done, or, when only the 30-year averages are missing, how long they still take.
package com.weatherapp.libre.charts.screen

import android.content.Context
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.Expected
import java.time.Duration
import java.time.Instant

/** A bar filled by [share], with the [words] beside it. [isCountdown]: it goes on with the time. */
class BarState(val share: Float, val words: String, val isCountdown: Boolean = false)

/** The share of one loading never goes back, also when a request is added to it. */
class LoadingProgress(private val context: Context) {

    private var of: Any? = null
    private var highest = 0f

    /**
     * [view]: what is waited for in it are the requests of [count], and after them the [averages], if it shows them. Null when nothing
     * is on its way.
     */
    fun state(view: Any, count: StepCount?, averages: Expected?, now: Instant): BarState? = when {
        count != null -> BarState(forward(view, count.done.toFloat() / count.total), context.getString(R.string.chart_progress_count, count.done, count.total))
        averages != null -> countdown(averages, now)
        else -> null.also { of = null }
    }

    private fun countdown(averages: Expected, now: Instant): BarState {
        val left = Duration.between(now, averages.at)
        val all = Duration.between(averages.since, averages.at).toMillis()
        val share = if (all <= 0 || left <= Duration.ZERO) 1f else 1 - left.toMillis().toFloat() / all
        return BarState(forward(averages.since, share), wordsFor(left), isCountdown = true)
    }

    /** Seconds are counted up, so that "0 s" is never said. */
    private fun wordsFor(left: Duration): String {
        val seconds = (left.toMillis() + 999) / 1000
        return when {
            seconds <= 0 -> context.getString(R.string.chart_averages_almost)
            seconds < 60 -> context.getString(R.string.chart_averages_seconds, seconds)
            else -> context.getString(R.string.chart_averages_minutes, seconds / 60, seconds % 60)
        }
    }

    private fun forward(what: Any, share: Float): Float {
        if (of != what) highest = 0f
        of = what
        highest = maxOf(highest, share.coerceIn(0f, 1f))
        return highest
    }
}
