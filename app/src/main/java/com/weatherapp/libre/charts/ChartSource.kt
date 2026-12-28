// How the charts ask a service: one request to Open-Meteo at a time, and each service by its own client.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.weatherapp.libre.alerts.HttpStatusException
import com.weatherapp.libre.alerts.providers.nws.NwsClient
import com.weatherapp.libre.net.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** The answers of the services as JSON. Every failure is thrown: of the network, of the status and of the reading. */
internal class ChartSource(private val client: OkHttpClient) {

    suspend fun openMeteo(url: String, beforeAsking: suspend () -> Unit = {}): JsonObject = openMeteoTurn.withLock {
        beforeAsking()
        get(Request.Builder().url(url).build())
    }

    suspend fun eccc(url: String): JsonObject = get(Request.Builder().url(url).build())

    /** The service wants to know who asks; an airport without readings may get an empty answer. */
    suspend fun airport(url: String): JsonArray = client.newCall(NwsClient.identified(url)).await { response ->
        if (!response.isSuccessful) throw HttpStatusException(response.code)
        val body = response.body?.string().orEmpty()
        if (body.isBlank()) JsonArray() else JsonParser.parseString(body).asJsonArray
    }

    /** Null when the service refuses the question itself, which it does for a station that it does not know. */
    suspend fun acis(question: String): JsonObject? = try {
        get(Request.Builder().url(AcisCharts.URL).post(question.toRequestBody(JSON)).build())
    } catch (e: HttpStatusException) {
        if (e.code != BAD_REQUEST) throw e
        null
    }

    private suspend fun get(request: Request): JsonObject = client.newCall(request).await { response ->
        if (!response.isSuccessful) throw HttpStatusException(response.code)
        JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
    }

    private companion object {
        val openMeteoTurn = Mutex()
        val JSON = "application/json".toMediaType()
        const val BAD_REQUEST = 400
    }
}
