// Tests that sun and moon times are shown and handed over as the nearest minute, in the place's zone and on the place's date.
package com.weatherapp.libre

import androidx.lifecycle.lifecycleScope
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.DialogInterface
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.almanac.LunarCacheManager
import com.weatherapp.libre.almanac.MoonAlmanacDay
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.EclipseContacts
import com.weatherapp.libre.lunar.EclipseType
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.LunarEclipseInfo
import com.weatherapp.libre.lunar.MoonEventType
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.TimeZone

/**
 * The expected minute is always the nearest one. Where a time comes from the app's own astronomy, the test takes the
 * instant from the engine (measured by the golden tests) and rounds it itself; only the showing of it is under test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ShownAstronomyTimesTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val themed: Context get() = ContextThemeWrapper(context, R.style.Theme_WeatherAPP)

    private val toronto: ZoneId = ZoneId.of("America/Toronto")
    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")
    private val ottawa = LocationItem(
        id = 1L, name = "Ottawa", admin1 = "Ontario", country = "Canada", latitude = 45.4215, longitude = -75.6972
    )

    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        ShadowSettings.set24HourTimeFormat(true)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(savedZone)
    }

    private fun phoneIn(zone: ZoneId) = TimeZone.setDefault(TimeZone.getTimeZone(zone))

    /** The minute an almanac prints: from 30 seconds on, the next one. */
    private fun almanacMinute(instant: Instant, zone: ZoneId): String =
        instant.plusSeconds(30).truncatedTo(ChronoUnit.MINUTES).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))

    private fun local(text: String, zone: ZoneId = toronto): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun Instant.isLateInItsMinute() = epochSecond % 60 >= 40

    private fun sunrise(date: LocalDate): Instant =
        SolarLightingEngine.calculateSolarLightingPhases(date, toronto, Observer(ottawa.latitude, ottawa.longitude))
            .sunriseBeforeNoon!!.instantUtc

    private fun sunset(date: LocalDate): Instant =
        SolarLightingEngine.calculateSolarLightingPhases(date, toronto, Observer(ottawa.latitude, ottawa.longitude))
            .sunsetAfterNoon!!.instantUtc

    private fun moonrise(date: LocalDate): Instant? =
        LunarCalculator.moonEventsForLocalDate(date, toronto, Observer(ottawa.latitude, ottawa.longitude))
            .firstOrNull { it.type == MoonEventType.MOONRISE }?.instantUtc

    /** The first date from 1 March 2026 on which all the [times] are 40 seconds or more into their minute. */
    private fun dateWithLateSeconds(vararg times: (LocalDate) -> Instant?): LocalDate =
        generateSequence(LocalDate.of(2026, 3, 1)) { it.plusDays(1) }.take(366)
            .first { date -> times.all { it(date)?.isLateInItsMinute() == true } }

    private fun <H : RecyclerView.ViewHolder> RecyclerView.Adapter<H>.row(expand: Int? = null): View {
        val holder = createViewHolder(FrameLayout(themed), 0)
        bindViewHolder(holder, 0)
        if (expand != null) {
            holder.itemView.let { it.findViewById<View>(expand) ?: it }.performClick()
            bindViewHolder(holder, 0)
        }
        return holder.itemView
    }

    private fun View.textOf(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun assertShows(text: String, vararg parts: String) {
        for (part in parts) assertTrue("'$part' is not in '$text'", part in text)
    }

    private fun newActivity(): AppCompatActivity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()

    private fun newManager(activity: AppCompatActivity): AstronomyDisplayManager {
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        return AstronomyDisplayManager(activity, binding, LocationPreferences(activity))
    }

    // Main card, alarm and lists

    @Test
    fun mainCard_showsTheNearestMinute() {
        val activity = newActivity()
        ShadowSettings.set24HourTimeFormat(true)
        assertEquals("05:15", timeOfDay(activity, local("2026-06-21T05:14:40"), toronto))
        ShadowSettings.set24HourTimeFormat(false)
        assertEquals("9:00 PM", timeOfDay(activity, local("2026-06-21T20:59:40"), toronto))
    }

    @Test
    fun alarmOfASunPhase_isSetFromTheShownMinute() {
        phoneIn(toronto)
        val activity = newActivity()
        LocationPreferences(activity).saveSolarAlarmLeadMinutes(10)
        val manager = newManager(activity)
        manager.setLocation(ottawa, toronto.id)
        val start = local("2026-06-21T18:30:40")
        val sunset = SolarPhaseDetail(1, "Sunset", SolarPhaseKind.SUNSET, "", "", "", startInstant = start, endInstant = start)
        manager.promptSetSolarAlarm(sunset)
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertShows(dialog.findViewById<TextView>(android.R.id.message)!!.text.toString(), "(18:31)", "18:21")

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(18, intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(21, intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
    }

    @Test
    fun naturalLightList_showsSunriseAndSunsetRoundedUp() {
        val date = dateWithLateSeconds(::sunrise, ::sunset)
        val rows = naturalLightRows(date, toronto, Observer(ottawa.latitude, ottawa.longitude), local("2026-01-01T12:00"), is24Hour = true)
        fun shown(kind: SolarPhaseKind): String {
            val adapter = SolarPhaseAdapter()
            adapter.submitList(rows.filter { it.kind == kind })
            return adapter.row().textOf(R.id.tvPhaseTimeRange)
        }
        val rise = almanacMinute(sunrise(date), toronto)
        val set = almanacMinute(sunset(date), toronto)
        assertEquals(rise, shown(SolarPhaseKind.SUNRISE))
        assertEquals(set, shown(SolarPhaseKind.SUNSET))
        assertEquals("$rise – $set", shown(SolarPhaseKind.DAYTIME))
    }

    @Test
    fun sevenDayList_showsSunAndMoonTimesRoundedUp() {
        val date = dateWithLateSeconds(::moonrise)
        val adapter = DayForecastAdapter()
        adapter.setLocation(ottawa, toronto.id)
        adapter.submitList(
            listOf(
                DayForecast(
                    dateString = date.toString(), dayOfWeek = "", formattedDate = "", weatherCode = 0, weatherDescription = "",
                    iconEmoji = "", tempMax = 1.0, tempMin = 0.0, windSpeedMaxKmH = 0.0, uvIndexMax = 0.0, humidityPct = 0,
                    visibilityMeters = 0.0, cloudCoverPct = 0, airQualityIndex = 0, isExpanded = true,
                    solarSummary = SolarDaySummary(local("2026-06-21T05:14:40"), local("2026-06-21T20:54:40"))
                )
            )
        )
        idleMainLooperUntil { adapter.row().textOf(R.id.tvExpandedMoonAzimuth) != "——" }
        val row = adapter.row()
        assertEquals("05:15 / 20:55", row.textOf(R.id.tvExpandedSunriseSunset))
        assertShows(row.textOf(R.id.tvExpandedMoonAzimuth), almanacMinute(moonrise(date)!!, toronto))
    }

    @Test
    fun darkSkyList_showsTheNearestMinute() {
        val adapter = DarkSkyWindowAdapter()
        val window = DarkSkyWindow(local("2026-06-20T23:59:40"), local("2026-06-21T03:02:40"), 183, "Good", 10, "")
        adapter.submitList(listOf(window), isMultiNight = true, zoneId = toronto)
        val row = adapter.row()
        assertEquals("00:00 – 03:03", row.textOf(R.id.tvWindowTimeRange))
        assertEquals("the date of the shown start", "SUN, JUN 21", row.textOf(R.id.tvWindowDateHeader))
    }

    @Test
    @Config(qualifiers = "fr")
    fun darkSkyList_namesTheInterferenceIndexInFrench() {
        val adapter = DarkSkyWindowAdapter()
        val window = DarkSkyWindow(local("2026-06-20T23:00"), local("2026-06-21T02:00"), 180, "Good", 10, "")
        adapter.submitList(listOf(window), isMultiNight = false, zoneId = toronto)
        assertEquals("3\u202fh 0\u202fmin • Indice 10/100", adapter.row().textOf(R.id.tvWindowDuration))
    }

    @Test
    @Config(qualifiers = "fr")
    fun solunarList_namesAnEmptyPeriodListInFrench() {
        val adapter = SolunarDayAdapter()
        val day = SolunarDaySummary(
            date = LocalDate.of(2026, 6, 21), phaseName = "", illumination = 0.5, moonrise = null, moonset = null,
            transit = null, nadir = null, majorPeriods = emptyList(), minorPeriods = emptyList(), rating = 1, ratingLabel = ""
        )
        adapter.submitList(listOf(day), zoneId = toronto)
        val row = adapter.row(expand = View.NO_ID)
        assertEquals("Majeure\u00a0: Aucune", row.textOf(R.id.tvSolunarMajorPeriods))
        assertEquals("Mineure\u00a0: Aucune", row.textOf(R.id.tvSolunarMinorPeriods))
    }

    @Test
    fun nightVisibilityList_showsTheNearestMinute() {
        val adapter = NightVisibilityPeriodAdapter()
        val period = VisibilityPeriod(local("2026-06-20T23:59:40"), local("2026-06-21T03:02:40"), "Low Light", 0.1, 1.0, "", null)
        adapter.submitList(listOf(period), isMultiNight = true, zoneId = toronto)
        val row = adapter.row()
        assertEquals("00:00 – 03:03", row.textOf(R.id.tvPeriodTimeRange))
        assertEquals("the date of the shown start", "SUN, JUN 21", row.textOf(R.id.tvPeriodDateHeader))
    }

    @Test
    fun solunarList_showsTheNearestMinute() {
        fun at(time: String) = local("2026-06-21T$time")
        val adapter = SolunarDayAdapter()
        val day = SolunarDaySummary(
            date = LocalDate.of(2026, 6, 21), phaseName = "", illumination = 0.5,
            moonrise = at("12:10:40"), moonset = at("23:11:40"), transit = at("17:12:40"), nadir = at("05:13:40"),
            majorPeriods = listOf(SolunarPeriod(at("16:14:40"), at("18:15:40"), "Major", "Transit")),
            minorPeriods = listOf(SolunarPeriod(at("11:16:40"), at("12:17:40"), "Minor", "Moonrise")),
            rating = 1, ratingLabel = ""
        )
        adapter.submitList(listOf(day), zoneId = toronto)
        val row = adapter.row(expand = View.NO_ID)
        assertShows(row.textOf(R.id.tvSolunarMoonRiseSet), "12:11", "23:12")
        assertShows(row.textOf(R.id.tvSolunarTransitNadir), "17:13", "05:14")
        assertShows(row.textOf(R.id.tvSolunarMajorPeriods), "16:15 – 18:16")
        assertShows(row.textOf(R.id.tvSolunarMinorPeriods), "11:17 – 12:18")
    }

    // Lunar calendar and phone calendar, with the phone in Tokyo and the place in Ottawa

    private fun moonDay(peak: Instant?, eclipse: LunarEclipseInfo? = null) = MoonAlmanacDay(
        date = LocalDate.of(2026, 5, 31),
        primaryPhase = MoonPhaseCalculator.phaseAt(local("2026-05-31T12:00")),
        distanceKm = 400000.0,
        eclipseInfo = eclipse,
        moonrise = local("2026-05-31T20:10:40"),
        moonset = local("2026-05-31T05:02:40"),
        exactPhasePeakTime = peak,
    )

    /** The expanded row of the calendar's special events for [day], as the tab shows it for Ottawa. */
    private fun lunarRow(activity: AppCompatActivity, day: MoonAlmanacDay): View {
        phoneIn(tokyo)
        LunarCacheManager.save3YearMapCache(activity, listOf(day), ottawa, toronto)
        val manager = newManager(activity)
        manager.isLunarFilterActive = true
        manager.updateInlineLunarCalendarDisplay(ottawa.also { manager.setLocation(it, toronto.id) })
        idleMainLooperUntil { manager.lunarCalendarAdapter.itemCount > 0 }
        val adapter = activity.findViewById<RecyclerView>(R.id.rvInlineLunarWeek).adapter!!
        @Suppress("UNCHECKED_CAST")
        return (adapter as RecyclerView.Adapter<RecyclerView.ViewHolder>).row(expand = R.id.cardLunarDay)
    }

    @Test
    fun lunarCalendar_showsEveryTimeInThePlacesZone() {
        fun at(time: String) = local("2026-05-31T$time")
        val contacts = EclipseContacts(at("20:01:40"), at("21:02:40"), at("22:03:40"), at("22:04:40"), at("23:05:40"), at("23:06:40"))
        val eclipse = LunarEclipseInfo(EclipseType.TOTAL, 1.1, contacts, at("22:00:40"))
        val row = lunarRow(newActivity(), moonDay(at("23:30:10"), eclipse))
        assertShows(row.textOf(R.id.tvIlluminationText), "Peak: 23:30")
        assertShows(row.textOf(R.id.tvMoonriseSet), "20:11", "05:03")
        assertShows(row.textOf(R.id.tvEclipseContacts), "20:02", "21:03", "22:04", "22:05", "23:06", "23:07")
    }

    /** The start of the calendar entry that a long press on the row of [day] makes. */
    private fun calendarStart(day: MoonAlmanacDay): Instant {
        val activity = newActivity()
        lunarRow(activity, day).findViewById<View>(R.id.cardLunarDay).performLongClick()
        val intent = shadowOf(activity).nextStartedActivity
        return Instant.ofEpochMilli(intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0L))
    }

    @Test
    fun calendarEntry_beginsAtTheShownMinute() {
        val eclipse = LunarEclipseInfo(EclipseType.TOTAL, 1.1, EclipseContacts(), local("2026-05-31T22:00:40"))
        assertEquals(local("2026-05-31T22:01"), calendarStart(moonDay(local("2026-05-31T23:30:10"), eclipse)))
        assertEquals(local("2026-05-31T23:31"), calendarStart(moonDay(local("2026-05-31T23:30:40"))))
        assertEquals("noon of the day at the place", local("2026-05-31T12:00"), calendarStart(moonDay(null)))
    }

    // Widgets

    private fun widget(provider: Class<out BaseWeatherWidgetProvider>, layout: Int, now: Instant): View {
        initializeWorkManagerWithoutWidgetSync(context)
        val prefs = LocationPreferences(context)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            .edit().putInt("app_location_tab_count", 1).apply()
        prefs.saveTabLocation(0, ottawa)
        val model = prefs.getActiveModelForLocation(ottawa).openMeteoKey
        val key = String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", ottawa.latitude, ottawa.longitude, model)
        val json = """{"latitude": 45.4215, "longitude": -75.6972, "timezone": "America/Toronto", "current": {"weather_code": 2}}"""
        prefs.savePersistentCache(key, json, now.toEpochMilli())

        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(provider, layout)
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, provider)
            it.initialLayout = layout
        })
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id, Clock.fixed(now, ZoneOffset.UTC)) }
        shadowOf(Looper.getMainLooper()).idle()
        return manager.getViewFor(id)
    }

    /** At 16:00 in Ottawa on [date] it is already the next day in Tokyo. */
    private fun assertWidgetShows(date: LocalDate) {
        val now = local("${date}T16:00")
        val view = widget(WeatherWidgetProvider4x2::class.java, R.layout.widget_layout_4x2, now)
        assertEquals("↑ " + almanacMinute(sunrise(date), toronto), view.textOf(R.id.tv_widget_sunrise))
        assertEquals("↓ " + almanacMinute(sunset(date), toronto), view.textOf(R.id.tv_widget_sunset))
        assertShows(view.textOf(R.id.tv_widget_moonrise), almanacMinute(moonrise(date)!!, toronto))
    }

    @Test
    fun widget_showsSunriseSunsetAndMoonriseRoundedUp() {
        phoneIn(toronto)
        assertWidgetShows(dateWithLateSeconds(::sunrise, ::sunset, ::moonrise))
    }

    @Test
    fun widget_showsTheTimesOfThePlacesDate() {
        phoneIn(tokyo)
        assertWidgetShows(dateWithLateSeconds(::sunrise, ::sunset, ::moonrise))
    }

    // Short dates: in French the day comes before the month

    @Test
    @Config(qualifiers = "fr")
    fun theListsShowShortDatesInTheFrenchOrder() {
        val start = local("2026-06-21T23:00")
        val end = local("2026-06-22T02:00")
        val darkSky = DarkSkyWindowAdapter()
        darkSky.submitList(listOf(DarkSkyWindow(start, end, 180, "Good", 10, "")), isMultiNight = true, zoneId = toronto)
        assertEquals("DIM. 21 JUIN", darkSky.row().textOf(R.id.tvWindowDateHeader))

        val visibility = NightVisibilityPeriodAdapter()
        visibility.submitList(
            listOf(VisibilityPeriod(start, end, "Low Light", 0.1, 1.0, "", null)), isMultiNight = true, zoneId = toronto
        )
        assertEquals("DIM. 21 JUIN", visibility.row().textOf(R.id.tvPeriodDateHeader))

        val solunar = SolunarDayAdapter()
        val day = SolunarDaySummary(
            date = LocalDate.of(2026, 6, 21), phaseName = "", illumination = 0.5, moonrise = null, moonset = null,
            transit = null, nadir = null, majorPeriods = emptyList(), minorPeriods = emptyList(), rating = 1, ratingLabel = ""
        )
        solunar.submitList(listOf(day), zoneId = toronto)
        assertShows(solunar.row().textOf(R.id.tvSolunarDate), "DIM. 21 JUIN")
    }

    private fun naturalLightHeader(): String {
        val activity = newActivity()
        val manager = newManager(activity)
        manager.inlineSolarPhaseAdapter = SolarPhaseAdapter()
        manager.setLocation(ottawa, toronto.id)
        manager.inlineGoldenDate = LocalDate.of(2026, 6, 21)
        manager.updateInlineGoldenHourDisplay(ottawa, local("2026-01-01T12:00"))
        return activity.findViewById<TextView>(R.id.tvInlineSelectedDate).text.toString()
    }

    @Test
    fun theNaturalLightHeaderKeepsTheEnglishOrderInEnglish() {
        assertEquals("SUN, JUN 21, 2026", naturalLightHeader())
    }

    @Test
    @Config(qualifiers = "fr")
    fun theNaturalLightHeaderPutsTheDayFirstInFrench() {
        assertEquals("DIM. 21 JUIN 2026", naturalLightHeader())
    }

    /** The message of the dialog that a tap on the Moon opens; its dates depend on the day, only their shape is read. */
    private fun moonDialogDates(): List<String> {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        activity.setTheme(R.style.Theme_WeatherAPP)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        val preferences = LocationPreferences(activity)
        val astronomy = AstronomyDisplayManager(activity, binding, preferences)
        val weather = WeatherDisplayManager(activity, binding, preferences, WeatherRepository(), astronomy, activity.lifecycleScope)
        weather.updateDetailCard(
            DayForecast(
                dateString = "2026-06-21", dayOfWeek = "", formattedDate = "", weatherCode = 0, weatherDescription = "",
                iconEmoji = "", tempMax = 1.0, tempMin = 0.0, windSpeedMaxKmH = 0.0, uvIndexMax = 0.0, humidityPct = 0,
                visibilityMeters = 0.0, cloudCoverPct = 0, airQualityIndex = 0, dayOffset = 5
            )
        )
        binding.root.findViewById<View>(R.id.layoutMetricMoon).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val message = ShadowDialog.getLatestDialog().findViewById<TextView>(android.R.id.message).text.toString()
        return message.lines().filter { it.startsWith("• ") }.map { it.substringAfter(": ").trim() }
    }

    @Test
    fun theMoonDialogKeepsTheEnglishOrderInEnglish() {
        ShadowSettings.set24HourTimeFormat(false)
        val dates = moonDialogDates()
        assertEquals(4, dates.size)
        for (date in dates) assertTrue(date, Regex("""[A-Z][a-z]{2}, [A-Z][a-z]{2} \d{1,2} • \d{1,2}:\d{2} [AP]M""").matches(date))
    }

    @Test
    @Config(qualifiers = "fr")
    fun theMoonDialogPutsTheDayFirstInFrench() {
        val dates = moonDialogDates()
        assertEquals(4, dates.size)
        for (date in dates) assertTrue(date, Regex("""\p{Ll}{3}\. \d{1,2} [\p{Ll}.]+ • \d{2}:\d{2}""").matches(date))
    }
}
