package com.weatherapp.libre.alerts.providers.meteoalarm

import com.weatherapp.libre.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

/** Adds the key to a request that [MeteoGateQuotaInterceptor] marked for it, on hops to MeteoGate only. */
class MeteoGateHeaderInterceptor(
    private val apiKey: String = BuildConfig.METEOGATE_API_KEY
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val builder = request.newBuilder()
        // The key goes to MeteoGate only, never to another host that a link in a server response names.
        val mayCarryKey = request.tag(MeteoGateUseKey::class.java) != null && MeteoGateQuotaInterceptor.isMeteoGate(request.url)
        if (mayCarryKey && apiKey.isNotBlank()) {
            builder.addHeader("apikey", apiKey)
        }
        return chain.proceed(builder.addHeader("Accept", "application/json").build())
    }
}

interface MeteoGateApi {
    /**
     * One page of the warnings of a country. [datetime] is the interval in which they were sent: less than
     * 24 hours, and none of it in the future. [active] is the interval in which they are in force. Both are
     * "start/end" in UTC, sent as they are. [awarenessLevel] is a list of exact spellings, separated by "|". No result is HTTP 204, whose body is null.
     */
    @GET("collections/warnings/locations/{countryCode}")
    suspend fun getWarningsForCountry(
        @Path("countryCode") countryCode: String,
        @Query("datetime", encoded = true) datetime: String,
        @Query("active", encoded = true) active: String,
        @Query("language") language: String?,
        @Query("awareness_level") awarenessLevel: String?,
        @Query("page") page: Int
    ): Response<MeteoGateFeatureCollection>

    @GET
    suspend fun getDetailedCapJson(@Url url: String): MeteoGateDetailedCap

    /** The exact shape behind a feature's "geometry" link. */
    @GET
    suspend fun getShape(@Url url: String): MeteoGateShapeFile
}

object MeteoGateClient {
    const val BASE_URL = "https://api.meteogate.eu/warnings/"

    val okHttpClient: OkHttpClient by lazy {
        newOkHttpClient(BuildConfig.METEOGATE_API_KEY)
    }

    /**
     * Builds the MeteoGate client for [apiKey]; without one (blank) it only has the free allowance. Tests pass their
     * own key, so they never depend on the build's. [nowMillis] is the clock of the allowance.
     */
    internal fun newOkHttpClient(apiKey: String, nowMillis: () -> Long = System::currentTimeMillis): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(MeteoGateQuotaInterceptor(MeteoGateAllowance(apiKey.isNotBlank(), nowMillis)))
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
