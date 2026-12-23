// Tests the one way to make a request: a broken body, cancelling, closing, and the connections the app's clients share.
package com.weatherapp.libre.net

import com.weatherapp.libre.WeatherRepository
import com.weatherapp.libre.alerts.providers.EcccProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HttpCallTest {

    /** A body that records being closed; a broken one breaks off while it is read. */
    private class FakeBody(private val broken: Boolean) : ResponseBody() {
        @Volatile
        var closed = false

        private val source = object : Source {
            private val bytes = Buffer().writeUtf8("body")
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (broken) throw IOException("unexpected end of stream")
                return bytes.read(sink, byteCount)
            }
            override fun timeout(): Timeout = Timeout.NONE
            override fun close() {
                closed = true
            }
        }.buffer()

        override fun contentType(): MediaType? = null
        override fun contentLength(): Long = -1
        override fun source(): BufferedSource = source
    }

    private fun answering(body: ResponseBody, before: () -> Unit = {}): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            before()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body).build()
        }).build()

    @Test
    fun aForecastSearchWithABodyThatBreaksOffFails() = runBlocking {
        val repository = WeatherRepository(answering(FakeBody(broken = true)))

        // Without an answer the search would wait for ever: the time limit turns that into a failure of the test.
        val result = withTimeout(5_000) { repository.searchLocations("Laval") }

        assertTrue(result.exceptionOrNull() is IOException)
    }

    private fun OkHttpClient.call() = newCall(Request.Builder().url("https://example.invalid/").build())

    @Test
    fun theAnswerIsReadAndThenClosed() = runBlocking {
        val body = FakeBody(broken = false)

        val read = answering(body).call().await { it.body!!.string() }

        assertEquals("body", read)
        assertTrue(body.closed)
    }

    @Test
    fun aBodyThatBreaksOffThrowsItsErrorAndIsClosed() {
        val body = FakeBody(broken = true)

        val error = assertThrows(IOException::class.java) {
            runBlocking { withTimeout(5_000) { answering(body).call().await { it.body!!.string() } } }
        }

        assertEquals("unexpected end of stream", error.message)
        assertTrue(body.closed)
    }

    @Test
    fun anAnswerThatTheReaderRefusesIsClosed() {
        val body = FakeBody(broken = false)

        assertThrows(IllegalStateException::class.java) {
            runBlocking { answering(body).call().await<Unit> { error("refused") } }
        }

        assertTrue(body.closed)
    }

    @Test
    fun cancellingTheCoroutineCancelsTheCallAndClosesALateAnswer() = runBlocking {
        val asked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val body = FakeBody(broken = false)
        val client = answering(body) {
            asked.countDown()
            release.await(10, TimeUnit.SECONDS)
        }
        val call = client.call()
        var read = false
        val waiting = launch(Dispatchers.IO) { call.await { read = true } }
        assertTrue(asked.await(10, TimeUnit.SECONDS))

        waiting.cancelAndJoin()
        assertTrue(call.isCanceled())
        release.countDown()
        client.dispatcher.executorService.shutdown()
        assertTrue(client.dispatcher.executorService.awaitTermination(10, TimeUnit.SECONDS))

        assertEquals(false, read)
        assertTrue(body.closed)
    }

    @Test
    fun anErrorOfTheReaderAfterCancellingIsNotThrownOnTheClientsThread() = runBlocking {
        val reading = CountDownLatch(1)
        val release = CountDownLatch(1)
        val body = FakeBody(broken = false)
        val client = answering(body)
        val uncaught = mutableListOf<Throwable>()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, error -> synchronized(uncaught) { uncaught.add(error) } }
        try {
            val waiting = launch(Dispatchers.IO) {
                client.call().await<Unit> {
                    reading.countDown()
                    release.await(10, TimeUnit.SECONDS)
                    error("broke off")
                }
            }
            assertTrue(reading.await(10, TimeUnit.SECONDS))

            waiting.cancelAndJoin()
            release.countDown()
            client.dispatcher.executorService.shutdown()
            assertTrue(client.dispatcher.executorService.awaitTermination(10, TimeUnit.SECONDS))
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }

        assertEquals(emptyList<Throwable>(), uncaught)
        assertTrue(body.closed)
    }

    @Test
    fun forecastsAndCanadianAlertsShareOneConnectionPoolAndMeteoGateStaysApart() {
        fun clientOf(owner: Any, field: String): OkHttpClient =
            owner.javaClass.getDeclaredField(field).apply { isAccessible = true }.get(owner) as OkHttpClient
        val forecasts = clientOf(WeatherRepository(), "client")
        val alerts = clientOf(EcccProvider(), "httpClient")

        assertSame(sharedHttpClient.connectionPool, forecasts.connectionPool)
        assertSame(sharedHttpClient.connectionPool, alerts.connectionPool)
        assertEquals(15_000, forecasts.connectTimeoutMillis)
        assertEquals(15_000, forecasts.readTimeoutMillis)
        assertEquals(0, forecasts.callTimeoutMillis)
        assertEquals(60_000, alerts.callTimeoutMillis)
        assertTrue(sharedHttpClient.interceptors.isEmpty() && sharedHttpClient.networkInterceptors.isEmpty())
        assertNotSame(sharedHttpClient.connectionPool, MeteoGateClient.okHttpClient.connectionPool)
    }
}
