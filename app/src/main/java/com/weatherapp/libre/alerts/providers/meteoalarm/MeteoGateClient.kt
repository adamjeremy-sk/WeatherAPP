package com.weatherapp.libre.alerts.providers.meteoalarm

import android.util.Log
import com.weatherapp.libre.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

class MeteoGateHeaderInterceptor(
    private val apiKey: String = BuildConfig.METEOGATE_API_KEY
) : Interceptor {
    init {
        if (apiKey.isBlank()) {
            Log.w("MeteoGateClient", "EU alerts are disabled due to the missing key")
            throw IllegalStateException("MeteoGate API key is missing from BuildConfig")
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        val builder = chain.request().newBuilder()
        // The key goes to MeteoGate only, never to another host that a link in a server response names.
        if (url.scheme == "https" && url.host == "api.meteogate.eu") {
            builder.addHeader("apikey", apiKey)
        }
        val request = builder
            .addHeader("Accept", "application/json")
            .build()
        return chain.proceed(request)
    }
}

interface MeteoGateApi {
    @GET("collections/warnings/locations/{countryCode}")
    suspend fun getWarningsForCountry(
        @Path("countryCode") countryCode: String,
        @Query("datetime") datetime: String
    ): MeteoGateFeatureCollection

    @GET
    suspend fun getDetailedCapJson(@Url url: String): MeteoGateDetailedCap
}

object MeteoGateClient {
    const val BASE_URL = "https://api.meteogate.eu/warnings/"

    val okHttpClient: OkHttpClient by lazy {
        newOkHttpClient(BuildConfig.METEOGATE_API_KEY)
    }

    /** Builds the MeteoGate client for [apiKey]; tests pass their own key, so they never depend on the build's. */
    internal fun newOkHttpClient(apiKey: String): OkHttpClient =
        OkHttpClient.Builder()
            // Network, not application, interceptor: it runs on every redirect hop, and its key header is never copied into the next one.
            .addNetworkInterceptor(MeteoGateHeaderInterceptor(apiKey))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

    val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val api: MeteoGateApi by lazy {
        retrofit.create(MeteoGateApi::class.java)
    }
}
