// Tests that values the forecast model does not give stay missing, from recorded Open-Meteo responses.
package com.weatherapp.libre

import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissingForecastValuesTest {

    private val repository = WeatherRepository()

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/openmeteo/$name.json")!!.bufferedReader().use { it.readText() }

    private fun response(name: String): WeatherResponse =
        Gson().fromJson(fixture(name), WeatherResponse::class.java)

    private fun clockFor(response: WeatherResponse): Clock =
        Clock.fixed(Instant.parse("2026-12-16T02:18:43Z"), ZoneId.of(response.timezone))

    private fun today(response: WeatherResponse): DayForecast =
        repository.processTodayForecast(response, 43.6532, -79.3832, "EEE, MMM d", clockFor(response))!!

    private fun days(response: WeatherResponse): List<DayForecast> =
        repository.processDailyForecast(response, 43.6532, -79.3832, "EEE, MMM d", clockFor(response))

    private fun firstMaxInFile(name: String): Double =
        JsonParser.parseString(fixture(name)).asJsonObject
            .getAsJsonObject("daily").getAsJsonArray("temperature_2m_max")[0].asDouble

    @Test
    fun testGem_missingUvAndVisibilityStayNull() {
        val day = today(response("GEM"))

        assertNull(day.uvIndexMax)
        assertNull(day.visibilityMeters)
        assertEquals(firstMaxInFile("GEM"), day.tempMax!!, 0.0001)
    }

    @Test
    fun testEcmwf_missingUvAndVisibilityStayNull() {
        val day = today(response("ECMWF"))

        assertNull(day.uvIndexMax)
        assertNull(day.visibilityMeters)
    }

    @Test
    fun testCmaGfs_listEndsWhereTheModelForecastEnds() {
        val days = days(response("CMA_GFS"))

        assertEquals(
            listOf("2026-12-15", "2026-12-16", "2026-12-17", "2026-12-18", "2026-12-19"),
            days.map { it.dateString }
        )
        for (day in days) {
            assertNotNull(day.weatherCode)
            assertNotNull(day.tempMax)
            assertNotNull(day.tempMin)
            assertNotNull(day.windSpeedMaxKmH)
            assertNull(day.uvIndexMax)
        }
    }

    @Test
    fun testGefs_daysHaveTemperaturesButNoPrecipitationProbability() {
        val days = days(response("GEFS"))

        assertTrue(days.isNotEmpty())
        for (day in days) {
            assertNotNull(day.tempMax)
            assertNotNull(day.tempMin)
            assertNull(day.precipitationProbabilityMax)
        }
    }

    @Test
    fun testFormat_missingValuesShowTwoDashes() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals("——", UnitUtils.formatUvIndex(context, null))
        assertEquals("——", UnitUtils.formatVisibility(context, null, UnitSystem.METRIC))
        assertEquals("——", UnitUtils.formatHumidity(context, null))
        assertEquals("——", UnitUtils.formatTemp(context, null, UnitSystem.METRIC))
        assertEquals("——", UnitUtils.formatWindSpeed(context, null, UnitSystem.METRIC, 180.0))
    }

    @Test
    fun testFormat_presentValuesAreShownAsBefore() {
        Locale.setDefault(Locale.US)

        val context = RuntimeEnvironment.getApplication()
        assertEquals("3.0 • Moderate", UnitUtils.formatUvIndex(context, 3.0))
        assertEquals("10.0 km", UnitUtils.formatVisibility(context, 10000.0, UnitSystem.METRIC))
        assertEquals("60%", UnitUtils.formatHumidity(context, 60))
        assertEquals("0°C", UnitUtils.formatTemp(context, 0.0, UnitSystem.METRIC))
        assertEquals("10 km/h S", UnitUtils.formatWindSpeed(context, 10.0, UnitSystem.METRIC, 180.0))
    }

    @Test
    fun testBestMatchMerge_fillsOnlyWhatTheModelLacksAndKeepsNulls() {
        // The model answer is CMA-GFS without its current weather code, which makes the app ask
        // for best-match; GEM's recorded response stands in for that second answer.
        val modelJson = JsonParser.parseString(fixture("CMA_GFS")).asJsonObject
        modelJson.getAsJsonObject("current").remove("weather_code")
        val bestMatchJson = fixture("GEM")
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            val body = when {
                url.host == "air-quality-api.open-meteo.com" -> "{}"
                url.queryParameter("models") != null -> modelJson.toString()
                else -> bestMatchJson
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody(null))
                .build()
        }.build()

        val merged = runBlocking {
            WeatherRepository(client).getWeatherForecast(43.6532, -79.3832, ForecastModel.CMA_GFS)
        }.getOrThrow().daily!!

        val model = response("CMA_GFS").daily!!
        val bestMatch = response("GEM").daily!!
        assertEquals(model.temperatureMax!![0]!!, merged.temperatureMax!![0]!!, 0.0001)
        assertEquals(bestMatch.temperatureMax!![5]!!, merged.temperatureMax!![5]!!, 0.0001)
        assertEquals(List(8) { null }, merged.uvIndexMax)
    }

    @Test
    fun testHourlyRow_missingValuesShowTwoDashes() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)
        val adapter = HourlyForecastAdapter()
        // A far-future hour, so that the 36-hour window never depends on today's date.
        adapter.submitForecastData(listOf(HourlyForecast(time = Instant.parse("2100-01-01T12:00:00Z"))), "UTC")
        val position = 1 // position 0 is the day divider
        val holder = adapter.createViewHolder(FrameLayout(context), adapter.getItemViewType(position))
        adapter.bindViewHolder(holder, position)
        val row = (holder as HourlyForecastAdapter.RowViewHolder).binding

        assertEquals("——", row.tvHourlyConditionText.text.toString())
        for (text in listOf(row.tvStatWind, row.tvStatHumidity, row.tvStatCloudCover, row.tvStatVisibility, row.tvStatUvIndex)) {
            assertEquals("——", text.text.toString())
        }
        for (box in listOf(row.boxWind, row.boxHumidity, row.boxCloudCover, row.boxVisibility, row.boxUvIndex)) {
            assertEquals(View.VISIBLE, box.visibility)
        }
    }

    @Test
    @Config(qualifiers = "fr")
    fun testHourlyRow_namesNowAndTheChanceOfPrecipitationInFrench() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)
        val adapter = HourlyForecastAdapter()
        // The hour that is running is the first one of the list, whenever the test runs.
        val hour = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        adapter.submitForecastData(listOf(HourlyForecast(time = hour, precipitationProbability = 40)), "UTC")
        val position = (0 until adapter.itemCount).first { adapter.getItemViewType(it) == 0 } // 0: an hour's row
        val holder = adapter.createViewHolder(FrameLayout(context), 0)
        adapter.bindViewHolder(holder, position)
        val row = (holder as HourlyForecastAdapter.RowViewHolder).binding

        assertEquals("Maintenant", row.tvHourlyTime.text.toString())
        val description = row.cardHourlyRow.contentDescription.toString()
        assertTrue(description, ", probabilité de précipitations 40 pour cent" in description)
    }

    @Test
    fun testAqi_missingIndexIsNotShownAsGood() {
        assertEquals("——", UnitUtils.formatAqi(RuntimeEnvironment.getApplication(), null))
        assertEquals("42 • Good", UnitUtils.formatAqi(RuntimeEnvironment.getApplication(), 42))
    }

    private fun highLowAt(instant: String): Pair<Double?, Double?> =
        todayHighLow(response("GEM"), Clock.fixed(Instant.parse(instant), ZoneId.of("UTC")))

    private fun dailyValueInFile(variable: String, index: Int): Double =
        JsonParser.parseString(fixture("GEM")).asJsonObject
            .getAsJsonObject("daily").getAsJsonArray(variable)[index].asDouble

    @Test
    fun testWidgetHighLow_atRetrievalTimeIsTheFirstDay() {
        // 02:18 UTC on the 16th is still the 15th in Toronto, the first date in the file.
        val (high, low) = highLowAt("2026-12-16T02:18:43Z")

        assertEquals(dailyValueInFile("temperature_2m_max", 0), high!!, 0.0001)
        assertEquals(dailyValueInFile("temperature_2m_min", 0), low!!, 0.0001)
    }

    @Test
    fun testWidgetHighLow_oneDayLaterIsTheSecondDay() {
        val (high, low) = highLowAt("2026-12-17T02:18:43Z")

        assertEquals(dailyValueInFile("temperature_2m_max", 1), high!!, 0.0001)
        assertEquals(dailyValueInFile("temperature_2m_min", 1), low!!, 0.0001)
    }

    @Test
    fun testWidgetHighLow_tenDaysLaterShowsNoOtherDay() {
        val (high, low) = highLowAt("2026-12-26T02:18:43Z")

        assertNull(high)
        assertNull(low)
        val context = RuntimeEnvironment.getApplication()
        assertEquals(
            "H: —— / L: ——",
            context.getString(
                R.string.widget_high_low, UnitUtils.formatTemp(context, high, UnitSystem.METRIC), UnitUtils.formatTemp(context, low, UnitSystem.METRIC)
            )
        )
    }

    @Test
    fun testWeatherCode_missingIsNotClearSky() {
        assertNotEquals("Clear Sky", WeatherCodeUtils.getWeatherDescription(RuntimeEnvironment.getApplication(), null))
        assertEquals("——", WeatherCodeUtils.getWeatherDescription(RuntimeEnvironment.getApplication(), null))
        assertEquals(R.drawable.ic_condition_unknown, WeatherCodeUtils.conditionIconRes(null))

        val response = response("GEM")
        response.daily!!.weatherCode = response.daily!!.weatherCode!!.map { null }
        assertEquals("——", WeatherCodeUtils.getWeatherDescription(RuntimeEnvironment.getApplication(), today(response).weatherCode))
    }

    private fun aqiLevels(): List<String> = listOf(50, 100, 150, 200, 300, 301).map {
        UnitUtils.formatAqi(RuntimeEnvironment.getApplication(), it)
    }

    @Test
    fun testAqi_everyLevelInEnglish() {
        assertEquals(
            listOf("50 • Good", "100 • Moderate", "150 • Sensitive", "200 • Unhealthy", "300 • Very Unhealthy", "301 • Hazardous"),
            aqiLevels()
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun testAqi_everyLevelInFrench() {
        assertEquals(
            listOf(
                "50 • Bon", "100 • Modéré", "150 • Groupes sensibles", "200 • Mauvais", "300 • Très mauvais",
                "301 • Dangereux"
            ),
            aqiLevels()
        )
    }
}
