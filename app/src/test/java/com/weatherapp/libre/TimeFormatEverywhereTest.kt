// Tests that every place that shows a time of day follows the phone's 12/24-hour setting, in English and in French.
package com.weatherapp.libre

import android.app.Application
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.alerts.AlertNotificationHelper
import com.weatherapp.libre.alerts.AlertTime
import com.weatherapp.libre.alerts.DisplayAlert
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacDay
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.EclipseContacts
import com.weatherapp.libre.lunar.EclipseType
import com.weatherapp.libre.lunar.LunarEclipseInfo
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSettings
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * The forms are those of the decision: 16:18 or 4:18 PM, the letters of AM and PM in the language. Where the day or the
 * hour of the run decides which times are on the screen, only their form is read. Each test names every place that is wrong.
 */
@RunWith(RobolectricTestRunner::class)
abstract class TimeFormatCases(private val is24Hour: Boolean) {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val themed: Context get() = ContextThemeWrapper(app, R.style.Theme_WeatherAPP)
    private val toronto: ZoneId = ZoneId.of("America/Toronto")
    private val ottawa = LocationItem(
        id = 1L, name = "Ottawa", admin1 = "Ontario", country = "Canada", countryCode = "CA", latitude = 45.4215, longitude = -75.6972
    )
    private val wrong = mutableListOf<String>()
    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(toronto))
        ShadowSettings.set24HourTimeFormat(is24Hour)
    }

    @After
    fun tearDown() = TimeZone.setDefault(savedZone)

    private fun local(text: String): Instant = LocalDateTime.parse(text).atZone(toronto).toInstant()

    /** [time], given with 24 hours, in the form that the phone asks for. */
    private fun t(time: String): String =
        LocalTime.parse(time).format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.getDefault()))

    /** The space within a time may be one at which no line is broken. */
    private fun String.plain() = replace('\u00a0', ' ')

    private fun expect(place: String, text: String, vararg times: String) {
        for (time in times) if (t(time) !in text.plain()) wrong += "$place: '${t(time)}' is not in '${text.plain()}'"
    }

    /** Every time of day in [text] has the form that the phone asks for, and there is one. */
    private fun expectForm(place: String, text: String) {
        val halves = listOf(LocalTime.MIN, LocalTime.NOON).map { it.format(DateTimeFormatter.ofPattern("a", Locale.getDefault())) }
        val marked = halves.joinToString("|") { Regex.escape(it) }
        val times = Regex("""\d{1,2}:\d{2}( ($marked))?""").findAll(text.plain()).map { it.value }.toList()
        val form = Regex(if (is24Hour) """\d{2}:\d{2}""" else """([1-9]|1[0-2]):\d{2} ($marked)""")
        if (times.isEmpty() || !times.all(form::matches)) wrong += "$place: $times in '${text.plain()}'"
    }

    private fun assertAllRight() = assertEquals("", wrong.joinToString("\n"))

    private fun View.textOf(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun <H : RecyclerView.ViewHolder> RecyclerView.Adapter<H>.row(position: Int = 0, expand: Int? = null): View {
        val holder = createViewHolder(FrameLayout(themed), getItemViewType(position))
        bindViewHolder(holder, position)
        if (expand != null) {
            holder.itemView.let { it.findViewById<View>(expand) ?: it }.performClick()
            bindViewHolder(holder, position)
        }
        return holder.itemView
    }

    private fun dialogText(): String {
        shadowOf(Looper.getMainLooper()).idle()
        return (ShadowDialog.getLatestDialog() as AlertDialog).findViewById<TextView>(android.R.id.message)!!.text.toString()
    }

    @Test
    fun midnightAndNoon() {
        val midnight = timeOfDay(app, local("2026-06-21T00:00"), toronto)
        val noon = timeOfDay(app, local("2026-06-21T12:00"), toronto)
        val halves = listOf(LocalTime.MIN, LocalTime.NOON).map { it.format(DateTimeFormatter.ofPattern("a", Locale.getDefault())) }
        assertEquals(if (is24Hour) "00:00" else "12:00 ${halves[0]}", midnight)
        assertEquals(if (is24Hour) "12:00" else "12:00 ${halves[1]}", noon)
        if (Locale.getDefault().language == "en") {
            assertEquals(if (is24Hour) listOf("00:00", "12:00") else listOf("12:00 AM", "12:00 PM"), listOf(midnight, noon))
        }
    }

    @Test
    fun theSunAndMoonPages() {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        activity.setTheme(R.style.Theme_WeatherAPP)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        val preferences = LocationPreferences(activity)
        preferences.saveSolarAlarmLeadMinutes(10)
        val manager = AstronomyDisplayManager(activity, binding, preferences)
        val phases = SolarPhaseAdapter()
        manager.inlineSolarPhaseAdapter = phases
        manager.setLocation(ottawa, toronto.id)
        manager.inlineGoldenDate = LocalDate.of(2026, 6, 21)
        manager.updateInlineGoldenHourDisplay(ottawa, local("2026-01-01T12:00"))
        for (position in 0 until phases.itemCount) expectForm("Natural Light", phases.row(position).textOf(R.id.tvPhaseTimeRange))

        val start = local("2026-06-21T18:30:40")
        manager.promptSetSolarAlarm(
            SolarPhaseDetail(1, "Sunset", SolarPhaseKind.SUNSET, "", "", "", startInstant = start, endInstant = start),
            local("2026-06-21T12:00")
        )
        expect("alarm question", dialogText(), "18:31", "18:21")

        val from = local("2026-06-20T22:45")
        val to = local("2026-06-21T00:08")
        val darkSky = DarkSkyWindowAdapter()
        darkSky.submitList(listOf(DarkSkyWindow(from, to, 83, "Good", 10, "")), isMultiNight = false, zoneId = toronto)
        val window = darkSky.row().textOf(R.id.tvWindowTimeRange)
        assertEquals("${t("22:45")} – ${t("00:08")}", window.plain())

        val nights = NightVisibilityPeriodAdapter()
        nights.submitList(listOf(VisibilityPeriod(from, to, "Low Light", 0.1, 1.0, "", null)), isMultiNight = false, zoneId = toronto)
        expect("Night Visibility", nights.row().textOf(R.id.tvPeriodTimeRange), "22:45", "00:08")

        fun at(time: String) = local("2026-06-21T$time")
        val solunar = SolunarDayAdapter()
        solunar.submitList(
            listOf(
                SolunarDaySummary(
                    date = LocalDate.of(2026, 6, 21), phaseName = "", illumination = 0.5,
                    moonrise = at("12:10"), moonset = at("23:11"), transit = at("17:12"), nadir = at("05:13"),
                    majorPeriods = listOf(SolunarPeriod(at("16:14"), at("18:15"), "Major", "Transit")),
                    minorPeriods = listOf(SolunarPeriod(at("11:16"), at("12:17"), "Minor", "Moonrise")),
                    rating = 1, ratingLabel = ""
                )
            ),
            zoneId = toronto
        )
        val day = solunar.row(expand = View.NO_ID)
        expect("Solunar rise and set", day.textOf(R.id.tvSolunarMoonRiseSet), "12:10", "23:11")
        expect("Solunar transit and nadir", day.textOf(R.id.tvSolunarTransitNadir), "17:12", "05:13")
        expect("Solunar major", day.textOf(R.id.tvSolunarMajorPeriods), "16:14", "18:15")
        expect("Solunar minor", day.textOf(R.id.tvSolunarMinorPeriods), "11:16", "12:17")

        val contacts = EclipseContacts(at("20:01"), at("21:02"), at("22:03"), at("22:04"), at("23:05"), at("23:06"))
        val calendar = LunarDayAdapter()
        calendar.submitData(
            listOf(
                MoonAlmanacDay(
                    date = LocalDate.of(2026, 6, 21), primaryPhase = MoonPhaseCalculator.phaseAt(at("12:00")), distanceKm = 400000.0,
                    eclipseInfo = LunarEclipseInfo(EclipseType.TOTAL, 1.1, contacts, at("22:00")),
                    moonrise = at("20:10"), moonset = at("05:02"), exactPhasePeakTime = at("23:30")
                )
            ),
            1, toronto
        )
        val moonDay = calendar.row(expand = R.id.cardLunarDay)
        expect("Lunar Calendar peak", moonDay.textOf(R.id.tvIlluminationText), "23:30")
        expect("Lunar Calendar rise and set", moonDay.textOf(R.id.tvMoonriseSet), "20:10", "05:02")
        expect("eclipse contacts", moonDay.textOf(R.id.tvEclipseContacts), "20:01", "21:02", "22:03", "22:04", "23:05", "23:06")

        val days = DayForecastAdapter()
        days.setLocation(ottawa, toronto.id)
        days.submitList(
            listOf(
                DayForecast(
                    dateString = "2026-06-21", dayOfWeek = "", formattedDate = "", weatherCode = 0, weatherDescription = "",
                    iconEmoji = "", tempMax = 1.0, tempMin = 0.0, windSpeedMaxKmH = 0.0, uvIndexMax = 0.0, humidityPct = 0,
                    visibilityMeters = 0.0, cloudCoverPct = 0, airQualityIndex = 0, isExpanded = true,
                    solarSummary = SolarDaySummary(at("05:15"), at("20:55"))
                )
            )
        )
        expect("day row", days.row().textOf(R.id.tvExpandedSunriseSunset), "05:15", "20:55")
        days.stop()
        assertAllRight()
    }

    @Test
    fun theMainScreenAndItsDialogs() {
        val screen = MainScreenHarness()
        try {
            screen.setAnimations(false)
            screen.phoneIn("America/Edmonton")
            screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
            screen.open()
            expectForm("today card, now", screen.text(R.id.tvSelectedDateHeader))
            screen.tap(InlineSubTab.HOURLY)
            val hours = screen.rowsOf(R.id.rvInlineHourly).flatten().filter { ':' in it }
            expectForm("hourly list", hours.joinToString(" "))
            screen.close()

            screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(180), 5.5)
            screen.preferences.saveCacheTtlEnabled(true)
            screen.open()
            screen.awaitFailedLoad()
            expectForm("forecast from", screen.text(R.id.tvSelectedDateHeader))
            screen.main.findViewById<View>(R.id.layoutHeroSection).performClick()
            expectForm("dialog about the data", dialogText())
            screen.main.findViewById<View>(R.id.layoutMetricMoon).performClick()
            expectForm("Moon dialog", dialogText())
        } finally {
            screen.close()
        }
        assertAllRight()
    }

    @Test
    fun theWidget() {
        initializeWorkManagerWithoutWidgetSync(app)
        val preferences = LocationPreferences(app)
        preferences.saveTabCount(1)
        preferences.saveTabLocation(0, ottawa)
        val now = local("2026-06-20T16:00")
        val json = """{"latitude": 45.4215, "longitude": -75.6972, "timezone": "America/Toronto", "current": {"weather_code": 2}}"""
        preferences.storeForecastFile(ottawa, json, now.toEpochMilli(), preferences.getActiveModelForLocation(ottawa))
        val manager = shadowOf(AppWidgetManager.getInstance(app))
        val id = manager.createWidget(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(app, WeatherWidgetProvider4x2::class.java)
            it.initialLayout = R.layout.widget_layout_4x2
        })
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(app, id, Clock.fixed(now, ZoneOffset.UTC), isAfterSync = true) }
        shadowOf(app.mainLooper).idle()
        val view = manager.getViewFor(id)
        val lines = mapOf(
            "sunrise" to R.id.tv_widget_sunrise,
            // With AM and PM the sunset is on the second line of the sunrise's view
            "sunset" to if (is24Hour) R.id.tv_widget_sunset else R.id.tv_widget_sunrise, "moonrise" to R.id.tv_widget_moonrise,
            "moonset" to R.id.tv_widget_moonset, "transit and nadir" to R.id.tv_widget_lunar_timings,
            "dark sky" to R.id.tv_widget_dark_sky_period
        )
        for ((name, line) in lines) expectForm("widget $name", view.textOf(line))
        assertAllRight()
    }

    @Test
    fun theAlerts() {
        val preferences = LocationPreferences(app)
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val alert = UnifiedAlert(
            id = "a", source = AlertSource.ECCC, locationLat = ottawa.latitude, locationLon = ottawa.longitude,
            severity = AlertSeverity.RED, eventNative = "Tornado", headline = "h", description = null, instruction = null,
            onset = null, expires = "2099-06-21T16:18:40-04:00", areaDesc = "Ottawa", sent = "2026-06-21T09:05:40-04:00"
        )
        GlobalAlertCache.writeAlertsForLocation(app, ottawa, listOf(alert))
        val shown = DisplayAlert.activeAt(app, preferences, ottawa, local("2026-06-21T12:00")).single()
        expect("banner and details", shown.times.orEmpty(), "09:05", "16:18")

        AlertNotificationHelper.postUnifiedAlertNotification(app, alert, ottawa, toronto.id)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = shadowOf(manager).allNotifications.single()
        expect("notification", posted.extras.getCharSequence("android.bigText").toString(), "16:18")

        val logged = AlertTime.formatter(app, withZone = false).format(local("2026-06-21T09:05:40").atZone(toronto))
        expect("alert log", logged, "09:05")
        assertAllRight()
    }
}

@Config(sdk = [34], qualifiers = "en")
class TimeFormatEnglish12HourTest : TimeFormatCases(is24Hour = false)

@Config(sdk = [34], qualifiers = "en")
class TimeFormatEnglish24HourTest : TimeFormatCases(is24Hour = true)

@Config(sdk = [34], qualifiers = "fr")
class TimeFormatFrench12HourTest : TimeFormatCases(is24Hour = false)

@Config(sdk = [34], qualifiers = "fr")
class TimeFormatFrench24HourTest : TimeFormatCases(is24Hour = true)
