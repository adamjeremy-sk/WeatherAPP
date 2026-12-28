// Tests what a screen reader hears of the globe, its bar and its buttons on the real main page.
package com.weatherapp.libre

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import androidx.core.view.ViewCompat
import com.weatherapp.libre.globe.EarthPoint
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.libre.lunar.MoonEventType
import com.weatherapp.libre.lunar.Observer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobeWordsTest {

    private val localeBefore = Locale.getDefault()
    private var screen: MainScreenHarness? = null

    private val regina = EarthPoint(50.45, -104.62)
    private val inRegina = ZoneId.of("America/Regina")

    @Before
    fun setUp() = ShadowSettings.set24HourTimeFormat(false)

    @After
    fun tearDown() {
        screen?.close()
        endOfLook(localeBefore)
    }

    private fun words(moment: String, zone: ZoneId? = inRegina, name: String = "Regina", place: EarthPoint = regina) =
        globeInWords(RuntimeEnvironment.getApplication(), name, place, zone, Instant.parse(moment))

    /**
     * 2026-12-27 at 16:25: the Sun sets at 17:01 at 233° and the golden hour ends at 17:25, as the page says; the Moon, four days
     * after the full one, has not risen.
     */
    @Test
    fun itSaysTheLightTheSunTheMoonAndWhatComes() {
        val sentences = words("2026-12-27T22:25:00Z").split(Regex("(?<=\\.) "))
        assertEquals(4, sentences.size)
        assertEquals("It is golden hour in Regina.", sentences[0])
        assertTrue(sentences[1], Regex("The Sun is in the southwest, [34]° above the horizon\\.").matches(sentences[1]))
        assertTrue(sentences[2], Regex("The Moon is in the (north|northeast), \\d+° below the horizon\\.").matches(sentences[2]))
        assertEquals("Blue hour begins at 5:25 PM.", sentences[3])
    }

    @Test
    fun eachLightHasItsSentence() {
        assertTrue(words("2026-12-27T19:00:00Z").startsWith("It is day in Regina. The Sun is in the south, "))
        assertTrue(words("2026-12-27T23:30:00Z").startsWith("It is blue hour in Regina. The Sun is in the southwest, "))
        assertTrue(words("2026-12-28T00:30:00Z").startsWith("It is twilight in Regina. "))
        val night = words("2026-12-28T04:10:00Z")
        assertTrue(night, night.startsWith("It is night in Regina. ") && night.endsWith(" Twilight begins at 6:58 AM.")) // as Natural Light has it
        assertTrue(words("2026-12-27T23:01:00Z").contains("The Sun is in the southwest, at the horizon."))
    }

    /** Around the moonrise of that evening, which `UsnoRiseSetGoldenTest` holds against the Naval Observatory. */
    @Test
    fun theMoonStandsWhereItRises() {
        val observer = Observer(regina.latitudeDegrees, regina.longitudeDegrees)
        val rise = LunarCalculator.moonEventsForLocalDate(LocalDate.of(2026, 12, 27), inRegina, observer).single { it.type == MoonEventType.MOONRISE }.instantUtc
        fun moon(minutes: Long) = words(rise.plusSeconds(minutes * 60).toString()).substringAfter("The Moon is ").substringBefore(".")
        assertEquals("at the horizon", moon(0).substringAfter(", "))
        assertTrue(moon(-90), moon(-90).endsWith("° below the horizon"))
        assertTrue(moon(90), moon(90).startsWith("in the east, ") && moon(90).endsWith("° above the horizon"))
    }

    @Test
    fun withoutAZoneNoTimeIsNamedAndWithoutAChangeNoneComes() {
        assertFalse("begins" in words("2026-12-27T22:25:00Z", zone = null))
        assertFalse("begins" in words("2026-06-21T22:00:00Z", ZoneId.of("Arctic/Longyearbyen"), "Longyearbyen", EarthPoint(78.22, 15.63)))
    }

    @Test
    @Config(qualifiers = "fr")
    fun inFrench() {
        ShadowSettings.set24HourTimeFormat(true)
        val sentences = words("2026-12-27T22:25:00Z")
        assertTrue(sentences, sentences.startsWith("Regina\u00a0: c'est l'heure dorée. Le Soleil est au sud-ouest, à ") && sentences.endsWith("L'heure bleue commence à 17:25."))
    }

    // On the page

    private fun open(): MainScreenHarness = MainScreenHarness().also {
        screen = it
        it.setAnimations(false)
        it.phoneIn("Australia/Sydney")
        it.preferences.saveTabLocation(0, sydney)
        it.preferences.storeForecast(sydney, sydneyZone, minutesAgo(0), 25.5)
        it.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        it.open()
    }

    private fun heard(view: View): String = view.createAccessibilityNodeInfo().contentDescription.toString()

    @Test
    fun aScreenReaderFindsTheGlobeAndHearsTheMomentThatItShows() {
        val globe = open().main.binding.globe
        assertTrue(globe.isImportantForAccessibility)
        assertTrue(heard(globe), " in Sydney. The Sun is " in heard(globe) && " begins at " in heard(globe))
        val bar = screen!!.main.binding.sectionPlayDay.barDay
        val moments = (0..23).map {
            bar.performAccessibilityAction(AccessibilityAction.ACTION_SCROLL_FORWARD.id, null)
            assertEquals(globeInWords(screen!!.main, "Sydney", EarthPoint(sydney.latitude, sydney.longitude), sydneyZone, Instant.ofEpochMilli(globe.epochMillis)), heard(globe))
            heard(globe).substringBefore(" in Sydney")
        }
        assertEquals("Day, golden and blue hour, twilight and night, as far as an hour's step meets them", true, moments.distinct().size >= 3)
    }

    @Test
    fun theBarSaysItsTimeAndMovesByAnHour() {
        val main = open().main
        val controls = main.binding.sectionPlayDay
        val bar = controls.barDay
        fun state() = ViewCompat.getStateDescription(bar).toString()
        assertEquals("The next 24 hours", heard(bar))
        assertEquals("Now", state())
        assertFalse("There is nothing before now", bar.performAccessibilityAction(AccessibilityAction.ACTION_SCROLL_BACKWARD.id, null))

        assertTrue(bar.performAccessibilityAction(AccessibilityAction.ACTION_SCROLL_FORWARD.id, null))
        val shown = Instant.ofEpochMilli(main.binding.globe.epochMillis)
        assertTrue(shown.toEpochMilli() - System.currentTimeMillis() in 54 * 60_000L..60 * 60_000L)
        assertTrue(state(), state().startsWith(shown.atZone(sydneyZone).format(timeFormatter(false)) + ", ") && state().endsWith(screen!!.text(R.id.tvPlaceDate).removePrefix("Forecast for ")))
        assertEquals("Current Weather, ${screen!!.text(R.id.tvPlaceTime)}, ${screen!!.text(R.id.tvPlaceDate)}", main.binding.layoutPlaceClock.contentDescription)

        assertTrue(bar.performAccessibilityAction(AccessibilityAction.ACTION_SCROLL_BACKWARD.id, null))
        assertEquals("Now", state())
        assertEquals("Play the day", controls.btnPlayDay.text.toString())
    }

    /** What the sentences cost when they are asked for. Not a check. */
    @Test
    fun costOfTheWords() {
        val moments = (0L until 200L).map { Instant.parse("2026-12-27T00:00:00Z").plusSeconds(it * 432) }
        val context = RuntimeEnvironment.getApplication()
        repeat(3) { moments.forEach { globeInWords(context, "Regina", regina, inRegina, it) } }
        val start = System.nanoTime()
        moments.forEach { globeInWords(context, "Regina", regina, inRegina, it) }
        println("WORDS | ${(System.nanoTime() - start) / 200_000} µs")
    }
}
