// How the app makes its own HTTP requests: the client they share, and the one way to wait for a call in a coroutine.
package com.weatherapp.libre.net

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resumeWithException

/**
 * The base of the app's clients, for one connection pool. It has no interceptors and no key: each user sets its own
 * time limits with newBuilder(). MeteoGate has a client of its own.
 */
val sharedHttpClient: OkHttpClient by lazy { OkHttpClient() }

/**
 * Makes the call and returns what [read] makes of the answer. What [read] throws is thrown here, so a body that
 * breaks off ends with its error. The response is always closed, and cancelling the coroutine cancels the call.
 */
suspend fun <T> Call.await(read: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            // The caller goes on only after the response is closed.
            val result = response.use { if (continuation.isActive) runCatching { read(it) } else null }
            if (result != null) continuation.resumeWith(result)
        }

        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }
    })
}
