// Tests that the sun phase list carries no English text from the engine and is shown in the app's language.
package com.weatherapp.libre

import android.content.Context
import android.content.DialogInterface
import android.content.res.Configuration
import android.os.Looper
import android.provider.AlarmClock
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.Observer
import com.weatherapp.libre.solar.SolarLightingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SolarPhaseTextTest {

    private val english = contextFor(Locale.ENGLISH)
    private val french = contextFor(Locale.FRENCH)

    private fun contextFor(locale: Locale): Context {
        val app = RuntimeEnvironment.getApplication()
        val configuration = Configuration(app.resources.configuration).apply { setLocale(locale) }
        return app.createConfigurationContext(configuration)
    }

    private fun phases(lat: Double, lon: Double, date: String, now: String): List<SolarPhaseDetail> =
        SolarLightingEngine.calculateChronologicalSolarPhases(
            date = LocalDate.parse(date),
            zoneId = ZoneId.of("America/Toronto"),
            observer = Observer(lat, lon, 0.0),
            nowInstant = Instant.parse(now)
        )

    private fun ottawa() = phases(45.4215, -75.6972, "2026-06-21", "2026-06-21T16:00:00Z")

    /** Alert, Nunavut, where the sun neither sets in June nor rises in December. */
    private fun alert(date: String) = phases(82.5018, -62.3481, date, "${date}T16:00:00Z")

    private fun assertNoLatinLetter(field: String, item: SolarPhaseDetail, text: String) =
        assertEquals("$field of ${item.kind} is '$text'; Latin letters in it", "", text.filter { it in 'a'..'z' || it in 'A'..'Z' })

    private fun assertTranslated(what: String, englishText: String, frenchText: String) {
        assertTrue("No English text: $what", englishText.isNotBlank())
        assertTrue("No French text: $what", frenchText.isNotBlank())
        assertNotEquals("French is the same as English: $what", englishText, frenchText)
    }

    @Before
    fun with24Hours() = ShadowSettings.set24HourTimeFormat(true)

    @Test
    fun testOttawaSummerDay_hasTheFifteenKindsInOrder() {
        val polar = setOf(SolarPhaseKind.MIDNIGHT_SUN, SolarPhaseKind.POLAR_NIGHT)
        assertEquals(SolarPhaseKind.entries.filter { it !in polar }, ottawa().map { it.kind })
    }

    @Test
    fun testEngineTimeRange_hasNoLatinLetter() {
        for (item in ottawa()) assertNoLatinLetter("timeRangeText", item, item.timeRangeText)
    }

    @Test
    fun testEngineTimeRange_isTwoTimesOrOneForSunriseAndSunset() {
        val time = "\\d\\d:\\d\\d"
        for (item in ottawa()) {
            val isEvent = item.kind == SolarPhaseKind.SUNRISE || item.kind == SolarPhaseKind.SUNSET
            val pattern = if (isEvent) time else "$time – $time"
            assertTrue("${item.kind}: '${item.timeRangeText}'", Regex(pattern).matches(item.timeRangeText))
        }
        assertTrue(ottawa().first().timeRangeText.startsWith("00:00 – "))
    }

    /** The unit letters h and m are allowed directly after a digit ("2h 37m"), and nothing else. */
    @Test
    fun testEngineDuration_hasNoLatinLetter() {
        val unitAfterDigit = Regex("(?<=\\d)[hm]")
        for (item in ottawa()) assertNoLatinLetter("durationText", item, item.durationText.replace(unitAfterDigit, ""))
    }

    /** The name of every kind, in English and in French. */
    private val names = mapOf(
        SolarPhaseKind.NIGHT_MORNING to ("Night" to "Nuit"),
        SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING to ("Astronomical Twilight" to "Crépuscule astronomique"),
        SolarPhaseKind.NAUTICAL_TWILIGHT_MORNING to ("Nautical Twilight" to "Crépuscule nautique"),
        SolarPhaseKind.BLUE_HOUR_MORNING to ("Blue Hour" to "Heure bleue"),
        SolarPhaseKind.CIVIL_TWILIGHT_MORNING to ("Civil Twilight" to "Crépuscule civil"),
        SolarPhaseKind.SUNRISE to ("Sunrise" to "Lever du soleil"),
        SolarPhaseKind.GOLDEN_HOUR_MORNING to ("Golden Hour" to "Heure dorée"),
        SolarPhaseKind.DAYTIME to ("Daytime" to "Jour"),
        SolarPhaseKind.GOLDEN_HOUR_EVENING to ("Golden Hour" to "Heure dorée"),
        SolarPhaseKind.SUNSET to ("Sunset" to "Coucher du soleil"),
        SolarPhaseKind.CIVIL_TWILIGHT_EVENING to ("Civil Twilight" to "Crépuscule civil"),
        SolarPhaseKind.BLUE_HOUR_EVENING to ("Blue Hour" to "Heure bleue"),
        SolarPhaseKind.NAUTICAL_TWILIGHT_EVENING to ("Nautical Twilight" to "Crépuscule nautique"),
        SolarPhaseKind.ASTRONOMICAL_TWILIGHT_EVENING to ("Astronomical Twilight" to "Crépuscule astronomique"),
        SolarPhaseKind.NIGHT_EVENING to ("Night" to "Nuit"),
        SolarPhaseKind.MIDNIGHT_SUN to ("Midnight Sun" to "Soleil de minuit"),
        SolarPhaseKind.POLAR_NIGHT to ("Polar Night" to "Nuit polaire")
    )

    @Test
    fun testDisplayName_ofEveryKindInBothLanguages() {
        val items = ottawa() + alert("2026-06-21") + alert("2026-12-21")
        assertEquals(SolarPhaseKind.entries.toList(), items.map { it.kind })
        for (item in items) {
            val (englishName, frenchName) = names.getValue(item.kind)
            assertEquals("English name of ${item.kind}", englishName, item.getDisplayName(english))
            assertEquals("French name of ${item.kind}", frenchName, item.getDisplayName(french))
        }
    }

    /** The time range and the duration that the list shows for [item]. */
    private fun shownInTheList(item: SolarPhaseDetail): Pair<String, String> {
        val adapter = SolarPhaseAdapter()
        adapter.submitList(listOf(item))
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)
        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)
        adapter.onBindViewHolder(holder, 0)
        fun shown(id: Int) = holder.itemView.findViewById<TextView>(id).text.toString()
        return shown(R.id.tvPhaseTimeRange) to shown(R.id.tvPhaseDuration)
    }

    @Test
    @Config(qualifiers = "fr")
    fun testListRow_sunriseShowsTheFrenchEventLabel() {
        val sunrise = ottawa().single { it.kind == SolarPhaseKind.SUNRISE }
        assertEquals(sunrise.timeRangeText to "Instant", shownInTheList(sunrise))
    }

    @Test
    @Config(qualifiers = "fr")
    fun testListRow_polarNightShowsTheFrenchLabel() {
        val polarNight = alert("2026-12-21").single()
        assertEquals("Nuit polaire (le soleil ne se lève pas)" to "24\u202fh 00\u202fmin", shownInTheList(polarNight))
    }

    private fun newManager(activity: AppCompatActivity): AstronomyDisplayManager {
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        return AstronomyDisplayManager(activity, binding, LocationPreferences(activity))
    }

    /** Opens the alarm question for a sunset at 18:30 local time, 10 minutes ahead, and returns it. */
    private fun openAlarmDialog(activity: AppCompatActivity): AlertDialog {
        LocationPreferences(activity).saveSolarAlarmLeadMinutes(10)
        val manager = newManager(activity)
        val start = LocalDateTime.of(2026, 6, 21, 18, 30).atZone(manager.resolveZoneId(null)).toInstant()
        val sunset = ottawa().single { it.kind == SolarPhaseKind.SUNSET }
        manager.promptSetSolarAlarm(sunset.copy(startInstant = start, endInstant = start), now = start.minusSeconds(3_600))
        shadowOf(Looper.getMainLooper()).idle()
        return ShadowDialog.getLatestDialog() as AlertDialog
    }

    private fun alarmQuestion(): String {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        return openAlarmDialog(activity).findViewById<TextView>(android.R.id.message)!!.text.toString()
    }

    @Test
    @Config(qualifiers = "en")
    fun testAlarmQuestion_english() = assertEquals(
        "Set a system alarm for 10 minutes before Sunset (18:30)?\n\nAlarm time: 18:20", alarmQuestion()
    )

    @Test
    @Config(qualifiers = "fr")
    fun testAlarmQuestion_french() = assertEquals(
        "Définir une alarme système 10 minutes avant\u00a0: Coucher du soleil (18:30)\u00a0?\n\nHeure de l'alarme\u00a0: 18:20", alarmQuestion()
    )

    @Test
    @Config(qualifiers = "fr")
    fun testAlarmIntent_carriesTheFrenchName() {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        openAlarmDialog(activity).getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, intent.action)
        assertEquals("Coucher du soleil", intent.getStringExtra(AlarmClock.EXTRA_MESSAGE)!!.substringBefore(" ("))
        assertEquals(18, intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(20, intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
    }

    /** The date header above the list, on today's date; only the word before the date is checked. */
    private fun todayHeader(): String {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val manager = newManager(activity)
        manager.inlineSolarPhaseAdapter = SolarPhaseAdapter()
        val zone = manager.resolveZoneId(null)
        manager.setLocation(LocationPreferences.DEFAULT_OTTAWA, zone.id) // Without a known zone the page waits (audit H1).
        do { // Repeated only if midnight passes between setting the date and showing it.
            manager.inlineGoldenDate = LocalDate.now(zone)
            manager.updateInlineGoldenHourDisplay()
        } while (LocalDate.now(zone) != manager.inlineGoldenDate)
        return activity.findViewById<TextView>(R.id.tvInlineSelectedDate).text.toString()
    }

    @Test
    @Config(qualifiers = "en")
    fun testTodayHeader_english() = assertEquals("TODAY", todayHeader().substringBefore(" • "))

    @Test
    @Config(qualifiers = "fr")
    fun testTodayHeader_french() = assertEquals("AUJOURD'HUI", todayHeader().substringBefore(" • "))

    @Test
    fun testSunriseAndSunsetDuration_isTheEventLabel() {
        for (item in ottawa().filter { it.kind == SolarPhaseKind.SUNRISE || it.kind == SolarPhaseKind.SUNSET }) {
            assertEquals("Event", SolarPhaseText.duration(english, item))
            assertTranslated("duration of ${item.kind}", SolarPhaseText.duration(english, item), SolarPhaseText.duration(french, item))
        }
    }

    @Test
    fun testTimedPhases_showTheEngineTimes() {
        for (item in ottawa().filter { it.kind != SolarPhaseKind.SUNRISE && it.kind != SolarPhaseKind.SUNSET }) {
            assertEquals(item.timeRangeText, SolarPhaseText.timeRange(french, item))
            assertEquals(item.durationText.replace("h ", "\u202fh ").replace("m", "\u202fmin"), SolarPhaseText.duration(french, item))
        }
    }

    @Test
    fun testAlertInJune_isOneMidnightSunShownInTheAppLanguage() = assertOnePolarPhase(
        alert("2026-06-21"), SolarPhaseKind.MIDNIGHT_SUN, "Midnight Sun", "Continuous Daylight (Sun does not set)"
    )

    @Test
    fun testAlertInDecember_isOnePolarNightShownInTheAppLanguage() = assertOnePolarPhase(
        alert("2026-12-21"), SolarPhaseKind.POLAR_NIGHT, "Polar Night", "Polar Night (Sun does not rise)"
    )

    private fun assertOnePolarPhase(items: List<SolarPhaseDetail>, kind: SolarPhaseKind, name: String, label: String) {
        assertEquals(listOf(kind), items.map { it.kind })
        val item = items.single()
        assertNoLatinLetter("timeRangeText", item, item.timeRangeText)
        assertEquals(name, item.getDisplayName(english))
        assertEquals(label, SolarPhaseText.timeRange(english, item))
        assertTranslated("name of $kind", item.getDisplayName(english), item.getDisplayName(french))
        assertTranslated("label of $kind", SolarPhaseText.timeRange(english, item), SolarPhaseText.timeRange(french, item))
    }
}
