// How the charts ask a service: each as it wants to be asked, by the clock of all requests, and Open-Meteo one request at a time.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.weatherapp.libre.alerts.HttpStatusException
import com.weatherapp.libre.alerts.providers.nws.NwsClient
import com.weatherapp.libre.net.await
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** The answers of the services as JSON. Every failure is thrown: of the network, of the status, of the time limit and of the reading. */
internal class ChartSource(private val calls: Call.Factory, private val line: OpenMeteoLine) {

    suspend fun openMeteo(url: String, onLate: () -> Unit = {}): JsonObject =
        patiently(Patience.EVERYDAY, onLate, line.inTurn) { get(url) }

    /** [beforeSending]: at the moment when the request goes out, which can be long after this was called. */
    suspend fun archive(url: String, beforeSending: suspend () -> Unit): JsonObject = patiently(Patience.ARCHIVE, turn = line.last) {
        beforeSending()
        get(url)
    }

    suspend fun eccc(url: String, onLate: () -> Unit = {}): JsonObject = patiently(Patience.EVERYDAY, onLate) { get(url) }

    /** The service wants to know who asks; an airport without readings may get an empty answer. */
    suspend fun airport(url: String, onLate: () -> Unit = {}): JsonArray = patiently(Patience.EVERYDAY, onLate) {
        calls.newCall(NwsClient.identified(url)).await { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) JsonArray() else JsonParser.parseString(body).asJsonArray
        }
    }

    /** Null when the service refuses the question itself, which it does for a station that it does not know. */
    suspend fun acis(question: String, onLate: () -> Unit = {}): JsonObject? = patiently(Patience.EVERYDAY, onLate) {
        try {
            get(Request.Builder().url(AcisCharts.URL).post(question.toRequestBody(JSON)).build())
        } catch (e: HttpStatusException) {
            if (e.code != BAD_REQUEST) throw e
            null
        }
    }

    private suspend fun get(url: String): JsonObject = get(Request.Builder().url(url).build())

    private suspend fun get(request: Request): JsonObject = calls.newCall(request).await { response ->
        if (!response.isSuccessful) throw HttpStatusException(response.code)
        JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
    }

    private companion object {
        val JSON = "application/json".toMediaType()
        const val BAD_REQUEST = 400
    }
}
