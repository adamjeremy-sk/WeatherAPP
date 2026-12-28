// Draws the front page with its clock and globe: themes, languages, large letters, a place far away, a warning, an old forecast and none. Runs only when UNIT_PICTURES names a folder; UNIT_TIME is written into the names.
package com.weatherapp.libre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import androidx.core.os.bundleOf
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
import org.robolectric.shadows.ShadowChoreographer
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
        screen.preferences.storeForecastFile(place, withHoursLikeADay(json), now.toEpochMilli())
    }

    /** Colder and clearer at night, with wind in the morning. */
    private fun withHoursLikeADay(json: String): String {
        fun hourly(name: String, value: (Int) -> Any) = "\"$name\":[${List(192) { value(it % 24) }.joinToString(",")}],"
        val degrees = { hour: Int -> 1.5 + 5.5 * kotlin.math.cos((hour - 15) * Math.PI / 12) }
        return json.replace(Regex("(\"hourly\":\\{\"time\":\\[[^\\]]*]),\"temperature_2m\":\\[[^\\]]*],"), "$1,")
            .replace(
                "\"hourly\":{",
                "\"hourly\":{" + hourly("temperature_2m") { "%.1f".format(Locale.US, degrees(it)) } + hourly("apparent_temperature") { "%.1f".format(Locale.US, degrees(it) - 3) } +
                    hourly("weather_code") { if (it in 5..11) 71 else if (it in 12..17) 2 else 0 } + hourly("relative_humidity_2m") { 80 - it } +
                    hourly("visibility") { if (it in 5..11) 4200 else 24100 } + hourly("wind_gusts_10m") { 20 + it }
            )
    }

    /** [playedTo]: the hours from now at which the bar stands; [isPlaying]: it plays on from there. */
    private fun save(name: String, playedTo: Double? = null, isPlaying: Boolean = false) {
        screen.phoneIn("America/Regina")
        screen.open()
        val controls = screen.main.binding.sectionPlayDay
        if (playedTo != null) {
            controls.barDay.performAccessibilityAction(
                AccessibilityAction.ACTION_SET_PROGRESS.id, bundleOf(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE to (playedTo * 60).toFloat())
            )
        }
        val view = screen.main.binding.root
        repeat(12) {
            shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(50))
            Thread.sleep(40) // what is worked out off the main thread
        }
        if (isPlaying) {
            controls.btnPlayDay.performClick()
            shadowOf(screen.app.mainLooper).idleFor(Duration.ofMillis(100)) // laid out with the new texts
        }
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        drawWithTheGlobe(picture)
        File(folder, "$time-$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The globe is drawn on another thread, so again until it shows this moment. */
    private fun drawWithTheGlobe(picture: Bitmap) {
        screen.await("the globe") {
            picture.eraseColor(0)
            screen.main.binding.root.draw(Canvas(picture))
            screen.main.binding.globe.isUpToDate
        }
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
        for (width in listOf(800, 1280)) {
            start(Look("en", 1f, width), dark)
            save("$width-wide", 5.0)
        }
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

    /** "Play the day": before, in the evening, at night and in the morning, playing and standing. */
    @Test
    fun playedDay() {
        val themes = mapOf(
            "dark" to LocationPreferences.THEME_DARK, "light" to LocationPreferences.THEME_LIGHT,
            "crema" to LocationPreferences.THEME_CREMA, "aurora" to LocationPreferences.THEME_AURORA
        )
        for ((name, theme) in themes) for (hours in listOf(1.0, 7.0, 17.0)) {
            start(Look("en", 1f, 411), theme)
            save("411-played-${hours.toInt()}h-$name", hours, isPlaying = hours == 7.0)
        }
        for ((language, letters) in listOf("de" to 1f, "ru" to 1f, "fr" to 1f, "de" to 2f, "ru" to 2f)) {
            start(Look(language, letters), LocationPreferences.THEME_LIGHT)
            if (letters > 1f) org.robolectric.RuntimeEnvironment.setQualifiers("+h2800dp")
            save("360-played-7h-$language-${(letters * 100).toInt()}", 7.0)
        }
        start(Look("en", 1f, 411), LocationPreferences.THEME_DARK, place = sydney, zone = sydneyZone)
        save("411-played-7h-sydney", 7.0)
        start(Look("en", 1f, 411), LocationPreferences.THEME_LIGHT, place = regina.copy(latitude = 50.47), hasForecast = false)
        save("411-played-7h-no-forecast", 7.0)
    }

    /** The 20 seconds as pictures, 15 a second, when UNIT_FILM names a folder for them. */
    @Test
    fun film() {
        val frames = System.getenv("UNIT_FILM")?.let(::File)
        assumeTrue(frames != null)
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        start(Look("en", 1f, 411), LocationPreferences.THEME_DARK)
        screen.setAnimations(true)
        save("411-film-start")
        val view = screen.main.binding.root
        val picture = Bitmap.createBitmap(view.width, FILM_HEIGHT, Bitmap.Config.ARGB_8888)
        for (frame in 0 until 22 * 15) {
            if (frame == 10) screen.main.binding.sectionPlayDay.btnPlayDay.performClick()
            shadowOf(screen.app.mainLooper).idleFor(Duration.ofNanos(1_000_000_000L / 15))
            drawWithTheGlobe(picture)
            File(frames, "%04d.png".format(frame)).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private companion object {
        const val FILM_HEIGHT = 1720
    }

    private fun warning() = UnifiedAlert(
        "a", AlertSource.ECCC, regina.latitude, regina.longitude, AlertSeverity.ORANGE, "Blowing Snow Advisory", "Blowing Snow Advisory in effect",
        "Poor visibility in blowing snow is expected.", "Be prepared to adjust your driving.", null,
        Instant.now().plusSeconds(7200).toString(), "City of Regina", sent = Instant.now().toString()
    )
}
