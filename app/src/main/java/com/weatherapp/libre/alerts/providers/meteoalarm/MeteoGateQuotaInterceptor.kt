// Sends a MeteoGate request without the key, and once more with it when the service refuses the first.
package com.weatherapp.libre.alerts.providers.meteoalarm

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.math.ceil

/** Marks a request that may carry the key; [MeteoGateHeaderInterceptor] then decides on every hop whether it does. */
internal object MeteoGateUseKey

/** An application interceptor: only those may send a request twice. Requests to other hosts pass unchanged. */
internal class MeteoGateQuotaInterceptor(private val allowance: MeteoGateAllowance) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!isMeteoGate(request.url)) return chain.proceed(request)

        val tried = mutableSetOf<MeteoGateAllowance.Next>()
        var refused: Response? = null
        while (true) {
            val next = allowance.next()
            // Used up on both ways the answer is 429, also when the last one was that the key is not valid.
            if (next == MeteoGateAllowance.Next.NOT_NOW && refused?.code != HTTP_TOO_MANY_REQUESTS) {
                refused?.close()
                return refusal(chain)
            }
            // Each way is tried once.
            if (refused != null && (next == MeteoGateAllowance.Next.NOT_NOW || !tried.add(next))) return refused
            tried.add(next)
            refused?.close()
            val withKey = next == MeteoGateAllowance.Next.WITH_KEY
            val sent = if (withKey) request.newBuilder().tag(MeteoGateUseKey::class.java, MeteoGateUseKey).build() else request
            val response = chain.proceed(sent)
            if (!noteRefusal(response, withKey)) return response
            refused = response
        }
    }

    /** Tells the allowance when the service refused the request; false when it did not. */
    private fun noteRefusal(response: Response, withKey: Boolean): Boolean {
        if (!isMeteoGate(response.request.url)) return false
        when (response.code) {
            HTTP_TOO_MANY_REQUESTS -> waitMillis(response).let { if (withKey) allowance.keyIsUsedUpFor(it) else allowance.freeIsUsedUpFor(it) }
            in NOT_ALLOWED -> if (withKey) allowance.keyIsRejected() else allowance.freeIsRefused()
            else -> return false
        }
        return true
    }

    /** The answer the service would give, without asking it. */
    private fun refusal(chain: Interceptor.Chain): Response = Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(HTTP_TOO_MANY_REQUESTS)
        .message("Request allowance used up")
        .body("".toResponseBody(null))
        .build()

    /** Seconds in X-RateLimit-Reset, the largest when there are several limits; else in Retry-After; else 15 minutes. */
    private fun waitMillis(response: Response): Long {
        val seconds = largestSeconds(response.headers("X-RateLimit-Reset"))
            ?: largestSeconds(response.headers("Retry-After"))
            ?: return DEFAULT_WAIT_MILLIS
        return ceil(seconds * 1000).toLong()
    }

    private fun largestSeconds(values: List<String>): Double? =
        values.flatMap { it.split(',') }.mapNotNull { it.trim().toDoubleOrNull() }.filter { it.isFinite() && it > 0 }.maxOrNull()

    companion object {
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private val NOT_ALLOWED = setOf(401, 403)
        private const val DEFAULT_WAIT_MILLIS = 15 * 60_000L

        /** True for the only address that the key may be sent to. */
        fun isMeteoGate(url: HttpUrl): Boolean = url.scheme == "https" && url.host == "api.meteogate.eu"
    }
}
