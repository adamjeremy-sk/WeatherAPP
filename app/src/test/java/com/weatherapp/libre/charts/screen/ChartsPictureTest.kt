// Draws the hours of the charts screen and the ways into it, to look at. Runs only where ChartsPictures has its folders.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainScreenHarness
import com.weatherapp.libre.R
import com.weatherapp.libre.charts.ChartPlace
import com.weatherapp.libre.charts.berlin
import com.weatherapp.libre.charts.bismarck
import com.weatherapp.libre.charts.lhasa
import com.weatherapp.libre.charts.regina
import com.weatherapp.libre.edmonton
import com.weatherapp.libre.edmontonZone
import com.weatherapp.libre.minutesAgo
import com.weatherapp.libre.storeForecast
import android.view.View
import android.view.ViewGroup
import com.weatherapp.libre.Look
import com.weatherapp.libre.charts.ChartStore
import com.weatherapp.libre.endOfLook
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartsPictureTest {

    private lateinit var pictures: ChartsPictures
    private val services get() = pictures.services
    private val screen get() = pictures.screen

    @Before
    fun setUp() {
        pictures = ChartsPictures()
    }

    @After
    fun tearDown() {
        if (::pictures.isInitialized) pictures.close()
    }

    private fun open(place: ChartPlace, name: String, theme: Int = LocationPreferences.THEME_DARK) = pictures.open(place, name, theme)
    private fun save(name: String) = pictures.save(name)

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

    /** The main page with the row of the charts, all sections closed. */
    @Test
    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    fun theWayIn() {
        val localeBefore = Locale.getDefault()
        for ((name, theme, look) in listOf(
            Triple("light", LocationPreferences.THEME_LIGHT, Look("en", 1f)), Triple("dark", LocationPreferences.THEME_DARK, Look("en", 1f)),
            Triple("de-x2", LocationPreferences.THEME_LIGHT, Look("de", 2f))
        )) {
            look.set()
            val main = MainScreenHarness()
            main.setAnimations(false)
            main.preferences.saveThemeMode(theme)
            main.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.0)
            val store = ChartStore(main.app)
            store.write(store.nameFor(edmonton.latitude, edmonton.longitude, "closest"), "${LocalDate.now(edmontonZone)}\t${if (name == "light") "GEM" else "ECMWF,GEM,GFS"}")
            main.open()
            main.tap(InlineSubTab.SEVEN_DAY)
            val row = main.main.findViewById<ViewGroup>(R.id.layoutSections)
            main.main.binding.scrollMain.scrollTo(0, row.top + (row.parent as View).top)
            repeat(10) {
                main.idle()
                Thread.sleep(20)
            }
            main.main.binding.scrollMain.scrollTo(0, 100_000)
            main.idle()
            pictures.save("way-in-$name", main.main.binding.root)
            main.close()
        }
        endOfLook(localeBefore)
    }

    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xhdpi")
    fun aSmallPhone() {
        open(regina, "Regina").awaitAll()
        save("hours-640x360")
    }
}
