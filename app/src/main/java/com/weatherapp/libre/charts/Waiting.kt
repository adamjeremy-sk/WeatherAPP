// How long the charts wait for an answer: the numbers of all their requests, and the one function that keeps to them.
package com.weatherapp.libre.charts

import com.weatherapp.libre.alerts.HttpStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.time.Duration

/** Measured on 2026-12-28 (docs/milestones/R9.2-prompt.md). Each is counted from the moment a request is really sent. */
internal object Waiting {
    /** Then a backup stands in: three of four answers are there by now, and the others can take long. */
    val BACKUP_AFTER: Duration = Duration.ofSeconds(3)

    /** Then a request is given up: what the airport service had not answered after 20 s ended with an error. */
    val GIVEN_UP_AFTER: Duration = Duration.ofSeconds(20)

    /** So long after a failure it is sent once more: a service that has just failed gets a moment. */
    val AGAIN_AFTER: Duration = Duration.ofSeconds(2)

    /** The archive reads ten years for one answer. */
    val ARCHIVE_GIVEN_UP_AFTER: Duration = Duration.ofSeconds(60)
}

/** How long one try may take, and how many there are: 42 s at most for an everyday request. */
internal enum class Patience(val limit: Duration, val tries: Int) {
    EVERYDAY(Waiting.GIVEN_UP_AFTER, 2),

    /** It weighs much for the service: another try is the user's, or that of the next visit. */
    ARCHIVE(Waiting.ARCHIVE_GIVEN_UP_AFTER, 1)
}

private const val REQUEST_TIMEOUT = 408

/** The service refused the question itself: the answer to the same one would be the same. */
private val IOException.isRefusal: Boolean get() = this is HttpStatusException && code in 400..499 && code != REQUEST_TIMEOUT

/** Where the requests to a service stand in line, if they do. */
internal interface Turn {
    suspend fun <T> take(send: suspend () -> T): T
}

private object AtOnce : Turn {
    override suspend fun <T> take(send: suspend () -> T): T = send()
}

/**
 * What [send] gives, by the clock. [onLate] is told once, when the first try has no answer in time or fails. Each try takes its
 * [turn]; the clock does not run while it waits for that. Throws what the last try threw.
 */
internal suspend fun <T> patiently(
    patience: Patience,
    onLate: () -> Unit = {},
    turn: Turn = AtOnce,
    send: suspend () -> T
): T {
    val lateness = Lateness(onLate)
    repeat(patience.tries - 1) {
        try {
            return turn.take { oneTry(patience.limit, lateness, send) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            lateness.tell()
            if (e.isRefusal) throw e
        } catch (e: RuntimeException) {
            // An answer that broke off or is not what the service documents
            lateness.tell()
        }
        delay(Waiting.AGAIN_AFTER.toMillis())
    }
    return turn.take { oneTry(patience.limit, lateness, send) }
}

/** Tells once that a request is late. */
private class Lateness(private val onLate: () -> Unit) {
    private var isTold = false

    fun tell() {
        if (!isTold) onLate()
        isTold = true
    }
}

private class Answer<T>(val value: T)

private suspend fun <T> oneTry(limit: Duration, lateness: Lateness, send: suspend () -> T): T = coroutineScope {
    val watch = launch {
        delay(Waiting.BACKUP_AFTER.toMillis())
        lateness.tell()
    }
    try {
        val answer = withTimeoutOrNull(limit.toMillis()) { Answer(send()) } ?: throw IOException("No answer in time")
        answer.value
    } finally {
        watch.cancel()
    }
}
