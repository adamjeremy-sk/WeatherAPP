// Draws the front page with its clock and globe: themes, languages, large letters, a place far away, a warning, an old forecast and none. Runs only when UNIT_PICTURES names a folder; UNIT_TIME is written into the names.
package com.weatherapp.libre

import android.graphics.Bitmap
import android.graphics.Canvas
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CurrentWeatherPictureTest {

    private val folder = System.getenv("UNIT_PICTURES")?.let(::File)
    private val time = System.getenv("UNIT_TIME") ?: "now"
    private val localeBefore = Locale.getDefault()
    private lateinit var screen: MainScreenHarness

    private val regina = LocationItem(id = 7L, name = "Regina", admin1 = "Saskatchewan", country = "Canada", countryCode = "CA", latitude = 50.45, longitude = -104.62)

    @Before
    fun setUp() = assumeTrue("UNIT_PICTURES is not set", folder != null)

    @After
    fun tearDown() {
        if (::screen.isInitialized) screen.close()
        endOfLook(localeBefore)
    }

    private fun start(look: Look, theme: Int, place: LocationItem = regina, hasForecast: Boolean = true, zone: ZoneId = ZoneId.of("America/Regina"), minutesOld: Long = 0) {
        if (::screen.isInitialized) screen.close()
        look.set()
        screen = MainScreenHarness()
        screen.setAnimations(false)
        screen.preferences.saveThemeMode(theme)
        screen.preferences.saveTabLocation(0, place)
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        if (!hasForecast) return
        val now = minutesAgo(minutesOld)
        val json = forecastJson(zone, now, 5.5, windDirection = 270, uv = 0.6)
            .replace(""""weather_code":3,""", """"weather_code":2,"wind_gusts_10m":42.0,"airQualityIndex":23,""")
            .replace("\"wind_speed_10m\":10.0", "\"wind_speed_10m\":24.0").replace("\"visibility\":9000", "\"visibility\":24100")
            .replace(Regex("\"temperature_2m_max\":\\[20.0"), "\"temperature_2m_max\":[7.0").replace(Regex("\"temperature_2m_min\":\\[0"), "\"temperature_2m_min\":[-4")
        screen.preferences.storeForecastFile(place, json, now.toEpochMilli())
    }

    private fun save(name: String) {
        screen.phoneIn("America/Regina")
        screen.open()
        val view = screen.main.binding.root
        repeat(12) {
            shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(50))
            Thread.sleep(40) // what is worked out off the main thread
        }
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        File(folder, "$time-$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun themes() {
        val themes = mapOf(
            "dark" to LocationPreferences.THEME_DARK, "light" to LocationPreferences.THEME_LIGHT,
            "crema" to LocationPreferences.THEME_CREMA, "aurora" to LocationPreferences.THEME_AURORA
        )
        for ((name, theme) in themes) {
            start(Look("en", 1f), theme)
            save("360-$name")
        }
    }

    @Test
    fun widerPhoneLanguagesAndStates() {
        assumeTrue(System.getenv("UNIT_ALL") != null)
        val dark = LocationPreferences.THEME_DARK
        val light = LocationPreferences.THEME_LIGHT
        start(Look("en", 1f, 411), dark)
        save("411-dark")
        start(Look("en", 1f, 411), light)
        save("411-light")
        start(Look("de", 1f), light)
        save("360-german")
        start(Look("ru", 1f), dark)
        save("360-russian")
        start(Look("fr", 1f), LocationPreferences.THEME_FROST)
        save("360-french")
        for ((language, theme) in listOf("en" to dark, "de" to light, "ru" to dark)) {
            start(Look(language, 2f), theme)
            org.robolectric.RuntimeEnvironment.setQualifiers("+h2600dp")
            save("360-letters-200-$language")
        }
        start(Look("en", 1f, 411), dark, place = sydney, zone = sydneyZone)
        save("411-sydney-dark")
        start(Look("de", 1f), light, place = sydney, zone = sydneyZone)
        save("360-sydney-german")
        start(Look("en", 1f), light, minutesOld = 180)
        save("360-old-forecast")
        start(Look("en", 1f), light, place = regina.copy(latitude = 50.46), hasForecast = false) // no other picture has stored one there
        save("360-no-forecast")
        start(Look("en", 1f), dark, place = regina.copy(name = "Saint-Louis-du-Ha! Ha!", latitude = 47.67, longitude = -68.77))
        save("360-long-name")
        start(Look("en", 1f), light)
        screen.preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        GlobalAlertCache.writeAlertsForLocation(screen.app, regina, listOf(warning()))
        save("360-warning")
    }

    private fun warning() = UnifiedAlert(
        "a", AlertSource.ECCC, regina.latitude, regina.longitude, AlertSeverity.ORANGE, "Blowing Snow Advisory", "Blowing Snow Advisory in effect",
        "Poor visibility in blowing snow is expected.", "Be prepared to adjust your driving.", null,
        Instant.now().plusSeconds(7200).toString(), "City of Regina", sent = Instant.now().toString()
    )
}
