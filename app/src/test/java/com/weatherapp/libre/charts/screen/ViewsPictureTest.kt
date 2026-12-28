// Draws the days, the month and the forecasts of the charts screen to look at. Runs only where ChartsPictures has its folders.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.bismarck
import com.weatherapp.libre.charts.lhasa
import com.weatherapp.libre.charts.regina
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ViewsPictureTest {

    private lateinit var pictures: ChartsPictures
    private val screen get() = pictures.screen!!

    @Before
    fun setUp() {
        pictures = ChartsPictures()
    }

    @After
    fun tearDown() {
        if (::pictures.isInitialized) pictures.close()
    }

    private fun saveDays(name: String) {
        screen.show(R.id.btnViewDays)
        for ((measure, button) in listOf("temperature" to R.id.btnTemperature, "rain" to R.id.btnRain, "wind" to R.id.btnWind)) {
            screen.tap(button)
            pictures.save("days-$name-$measure")
        }
        screen.tap(R.id.btnTemperature)
    }

    /** The panel over its view: the phone's screen is put together of both windows. */
    private fun savePanel(name: String) {
        screen.tap(R.id.btnChartAbout)
        val panel = ShadowDialog.getLatestDialog()
        repeat(5) {
            screen.idle()
            Thread.sleep(20)
        }
        pictures.save("panel-$name", panel.window!!.decorView)
        panel.dismiss()
        screen.idle()
    }

    private fun saveAll(name: String) {
        saveDays(name)
        savePanel("days-$name")
        screen.show(R.id.btnViewMonth)
        pictures.save("month-$name")
        savePanel("month-$name")
        screen.show(R.id.btnViewForecasts)
        pictures.save("forecasts-$name")
        savePanel("forecasts-$name")
    }

    @Test
    fun places() {
        for ((place, name) in listOf(regina to "Regina", bismarck to "Bismarck", berlin to "Berlin", sydneyPlace to "Sydney", lhasa to "Lhasa")) {
            pictures.open(place, name).awaitAll()
            saveAll(name.lowercase())
        }
    }

    @Test
    fun themes() {
        val themes = mapOf("light" to LocationPreferences.THEME_LIGHT, "crema" to LocationPreferences.THEME_CREMA, "aurora" to LocationPreferences.THEME_AURORA)
        for ((name, theme) in themes) {
            pictures.open(regina, "Regina", theme).awaitAll()
            saveAll(name)
        }
    }

    @Test
    fun pickedAndMonthsBefore() {
        pictures.open(regina, "Regina", LocationPreferences.THEME_LIGHT, ForecastModel.ECMWF).awaitAll().show(R.id.btnViewDays)
        screen.activity.findViewById<DaysChartView>(R.id.chartDays).pick(LocalDate.of(2026, 12, 26))
        screen.idle()
        pictures.save("days-picked")
        screen.show(R.id.btnViewMonth)
        screen.activity.findViewById<MonthChartView>(R.id.chartMonth).pick(LocalDate.of(2026, 12, 24))
        screen.idle()
        pictures.save("month-picked")
        screen.show(R.id.btnMonthBefore)
        pictures.save("month-november")
        screen.show(R.id.btnMonthBefore)
        pictures.save("month-october")
        screen.show(R.id.btnViewForecasts)
        pictures.save("forecasts-ecmwf")
    }

    /** One of the services is silent: what the others have, and the word that says so. */
    @Test
    fun aServiceIsDown() {
        pictures.services.broken["climate-"] = 503
        pictures.open(regina, "Regina").awaitAll().show(R.id.btnViewDays)
        pictures.save("days-climate-down")
        screen.show(R.id.btnViewMonth)
        pictures.save("month-climate-down")
        pictures.services.broken.clear()
        pictures.services.broken["aviationweather"] = 503
        // Another place, so that nothing is stored for it
        pictures.open(regina.copy(latitude = 50.451), "Regina").awaitAll()
        pictures.save("hours-airports-down")
    }

    @Test
    @Config(qualifiers = PHONE, fontScale = 2f)
    fun bismarckWithLargeLetters() {
        pictures.open(bismarck, "Bismarck").awaitAll().show(R.id.btnViewDays)
        pictures.save("days-bismarck-letters-x2")
    }

    @Test
    fun theForecastInUseInFourMoreThemes() {
        val themes = mapOf(
            "jade" to LocationPreferences.THEME_JADE, "grove" to LocationPreferences.THEME_ORANGE_GROVE,
            "frost" to LocationPreferences.THEME_FROST, "heron" to LocationPreferences.THEME_HARDY_HERON
        )
        for ((name, theme) in themes) {
            pictures.open(regina, "Regina", theme).awaitAll().show(R.id.btnViewForecasts)
            pictures.save("forecasts-$name")
        }
    }

    @Test
    fun lists() {
        pictures.open(regina, "Regina").awaitAll().show(R.id.btnViewDays).tap(R.id.btnChartList)
        pictures.save("days-list")
        screen.show(R.id.btnViewForecasts)
        pictures.save("forecasts-list")
    }

    @Test
    fun loading() {
        val open = pictures.open(regina, "Regina").awaitAll()
        open.tap(R.id.btnViewDays)
        pictures.save("days-loading")
    }

    @Test
    @Config(qualifiers = PHONE, fontScale = 2f)
    fun largeLetters() {
        pictures.open(regina, "Regina", LocationPreferences.THEME_LIGHT).awaitAll()
        saveAll("letters-x2")
    }

    @Test
    @Config(qualifiers = "fr-w891dp-h411dp-land-xhdpi")
    fun inFrench() {
        pictures.open(regina, "Regina", LocationPreferences.THEME_LIGHT).awaitAll()
        saveAll("fr")
    }

    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xhdpi")
    fun aSmallPhone() {
        pictures.open(regina, "Regina").awaitAll()
        saveAll("640x360")
    }

    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xhdpi", fontScale = 2f)
    fun aSmallPhoneWithLargeLetters() {
        pictures.open(regina, "Regina").awaitAll()
        saveAll("640x360-x2")
        screen.show(R.id.btnViewDays).tap(R.id.btnChartList)
        pictures.save("days-list-640x360-x2")
    }

    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xhdpi")
    fun unfolded() {
        pictures.open(regina, "Regina").awaitAll()
        saveAll("673x841")
    }

    @Test
    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    fun aTablet() {
        pictures.open(regina, "Regina").awaitAll()
        saveAll("1280x800")
    }
}
