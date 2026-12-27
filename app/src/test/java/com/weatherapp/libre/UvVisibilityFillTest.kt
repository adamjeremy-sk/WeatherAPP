// Tests that GEM, ECMWF and CMA-GFS get their missing UV index and visibility from best match, from recorded answers.
package com.weatherapp.libre

import android.content.Context
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import java.util.Collections
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UvVisibilityFillTest {

    private lateinit var context: Context
    private lateinit var preferences: LocationPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE).edit().clear().apply()
        preferences = LocationPreferences(context)
    }

    private fun recorded(name: String): String =
        javaClass.getResourceAsStream("/open-meteo/r7/$name.json")!!.bufferedReader().use { it.readText() }

    private fun json(name: String): JsonObject = JsonParser.parseString(recorded(name)).asJsonObject

    /** The value of [name] at each time of the block [block] of a recording, nulls left out. */
    private fun byTime(recording: JsonObject, block: String, name: String): Map<String, Double> {
        val data = recording.getAsJsonObject(block)
        val values = data.getAsJsonArray(name)
        return data.getAsJsonArray("time").mapIndexedNotNull { i, time ->
            values[i].takeUnless { it.isJsonNull }?.let { time.asString to it.asDouble }
        }.toMap()
    }

    /** Stands in for the service: the model's answer, the gap answer, air quality; it keeps the addresses asked. */
    private inner class Service(
        val model: String = recorded("gem_global"),
        val gapStatus: Int = 200,
        val gap: () -> ResponseBody = { recorded("best_match_gap").toResponseBody(null) }
    ) {
        val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            asked.add(url.toString())
            val isGap = url.queryParameter("current") == "visibility,uv_index"
            val body = when {
                url.host == "air-quality-api.open-meteo.com" -> "{}".toResponseBody(null)
                isGap -> gap()
                else -> model.toResponseBody(null)
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (isGap) gapStatus else 200).message("-").body(body).build()
        }.build()

        fun forecast(of: ForecastModel = ForecastModel.GEM, prefs: LocationPreferences? = null): WeatherResponse = runBlocking {
            WeatherRepository(client).getWeatherForecast(50.45, -104.62, of, locationPreferences = prefs)
        }.getOrThrow()
    }

    private fun gapAddress(): String =
        recorded("best_match_gap").let { _ ->
            javaClass.getResourceAsStream("/open-meteo/r7/README.txt")!!.bufferedReader().use { it.readLines() }
                .first { it.startsWith("best_match_gap.json: ") }.substringAfter(": ")
        }

    private fun filledNote(response: WeatherResponse): String? =
        Gson().toJsonTree(response).asJsonObject.get("filled_from_best_match")?.asString

    @Test
    fun gemEcmwfAndCmaAlsoAskBestMatchForTheTwoValues() {
        val models = mapOf(
            ForecastModel.GEM to "gem_global",
            ForecastModel.ECMWF to "ecmwf_ifs025",
            ForecastModel.CMA_GFS to "cma_grapes_global"
        )
        for ((model, recording) in models) {
            val service = Service(recorded(recording))
            service.forecast(model)

            assertEquals("$model: ${service.asked}", 3, service.asked.size)
            assertTrue("$model: ${service.asked}", gapAddress() in service.asked)
        }
    }

    @Test
    fun gfsAndGefsAskNothingMore() {
        for (model in listOf(ForecastModel.GFS, ForecastModel.GEFS)) {
            val service = Service(recorded("gfs_seamless"))
            service.forecast(model)

            assertEquals("$model: ${service.asked}", 2, service.asked.size)
            assertTrue("$model: ${service.asked}", gapAddress() !in service.asked)
        }
    }

    @Test
    fun gemGetsBothValuesByTheirTimes() {
        val response = Service().forecast()
        val gap = json("best_match_gap")

        assertEquals(1.1, response.current!!.uvIndex!!, 0.0001)
        assertEquals(25700.0, response.current!!.visibilityMeters!!, 0.0001)
        assertEquals(byTime(gap, "hourly", "uv_index"), shown(response.hourly!!.time!!, response.hourly!!.uvIndex!!))
        assertEquals(byTime(gap, "hourly", "visibility"), shown(response.hourly!!.time!!, response.hourly!!.visibility!!))
        assertEquals(byTime(gap, "daily", "uv_index_max"), shown(response.daily!!.time!!, response.daily!!.uvIndexMax!!))
        assertEquals("both", filledNote(response))
    }

    private fun shown(times: List<String>, values: List<Double?>): Map<String, Double> =
        times.indices.mapNotNull { i -> values.getOrNull(i)?.let { times[i] to it } }.toMap()

    /** The gap answer without its first [fromTheStart] entries of each list, and no longer than [length]. */
    private fun cut(data: JsonObject, fromTheStart: Int, length: Int) {
        for (name in data.keySet().toList()) {
            val all = data.getAsJsonArray(name)
            val kept = JsonArray()
            for (i in fromTheStart until minOf(all.size(), fromTheStart + length)) kept.add(all[i])
            data.add(name, kept)
        }
    }

    @Test
    fun aShiftedAndShorterSecondAnswerIsJoinedByTime() {
        val gap = json("best_match_gap")
        cut(gap.getAsJsonObject("hourly"), fromTheStart = 5, length = 100)
        cut(gap.getAsJsonObject("daily"), fromTheStart = 2, length = 3)
        val response = Service(gap = { gap.toString().toResponseBody(null) }).forecast()

        val hourly = response.hourly!!
        assertEquals(192, hourly.time!!.size)
        assertEquals(byTime(gap, "hourly", "visibility"), shown(hourly.time!!, hourly.visibility!!))
        assertEquals(byTime(gap, "hourly", "uv_index"), shown(hourly.time!!, hourly.uvIndex!!))
        assertNull(hourly.visibility!![4])
        assertNotNull(hourly.visibility!![5])
        assertNull(hourly.visibility!![105])
        assertEquals(byTime(gap, "daily", "uv_index_max"), shown(response.daily!!.time!!, response.daily!!.uvIndexMax!!))
        assertNull(response.daily!!.uvIndexMax!![0])
    }

    @Test
    fun anotherOffsetJoinsNothing() {
        val gap = json("best_match_gap").apply { addProperty("utc_offset_seconds", -25200) }
        val response = Service(gap = { gap.toString().toResponseBody(null) }).forecast()

        assertNothingFilled(response)
    }

    private fun assertNothingFilled(response: WeatherResponse) {
        assertNull(response.current!!.uvIndex)
        assertNull(response.current!!.visibilityMeters)
        assertTrue(response.hourly!!.uvIndex!!.all { it == null })
        assertTrue(response.hourly!!.visibility!!.all { it == null })
        assertTrue(response.daily!!.uvIndexMax!!.all { it == null })
        assertNull(filledNote(response))
        assertEquals(192, response.hourly!!.time!!.size)
    }

    @Test
    fun theModelsOwnValuesStay() {
        val own = json("cma_grapes_global")
        val gap = json("best_match_gap")
        val response = Service(recorded("cma_grapes_global")).forecast(ForecastModel.CMA_GFS)

        assertEquals(30000.0, response.current!!.visibilityMeters!!, 0.0001)
        assertEquals(1.1, response.current!!.uvIndex!!, 0.0001)
        val expected = byTime(gap, "hourly", "visibility") + byTime(own, "hourly", "visibility")
        assertEquals(expected, shown(response.hourly!!.time!!, response.hourly!!.visibility!!))
        assertEquals("both", filledNote(response))
    }

    @Test
    fun onlyWhatWasFilledIsNamed() {
        val gapWithout = { name: String ->
            val gap = json("best_match_gap")
            gap.getAsJsonObject("current").remove(name)
            gap.getAsJsonObject("hourly").remove(name)
            if (name == "uv_index") gap.remove("daily")
            gap.toString()
        }
        val visibilityOnly = Service(gap = { gapWithout("uv_index").toResponseBody(null) }).forecast()
        val uvOnly = Service(gap = { gapWithout("visibility").toResponseBody(null) }).forecast()

        assertEquals("visibility", filledNote(visibilityOnly))
        assertEquals("uv_index", filledNote(uvOnly))
    }

    @Test
    fun aFailedSecondRequestLeavesTheForecastAsItIs() {
        assertNothingFilled(Service(gapStatus = 500).forecast())
        assertNothingFilled(Service(gap = { throw IOException("no route") }).forecast())
        assertNothingFilled(Service(gap = { "<html>".toResponseBody(null) }).forecast())
        assertNothingFilled(Service(gap = { "".toResponseBody(null) }).forecast())
    }

    @Test
    fun aSecondAnswerThatBreaksOffLeavesTheForecastAsItIs() {
        val half = recorded("best_match_gap").take(3000)
        val breaking = object : Source {
            private var sent = false
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (sent) throw IOException("the line broke")
                sent = true
                sink.writeUtf8(half)
                return half.length.toLong()
            }

            override fun timeout() = Timeout.NONE
            override fun close() = Unit
        }
        val service = Service(gap = { breaking.buffer().asResponseBody(null, 6991) })

        assertNothingFilled(service.forecast())
        assertTrue(gapAddress() in service.asked)
    }

    @Test
    fun aForecastStoredByTheOlderVersionReadsAsNotFilled() {
        val stored = json("gem_global").apply { addProperty("source_model_name", "GEM") }.toString()
        preferences.savePersistentCache(
            String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", 50.45, -104.62, "gem_global"),
            stored,
            System.currentTimeMillis()
        )

        val read = WeatherRepository().getCachedForecast(50.45, -104.62, ForecastModel.GEM, preferences)!!

        assertNothingFilled(read)
    }

    @Test
    fun theFilledValuesAndTheirNoteAreStored() {
        Service().forecast(prefs = preferences)

        val read = WeatherRepository().getCachedForecast(50.45, -104.62, ForecastModel.GEM, preferences)!!

        assertEquals("both", filledNote(read))
        assertEquals(25700.0, read.current!!.visibilityMeters!!, 0.0001)
    }

    @Test
    fun theHourlyDetailsOfGemShowTheFilledValues() {
        val response = Service().forecast()
        // An hour of daylight, moved to a date far ahead so that the list of 36 hours never depends on today's date.
        val hour = HourlyMapper.mapHourly(response)[36].copy(time = Instant.parse("2100-01-01T18:00:00Z"))
        val themed = ContextThemeWrapper(context, R.style.Theme_WeatherAPP)
        val adapter = HourlyForecastAdapter()
        adapter.submitForecastData(listOf(hour), "UTC")
        val holder = adapter.createViewHolder(FrameLayout(themed), adapter.getItemViewType(1)) // 0 is the day divider
        adapter.bindViewHolder(holder, 1)
        val row = (holder as HourlyForecastAdapter.RowViewHolder).binding

        val gap = json("best_match_gap")
        val uv = byTime(gap, "hourly", "uv_index").getValue("2026-12-28T12:00")
        val visibility = byTime(gap, "hourly", "visibility").getValue("2026-12-28T12:00")
        assertTrue(uv > 0.0)
        assertEquals(UnitUtils.formatUvIndex(themed, uv), row.tvStatUvIndex.text.toString())
        assertEquals(UnitUtils.formatVisibility(context, visibility, preferences.getSavedUnitSystem()), row.tvStatVisibility.text.toString())
    }
}
