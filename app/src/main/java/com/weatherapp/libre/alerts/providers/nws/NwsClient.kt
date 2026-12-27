// Asks the U.S. National Weather Service for the alerts of a place.
package com.weatherapp.libre.alerts.providers.nws

import com.weatherapp.libre.BuildConfig
import com.weatherapp.libre.alerts.HttpStatusException
import com.weatherapp.libre.net.await
import com.weatherapp.libre.net.sharedHttpClient
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

internal class NwsClient(private val httpClient: OkHttpClient) {

    /**
     * What the service lists for a place now; throws an [IOException] for any answer but a list of alerts. With [isFresh], caches on the way are
     * asked not to give an answer that they kept.
     */
    suspend fun listing(latitude: Double, longitude: Double, isFresh: Boolean = false): NwsListing {
        // Four decimals are what the service works with; more lead to a redirect.
        val address = String.format(Locale.US, "https://$HOST/alerts/active?point=%.4f,%.4f", latitude, longitude)
        val request = identified(address).newBuilder().header("Accept", "application/geo+json")
            .apply { if (isFresh) header("Cache-Control", "no-cache") }.build()
        return httpClient.newCall(request).await { response ->
            if (response.code != 200) throw HttpStatusException(response.code)
            // Reads no further than one byte over the limit.
            if (response.body?.source()?.request(MAX_BYTES + 1) == true) throw IOException("The answer is too long")
            NwsListing.parse(response.body?.string().orEmpty())
        }
    }

    /** On every hop: a redirect to another host would carry the place and the name of the app there. */
    internal object OnlyTheService : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            if (!isTheService(chain.request().url)) throw IOException("Redirected to another host")
            return chain.proceed(chain.request())
        }

        private fun isTheService(url: HttpUrl): Boolean = url.isHttps && url.host == HOST
    }

    companion object {
        private const val HOST = "api.weather.gov"

        /** No list for one place comes near it; the reader of CAP files has the same limit. */
        internal const val MAX_BYTES = 5L * 1024 * 1024

        /** The service refuses requests that do not say who asks; it wants a name and a way to reach the makers. */
        private const val USER_AGENT = "WeatherAPP-Libre/${BuildConfig.VERSION_NAME} (https://www.weatherapplibre.ca)"

        /** A request that says who asks, as this service and that of the airports' readings want it. */
        internal fun identified(address: String): Request = Request.Builder().url(address).header("User-Agent", USER_AGENT).build()

        fun newHttpClient(): OkHttpClient = sharedHttpClient.newBuilder()
            .addNetworkInterceptor(OnlyTheService)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
