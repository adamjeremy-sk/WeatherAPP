// Draws the charts screen to look at, from recorded answers. Runs only when SCREEN_PICTURES names a folder and CHART_RECORDINGS that of the recordings.
package com.weatherapp.libre.charts.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainScreenHarness
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.FakeServices
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.bismarck
import com.weatherapp.libre.charts.lhasa
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.edmonton
import com.weatherapp.libre.edmontonZone
import com.weatherapp.libre.initializeWorkManagerWithoutWidgetSync
import com.weatherapp.libre.minutesAgo
import com.weatherapp.libre.storeForecast
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

private val sydneyPlace = ChartPlace(-33.8688, 151.2093, "AU", 6.0, ZoneId.of("Australia/Sydney"))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartsPictureTest {

    private val folder = System.getenv("SCREEN_PICTURES")?.let(::File)
    private val recordings = System.getenv("CHART_RECORDINGS")?.let(::File)
    private val app = RuntimeEnvironment.getApplication()
    private val services = FakeServices()
    private var screen: ChartsScreen? = null

    @Before
    fun setUp() {
        assumeTrue("SCREEN_PICTURES or CHART_RECORDINGS is not set", folder != null && recordings != null)
        initializeWorkManagerWithoutWidgetSync(app)
        ShadowSettings.set24HourTimeFormat(false)
        services.instead = ::recorded
        services.broken["api.open-meteo.com/v1/forecast?latitude=-33"] = 0
        services.broken["previous-runs-api.open-meteo.com/v1/forecast?latitude=-33"] = 0
    }

    @After
    fun tearDown() {
        screen?.close()
        RuntimeEnvironment.setFontScale(1f)
    }

    /** Bismarck's and Berlin's own answers. Lhasa, for which none is recorded, has the numbers of Regina. */
    private fun recorded(url: String): String? {
        val city = if ("latitude=46.81" in url) "bismarck" else if ("latitude=52.52" in url) "berlin" else return null
        return when {
            "previous-runs" in url -> File(recordings, "prev_${city}_${url.substringAfter("models=").substringBefore('&')}.json").readText()
            "api.open-meteo.com/v1/forecast" in url && "archive" !in url -> File(recordings, "past_$city.json").readText()
            else -> null
        }
    }

    private fun open(place: ChartPlace, name: String, theme: Int = LocationPreferences.THEME_DARK): ChartsScreen {
        screen?.close()
        val new = ChartsScreen(services).also { screen = it }
        new.preferences.saveThemeMode(theme)
        return new.open(place, name)
    }

    private fun save(name: String, root: View = screen!!.activity.window.decorView) {
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(picture))
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun saveMeasures(name: String) {
        for ((measure, button) in listOf("temperature" to R.id.btnTemperature, "rain" to R.id.btnRain, "wind" to R.id.btnWind)) {
            screen!!.tap(button)
            save("$name-$measure")
        }
        screen!!.tap(R.id.btnTemperature)
    }

    @Test
    fun placesAndMeasures() {
        for ((place, name) in listOf(regina to "Regina", bismarck to "Bismarck", berlin to "Berlin", sydneyPlace to "Sydney", lhasa to "Lhasa")) {
            open(place, name).awaitAll()
            saveMeasures("hours-${name.lowercase()}")
        }
    }

    private fun pick(hour: Int, dayOfMonth: Int, place: ChartPlace = regina) {
        val time = ZonedDateTime.of(2026, 12, dayOfMonth, hour, 0, 0, 0, place.zone).toInstant()
        screen!!.chart().pick(time)
        screen!!.chart().onPick(null)
        screen!!.idle()
    }

    @Test
    fun themesAndPicked() {
        val themes = mapOf(
            "light" to LocationPreferences.THEME_LIGHT, "crema" to LocationPreferences.THEME_CREMA, "aurora" to LocationPreferences.THEME_AURORA
        )
        for ((name, theme) in themes) {
            open(regina, "Regina", theme).awaitAll()
            pick(15, 26)
            saveMeasures("hours-$name")
        }
    }

    @Test
    fun theRainOfTheWeekBefore() {
        services.now = ZonedDateTime.of(2026, 12, 22, 16, 1, 0, 0, regina.zone).toInstant()
        for ((name, theme) in mapOf("dark" to LocationPreferences.THEME_DARK, "light" to LocationPreferences.THEME_LIGHT)) {
            open(regina, "Regina", theme).awaitAll()
            screen!!.tap(R.id.btnRain)
            pick(12, 21)
            save("hours-rain-of-the-21st-$name")
        }
    }

    @Test
    fun loadingFailedAndOffline() {
        open(regina, "Regina")
        screen!!.await("the first drawing") { screen!!.chart().contentDescription != null }
        save("hours-loading")
        services.broken["http"] = 0
        open(regina.copy(latitude = 50.46), "Regina").awaitAll()
        save("hours-failed")
        services.broken.clear()
        open(regina, "Regina").awaitAll()
        services.now += Duration.ofHours(3)
        services.broken["http"] = 0
        open(regina, "Regina").awaitAll()
        save("hours-offline")
    }

    @Test
    @Config(qualifiers = PHONE, fontScale = 2f)
    fun largeLetters() {
        open(regina, "Regina", LocationPreferences.THEME_LIGHT).awaitAll()
        saveMeasures("hours-letters-x2")
        pick(15, 26)
        save("hours-letters-x2-picked")
    }

    @Test
    @Config(qualifiers = "fr-w891dp-h411dp-land-xhdpi")
    fun inFrench() {
        ShadowSettings.set24HourTimeFormat(true)
        open(regina, "Regina", LocationPreferences.THEME_LIGHT).awaitAll()
        saveMeasures("hours-fr")
        pick(15, 26)
        save("hours-fr-picked")
    }

    /** The longest languages, with usual and the largest letters. */
    private fun inLanguage(language: String) {
        ShadowSettings.set24HourTimeFormat(true)
        for ((size, letters) in listOf("100" to 1f, "200" to 2f)) {
            RuntimeEnvironment.setFontScale(letters)
            open(regina, "Regina", LocationPreferences.THEME_LIGHT).awaitAll()
            saveMeasures("hours-$language-$size")
            pick(15, 26)
            save("hours-$language-$size-picked")
        }
    }

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land-xhdpi")
    fun inGerman() = inLanguage("de")

    @Test
    @Config(qualifiers = "ru-w891dp-h411dp-land-xhdpi")
    fun inRussian() = inLanguage("ru")

    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xhdpi")
    fun unfolded() {
        open(regina, "Regina").awaitAll()
        save("hours-673x841")
    }

    @Test
    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    fun aTablet() {
        open(regina, "Regina").awaitAll()
        save("hours-1280x800")
        screen!!.tap(R.id.btnChartList)
        save("hours-list")
    }

    /** The hourly section of the main page with the small chart, light and dark, and with the largest letters. */
    @Test
    @Config(qualifiers = "en-w360dp-h740dp-xhdpi")
    fun theWayIn() {
        for ((name, theme, letters) in listOf(
            Triple("light", LocationPreferences.THEME_LIGHT, 1f), Triple("dark", LocationPreferences.THEME_DARK, 1f), Triple("light-x2", LocationPreferences.THEME_LIGHT, 2f)
        )) {
            RuntimeEnvironment.setFontScale(letters)
            val main = MainScreenHarness()
            main.setAnimations(false)
            main.preferences.saveThemeMode(theme)
            main.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.0)
            main.open()
            main.tap(InlineSubTab.HOURLY)
            repeat(10) {
                main.idle()
                Thread.sleep(20)
            }
            save("way-in-$name", main.main.binding.root)
            main.close()
        }
    }

    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xhdpi")
    fun aSmallPhone() {
        open(regina, "Regina").awaitAll()
        save("hours-640x360")
    }
}

const val PHONE = "en-w891dp-h411dp-land-xhdpi"
