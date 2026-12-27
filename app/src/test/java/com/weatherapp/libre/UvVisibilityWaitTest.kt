// Tests that a forecast waits 4 s and no longer for its UV index and visibility, on a clock that only the test moves.
package com.weatherapp.libre

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

@OptIn(InternalCoroutinesApi::class)
private class TestClock : CoroutineDispatcher(), Delay {
    private class Timer(val due: Long, val block: Runnable)

    private var now = 0L
    private val timers = CopyOnWriteArrayList<Timer>()

    /** The times still to wait of all who wait on this clock. */
    val waiting: List<Long> get() = timers.map { it.due - now }

    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()

    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle {
        val timer = Timer(now + timeMillis, block)
        timers.add(timer)
        return DisposableHandle { timers.remove(timer) }
    }

    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        invokeOnTimeout(timeMillis, { continuation.resumeWith(Result.success(Unit)) }, continuation.context)
    }

    fun advance(millis: Long) {
        now += millis
        timers.filter { it.due <= now }.forEach {
            timers.remove(it)
            it.block.run()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UvVisibilityWaitTest {

    private val clock = TestClock()
    private val release = CountDownLatch(1)

    /** The request of UV index and visibility gets no answer until the test ends. */
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val url = chain.request().url
        val body = when {
            url.host == "air-quality-api.open-meteo.com" -> "{}"
            url.queryParameter("current") == "visibility,uv_index" -> {
                release.await(30, TimeUnit.SECONDS)
                recorded("best_match_gap")
            }
            else -> recorded("gem_global")
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(200).message("OK").body(body.toResponseBody(null)).build()
    }.build()

    private fun recorded(name: String): String =
        javaClass.getResourceAsStream("/open-meteo/r7/$name.json")!!.bufferedReader().use { it.readText() }

    @After
    fun letGo() = release.countDown()

    private fun awaitTheTimer() {
        repeat(2000) {
            if (clock.waiting.isNotEmpty()) return
            Thread.sleep(5)
        }
        throw AssertionError("Nothing waits on the clock")
    }

    @Test
    fun theForecastIsGivenFourSecondsAfterTheMainAnswerWithoutTheTwoValues() = runBlocking {
        val repository = WeatherRepository(client, clock)
        val forecast = async(Dispatchers.Default) { repository.getWeatherForecast(50.45, -104.62, ForecastModel.GEM) }
        awaitTheTimer()
        assertEquals(listOf(4_000L), clock.waiting)

        clock.advance(3_999)
        Thread.sleep(100)
        assertFalse(forecast.isCompleted)
        clock.advance(1)

        val response = withTimeout(10_000) { forecast.await() }.getOrThrow()
        assertNull(response.current!!.uvIndex)
        assertNull(response.current!!.visibilityMeters)
        assertNull(response.filledFromBestMatch)
    }

    @Test
    fun aCancelledLoadEndsAsCancelledAndKeepsNoForecast() = runBlocking {
        val repository = WeatherRepository(client, clock)
        var returned = false
        val forecast = async(Dispatchers.Default) {
            repository.getWeatherForecast(50.45, -104.62, ForecastModel.GEM)
            returned = true
        }
        awaitTheTimer()

        withTimeout(10_000) { forecast.cancelAndJoin() }

        assertTrue(forecast.isCancelled)
        assertFalse(returned)
        assertTrue(clock.waiting.isEmpty())
    }
}
