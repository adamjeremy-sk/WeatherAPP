// The answers of the place search that were recorded on 2026-12-27, and a repository that gets them instead of the network.
package com.weatherapp.libre

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** README.txt beside the files has the queries. */
internal object GeocodingRecordings {

    private const val FOLDER = "open-meteo/geocoding-2026-12-27"

    /** The searches whose first Canadian results are the capitals and largest towns of all 13 provinces and territories. */
    val PROVINCE_SEARCHES = (1..13).map { "prov$it" }

    fun answer(file: String): String =
        checkNotNull(javaClass.classLoader?.getResource("$FOLDER/$file.json")) { "No recording $file" }.readText()

    fun results(file: String): List<JsonObject> =
        JsonParser.parseString(answer(file)).asJsonObject.getAsJsonArray("results").map { it.asJsonObject }

    /** What a search gives when the service answers with [file]; [asked] gets the address of the request. */
    fun search(file: String, query: String = "x", asked: (HttpUrl) -> Unit = {}): List<LocationItem> = searchAnswering(answer(file), query, asked)

    fun searchAnswering(answer: String, query: String = "x", asked: (HttpUrl) -> Unit = {}): List<LocationItem> {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            asked(chain.request().url)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(answer.toResponseBody()).build()
        }.build()
        return runBlocking { WeatherRepository(client).searchLocations(query) }.getOrThrow()
    }
}
