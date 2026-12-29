// Test helper: draws the charts screen from the recorded answers into picture files. Only when SCREEN_PICTURES names their folder; with CHART_RECORDINGS, the folder of the full recordings, each city has its own forecast.
package com.weatherapp.libre.charts.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.fixture
import com.weatherapp.libre.charts.MainThreadTime
import com.weatherapp.libre.initializeWorkManagerWithoutWidgetSync
import org.junit.Assume.assumeTrue
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowSettings
import java.io.Closeable
import java.io.File
import java.time.ZoneId

const val PHONE = "en-w891dp-h411dp-land-xhdpi"

val sydneyPlace = ChartPlace(-33.8688, 151.2093, "AU", 6.0, ZoneId.of("Australia/Sydney"))

class ChartsPictures : Closeable {

    private val folder = System.getenv("SCREEN_PICTURES")?.let(::File)
    private val recordings = System.getenv("CHART_RECORDINGS")?.let(::File)
    val services = FakeServices(MainThreadTime())
    var screen: ChartsScreen? = null
        private set

    init {
        assumeTrue("SCREEN_PICTURES is not set", folder != null)
        initializeWorkManagerWithoutWidgetSync(RuntimeEnvironment.getApplication())
        ShadowSettings.set24HourTimeFormat(false)
        services.instead = ::recorded
        services.broken["api.open-meteo.com/v1/forecast?latitude=-33"] = 0
        services.broken["previous-runs-api.open-meteo.com/v1/forecast?latitude=-33"] = 0
    }

    /** Bismarck's and Berlin's own answers, and Regina's days of past months. Lhasa, for which none is recorded, has the numbers of Regina. */
    private fun recorded(url: String): String? {
        if (recordings == null) return null
        if ("climate-daily" in url && "4016566" in url && "datetime=2026-12" !in url && "skipGeometry" !in url) return daysOfRegina(url)
        val city = if ("latitude=46.81" in url) "bismarck" else if ("latitude=52.52" in url) "berlin" else return null
        return when {
            "previous-runs" in url -> File(recordings, "prev_${city}_${url.substringAfter("models=").substringBefore('&')}.json").readText()
            "api.open-meteo.com/v1/forecast" in url && "archive" !in url -> File(recordings, "past_$city.json").readText()
            else -> null
        }
    }

    private fun daysOfRegina(url: String): String {
        val (from, to) = url.substringAfter("datetime=").substringBefore('&').split('/').map { it.take(10) }
        val answer = JsonParser.parseString(File(recordings, "eccc_daily_2020_2026.json").readText()).asJsonObject
        val wanted = JsonArray()
        answer.getAsJsonArray("features").filter { it.asJsonObject.getAsJsonObject("properties")["LOCAL_DATE"].asString.take(10) in from..to }.forEach(wanted::add)
        answer.add("features", wanted)
        return answer.toString()
    }

    fun open(place: ChartPlace, name: String, theme: Int = LocationPreferences.THEME_DARK, model: ForecastModel = ForecastModel.GEM): ChartsScreen {
        screen?.close()
        val new = ChartsScreen(services, model).also { screen = it }
        new.preferences.saveThemeMode(theme)
        if (recordings == null) new.forecast = fixture("model_regina.json")
        return new.open(place, name)
    }

    fun save(name: String, root: View = screen!!.activity.window.decorView) {
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(picture))
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    override fun close() {
        screen?.close()
        RuntimeEnvironment.setFontScale(1f)
    }
}
