// Tests that for a place in another time zone the sun alarm, "today" and the stored lunar events are that place's own.
package com.weatherapp.libre

import android.content.Context
import android.content.DialogInterface
import android.os.Looper
import android.provider.AlarmClock
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.JsonObject
import com.weatherapp.libre.almanac.Lunar3YearCacheWrapper
import com.weatherapp.libre.almanac.LunarCacheManager
import com.weatherapp.libre.almanac.LunarDayAdapter
import com.weatherapp.libre.almanac.MoonAlmanacDay
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

/**
 * Offsets are those of the tz database. Pacific/Kiritimati (+14) and Pacific/Pago_Pago (-11) are 25 hours apart, so
 * their dates differ at every instant and no test here depends on the day it runs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class PlaceInAnotherZoneTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    private val regina: ZoneId = ZoneId.of("America/Regina")
    private val paris: ZoneId = ZoneId.of("Europe/Paris")
    private val toronto: ZoneId = ZoneId.of("America/Toronto")
    private val kiritimati: ZoneId = ZoneId.of("Pacific/Kiritimati")
    private val pagoPago: ZoneId = ZoneId.of("Pacific/Pago_Pago")

    private val ottawa = LocationItem(id = 1L, name = "Ottawa", latitude = 45.4215, longitude = -75.6972)
    private val sydney = LocationItem(id = 2L, name = "Sydney", latitude = -33.8688, longitude = 151.2093)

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

    private fun newActivity(): AppCompatActivity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()

    private fun newManager(activity: AppCompatActivity): AstronomyDisplayManager {
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        return AstronomyDisplayManager(activity, binding, LocationPreferences(activity))
    }

    // The alarm of a sun phase: a sunset at 18:30:40 in Paris, shown as 18:31, 10 minutes ahead

    private fun openAlarmQuestion(activity: AppCompatActivity, ahead: Duration = Duration.ofHours(2)): AlertDialog {
        LocationPreferences(activity).saveSolarAlarmLeadMinutes(10)
        val manager = newManager(activity)
        manager.setLocation(ottawa, paris.id)
        val start = LocalDateTime.parse("2026-06-21T18:30:40").atZone(paris).toInstant()
        val sunset = SolarPhaseDetail(1, "Sunset", SolarPhaseKind.SUNSET, "", "", "", startInstant = start, endInstant = start)
        // The alarm is 10 minutes before the shown sunset, 18:21 in Paris; [ahead] is how far off it is when asked.
        val alarm = LocalDateTime.parse("2026-06-21T18:21").atZone(paris).toInstant()
        manager.promptSetSolarAlarm(sunset, now = alarm.minus(ahead))
        shadowOf(Looper.getMainLooper()).idle()
        return ShadowDialog.getLatestDialog() as AlertDialog
    }

    private val noDateLine = "\nThe clock app knows only the time, not the date: it will ring at the next 10:21."

    @Test
    fun alarmQuestion_moreThanADayAheadSaysThatTheAlarmHasNoDate() {
        phoneIn(regina)
        val message = openAlarmQuestion(newActivity(), ahead = Duration.ofHours(24).plusMinutes(1)).message()
        assertTrue(message, message.endsWith("Time on this phone: 10:21$noDateLine"))
    }

    @Test
    fun alarmQuestion_forAPassedTimeSaysThatTheAlarmHasNoDate() {
        phoneIn(regina)
        val message = openAlarmQuestion(newActivity(), ahead = Duration.ofMinutes(-1)).message()
        assertTrue(message, message.endsWith("Time on this phone: 10:21$noDateLine"))
    }

    @Test
    fun alarmQuestion_exactlyADayAheadHasNoExtraLine() {
        phoneIn(regina)
        val message = openAlarmQuestion(newActivity(), ahead = Duration.ofHours(24)).message()
        assertTrue(message, message.endsWith("Time on this phone: 10:21"))
    }

    @Test
    @Config(qualifiers = "fr")
    fun alarmQuestion_theNoDateLineInFrench() {
        phoneIn(regina)
        val message = openAlarmQuestion(newActivity(), ahead = Duration.ofDays(3)).message()
        assertTrue(
            message,
            message.endsWith("\nL'application Horloge ne connaît que l'heure, pas la date\u00a0: l'alarme sonnera au prochain 10:21.")
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun alarm_withoutAnAlarmAppSaysThatItCouldNotBeOpened() {
        phoneIn(regina)
        val activity = newActivity()
        val dialog = openAlarmQuestion(activity)
        shadowOf(activity.application).checkActivities(true) // no app answers, so starting one fails
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Impossible d'ouvrir l'application d'alarme", ShadowToast.getTextOfLatestToast())
    }

    private fun AlertDialog.message(): String = findViewById<TextView>(android.R.id.message)!!.text.toString()

    @Test
    fun alarm_isHandedOverInThePhonesZone() {
        phoneIn(regina)
        val activity = newActivity()
        openAlarmQuestion(activity).getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        // 18:21 in Paris (+2 in June) is 16:21 UTC, which is 10:21 in Regina (-6 all year).
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(10, intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(21, intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
    }

    @Test
    fun alarmQuestion_namesTheTimeAtThePlaceAndOnThePhone() {
        phoneIn(regina)
        assertEquals(
            "Set a system alarm for 10 minutes before Sunset (18:31)?\n\nAlarm time: 18:21\nTime on this phone: 10:21",
            openAlarmQuestion(newActivity()).message()
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun alarmQuestion_namesBothTimesInFrench() {
        phoneIn(regina)
        assertEquals(
            "Définir une alarme système 10 minutes avant\u00a0: Coucher du soleil (18:31)\u00a0?\n\n" +
                "Heure de l'alarme\u00a0: 18:21\nHeure sur ce téléphone\u00a0: 10:21",
            openAlarmQuestion(newActivity()).message()
        )
    }

    @Test
    fun alarmQuestion_inTheSameZoneNamesOneTime() {
        phoneIn(paris)
        assertEquals(
            "Set a system alarm for 10 minutes before Sunset (18:31)?\n\nAlarm time: 18:21",
            openAlarmQuestion(newActivity()).message()
        )
    }

    // "Today": the phone is in Pago Pago, the place in Kiritimati

    /** Runs [check] with today's date in [zone], again if midnight passed there in the meantime. */
    private fun onTheDateOf(zone: ZoneId, check: (LocalDate) -> Unit) {
        do {
            val today = LocalDate.now(zone)
            val failure = runCatching { check(today) }.exceptionOrNull()
            if (LocalDate.now(zone) == today) {
                failure?.let { throw it }
                return
            }
        } while (true)
    }

    private fun moonDay(date: LocalDate) = MoonAlmanacDay(
        date = date,
        primaryPhase = MoonPhaseCalculator.phaseAt(Instant.parse("2026-05-31T12:00:00Z")),
        distanceKm = 400000.0,
        eclipseInfo = null,
        moonrise = null,
        moonset = null,
    )

    @Test
    fun lunarCalendar_marksThePlacesToday() {
        phoneIn(pagoPago)
        onTheDateOf(kiritimati) { today ->
            val adapter = LunarDayAdapter()
            adapter.submitData(listOf(moonDay(today), moonDay(LocalDate.now(pagoPago))), 1, kiritimati)
            fun dayNameColor(position: Int): Int {
                val holder = adapter.createViewHolder(FrameLayout(ContextThemeWrapper(context, R.style.Theme_WeatherAPP)), 0)
                adapter.bindViewHolder(holder, position)
                return holder.itemView.findViewById<TextView>(R.id.tvDayName).currentTextColor
            }
            val marked = BoutiqueThemeEngine.getThemePalette(1).brandPrimary
            assertEquals("the place's date", marked, dayNameColor(0))
            assertNotEquals("the phone's date", marked, dayNameColor(1))
        }
    }

    @Test
    fun naturalLightAndLunarTabs_beginOnThePlacesDate() {
        phoneIn(pagoPago)
        val activity = newActivity()
        val manager = newManager(activity)
        manager.inlineSolarPhaseAdapter = SolarPhaseAdapter()
        onTheDateOf(kiritimati) { today ->
            manager.setLocation(ottawa, kiritimati.id)
            manager.updateInlineGoldenHourDisplay()
            assertEquals(today, manager.inlineGoldenDate)
            assertEquals(today, manager.inlineLunarWeekDate)
            val header = activity.findViewById<TextView>(R.id.tvInlineSelectedDate).text.toString()
            assertEquals("TODAY", header.substringBefore(" • "))
        }
    }

    @Test
    fun shownDate_followsThePlaceUntilADateIsPicked() {
        phoneIn(toronto)
        val manager = newManager(newActivity())
        for (zone in listOf(kiritimati, pagoPago)) {
            onTheDateOf(zone) { today ->
                manager.setLocation(ottawa, zone.id)
                assertEquals(today, manager.inlineGoldenDate)
                assertEquals(today, manager.inlineLunarWeekDate)
            }
        }
        val picked = LocalDate.of(2026, 3, 1)
        manager.inlineGoldenDate = picked
        manager.inlineLunarWeekDate = picked
        manager.setLocation(ottawa, kiritimati.id)
        assertEquals(picked, manager.inlineGoldenDate)
        assertEquals(picked, manager.inlineLunarWeekDate)
    }

    // The stored list of lunar events

    private val cacheFile get() = File(context.cacheDir, "lunar_events_3yr_cache.json")

    /** A stored list of one day, as written for [place] in [zone]; without a place, as written before these fields. */
    private fun storeList(place: LocationItem? = null, zone: ZoneId? = null) {
        val wrapper = Lunar3YearCacheWrapper(data = listOf(moonDay(LocalDate.of(2026, 5, 31))))
        val json = LunarCacheManager.gson.toJsonTree(wrapper) as JsonObject
        listOf("latitude", "longitude", "zoneId").forEach { json.remove(it) }
        if (place != null && zone != null) {
            json.addProperty("latitude", place.latitude)
            json.addProperty("longitude", place.longitude)
            json.addProperty("zoneId", zone.id)
        }
        cacheFile.writeText(json.toString())
    }

    private class Shown(val days: Int, val title: String, val arrows: Boolean)

    /** What the lunar tab shows for [place] when the special events are asked for. */
    private fun specialEvents(place: LocationItem, zone: ZoneId): Shown {
        val activity = newActivity()
        val manager = newManager(activity)
        manager.setLocation(place, zone.id)
        manager.isLunarFilterActive = true
        manager.updateInlineLunarCalendarDisplay(place)
        idleMainLooperUntil { manager.lunarCalendarAdapter.itemCount > 0 }
        return Shown(
            activity.findViewById<RecyclerView>(R.id.rvInlineLunarWeek).adapter!!.itemCount,
            activity.findViewById<TextView>(R.id.tvInlineLunarWeekTitle).text.toString(),
            activity.findViewById<View>(R.id.btnInlineLunarNextWeek).visibility == View.VISIBLE
        )
    }

    /** The week of the place, with its own title and arrows, and not the stored list of one day. */
    private fun assertShowsTheWeek(shown: Shown) {
        assertEquals("days shown", 7, shown.days)
        assertNotEquals(context.getString(R.string.title_special_lunar_events), shown.title)
        assertTrue("week arrows", shown.arrows)
    }

    @Test
    fun storedList_ofTheSamePlaceAndZoneIsShown() {
        storeList(ottawa, toronto)
        val shown = specialEvents(ottawa, toronto)
        assertEquals(1, shown.days)
        assertFalse("week arrows", shown.arrows)
    }

    @Test
    fun storedList_ofAnotherPlaceIsNotShown() {
        storeList(ottawa, toronto)
        assertShowsTheWeek(specialEvents(sydney, ZoneId.of("Australia/Sydney")))
    }

    @Test
    fun storedList_ofTheSamePlaceInAnotherZoneIsNotShown() {
        storeList(ottawa, toronto)
        assertShowsTheWeek(specialEvents(ottawa, regina))
    }

    @Test
    fun storedList_withoutPlaceAndZoneIsNotShown() {
        storeList()
        assertShowsTheWeek(specialEvents(ottawa, toronto))
    }

    @Test
    fun storedList_withoutPlaceAndZoneIsMadeAgain() {
        storeList()
        val activity = newActivity()
        val manager = newManager(activity)
        manager.setLocation(ottawa, toronto.id)
        manager.trigger3YearLunarMapGeneration(ottawa)
        val deadline = System.nanoTime() + Duration.ofMinutes(3).toNanos()
        while (!manager.isLunarFilterActive && System.nanoTime() < deadline) {
            Thread.sleep(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        val json = cacheFile.readText()
        assertTrue("no zone in the new file", "\"zoneId\":\"America/Toronto\"" in json)
        assertTrue("no latitude in the new file", "\"latitude\":45.4215" in json)
        assertTrue("no longitude in the new file", "\"longitude\":-75.6972" in json)
    }
}
