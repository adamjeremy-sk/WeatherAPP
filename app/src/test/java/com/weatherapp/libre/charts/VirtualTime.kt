// Test helper: a time that passes only when nothing is left to do now, for coroutines and for the answers of made-up services.
package com.weatherapp.libre.charts

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.async
import java.util.PriorityQueue
import kotlin.coroutines.CoroutineContext

/** Whose time the answers take. [after] gives what takes the plan back. */
interface TestTime {
    val dispatcher: CoroutineDispatcher
    val elapsedMillis: Long
    fun after(millis: Long, block: () -> Unit): () -> Unit
}

/** For tests of the data alone: a minute passes at once. */
@OptIn(InternalCoroutinesApi::class, ExperimentalCoroutinesApi::class)
class VirtualTime : CoroutineDispatcher(), Delay, TestTime {

    private class Timer(val due: Long, val order: Long, val block: () -> Unit)

    private val ready = ArrayDeque<Runnable>()
    private val timers = PriorityQueue<Timer>(compareBy<Timer> { it.due }.thenBy { it.order })
    private var count = 0L

    override val dispatcher: CoroutineDispatcher get() = this
    override var elapsedMillis = 0L
        private set

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        ready.addLast(block)
    }

    override fun after(millis: Long, block: () -> Unit): () -> Unit {
        val timer = Timer(elapsedMillis + millis, count++, block)
        timers.add(timer)
        return { timers.remove(timer) }
    }

    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle {
        val cancel = after(timeMillis) { block.run() }
        return DisposableHandle { cancel() }
    }

    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        val cancel = after(timeMillis) { continuation.resumeWith(Result.success(Unit)) }
        continuation.invokeOnCancellation { cancel() }
    }

    /** Does what is to be done now, else goes to the next thing that is planned; false when there is nothing any more or it is after [until]. */
    private fun step(until: Long): Boolean {
        val now = ready.removeFirstOrNull()
        if (now != null) {
            now.run()
            return true
        }
        val next = timers.peek()?.takeIf { it.due <= until } ?: return false
        timers.remove(next)
        elapsedMillis = maxOf(elapsedMillis, next.due)
        next.block()
        return true
    }

    /** Runs [block] to its end. */
    fun <T> run(block: suspend CoroutineScope.() -> T): T {
        val result = CoroutineScope(this).async(block = block)
        while (!result.isCompleted) check(step(Long.MAX_VALUE)) { "Everybody waits for something that does not come" }
        return result.getCompleted()
    }

    /** Lets the time pass up to [millis] from the beginning. */
    fun goTo(millis: Long) {
        while (step(millis)) Unit
        elapsedMillis = maxOf(elapsedMillis, millis)
    }
}

/** For tests of the screen: the time of Android's main thread, which Robolectric moves. */
class MainThreadTime : TestTime {
    private val handler = Handler(Looper.getMainLooper())
    private val start = SystemClock.uptimeMillis()

    override val dispatcher: CoroutineDispatcher get() = Dispatchers.Main
    override val elapsedMillis: Long get() = SystemClock.uptimeMillis() - start

    override fun after(millis: Long, block: () -> Unit): () -> Unit {
        val post = Runnable(block)
        handler.postDelayed(post, millis)
        return { handler.removeCallbacks(post) }
    }
}
