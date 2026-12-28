// Tests every way in which the phone can meet a warning of the U.S. National Weather Service that rises to an emergency: what sounds, how often, and what the notification and the banner say.
package com.weatherapp.libre.settings

import android.app.Notification
import android.view.View
import android.widget.TextView
import com.google.gson.JsonObject
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.DisplayAlert
import com.weatherapp.libre.alerts.NwsRecordings
import com.weatherapp.libre.alerts.NwsSyncRig
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.DULUTH
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * The recorded Tornado Warning, of the highest severity from the start, and the recorded Flash Flood Warning, which is only severe. Their updates
 * differ from them in ids, times, code and the highest damage threat, which no recording has. The names are the service's own
 * (https://www.weather.gov/impacts/understanding).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [NwsSyncRig.RecordingNotificationManager::class])
class NwsEmergencyTest : MainScreenSettingsTestBase() {

    private lateinit var phone: NwsSyncRig
    private val savedLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(savedLocale)

    /** The language that the test looks at the phone in, and the other one. */
    private lateinit var language: String
    private val otherLanguage get() = if (language == "en") "fr" else "en"

    /**
     * A way to meet the rise. [play] gives the number of sounds of each sync. After it, [title] is that of the notification of the alert that the
     * phone shows first, and [banner] what the banner begins with: its title, and with several alerts their number.
     */
    private class Way(val name: String, val sounds: List<Int>, val title: String, val banner: List<String>, val play: () -> List<Int>)

    private fun way(name: String, vararg sounds: Int, title: String = TORNADO, count: Int = 1, play: () -> List<Int>) =
        Way(name, sounds.toList(), "🚨 $title", listOf("🚨 ${title.uppercase(Locale.US)}") + if (count == 1) emptyList() else listOf(countText(count)), play)

    private fun countText(count: Int) = if (language == "en") "🚨 $count ACTIVE WEATHER ALERTS" else "🚨 $count ALERTES MÉTÉO EN VIGUEUR"

    private fun message(
        file: String,
        index: Int,
        id: String,
        follows: List<String>,
        isWorst: Boolean,
        ends: Long = 600,
        action: String = if (follows.isEmpty()) "NEW" else "CON"
    ): JsonObject = NwsRecordings.message(
        file, index, id, sent = phone.time(0), expires = phone.time(ends), ends = phone.time(ends), follows = follows, action = action,
        threat = if (isWorst) "CATASTROPHIC" else null
    )

    /** An emergency in the message that the warning will be allowed to expire (the code EXP). */
    private fun tornadoRunningOut(id: String, vararg follows: String) =
        message("tornado_whole_life", 0, id, follows.toList(), true, action = "EXP")

    private fun tornado(id: String, vararg follows: String, ends: Long = 600) = message("tornado_whole_life", 0, id, follows.toList(), false, ends)

    private fun worstTornado(id: String, vararg follows: String) = message("tornado_whole_life", 0, id, follows.toList(), true)

    private fun flood(id: String, vararg follows: String) = message("storm_with_shape", 3, id, follows.toList(), false)

    private fun worstFlood(id: String, vararg follows: String) = message("storm_with_shape", 3, id, follows.toList(), true)

    private fun blizzard(id: String) = message("extreme", 0, id, emptyList(), false)

    private fun soundsOf(vararg messages: JsonObject): Int = phone.syncListing(*messages).let { phone.soundCount() }

    /** The sync that a cleared cache asks for. */
    private fun soundsAfterAClear(vararg messages: JsonObject): Int {
        val known = phone.clearCache()
        phone.answer = { NwsRecordings.answerWith(messages.toList()) }
        phone.sync(known)
        return phone.soundCount()
    }

    private fun ways(): List<Way> = listOf(
        way("an update of an alert that the phone holds", 1, 1, 0) {
            listOf(soundsOf(tornado("w1")), soundsOf(worstTornado("w2", "w1")), soundsOf(worstTornado("w2", "w1")))
        },
        way("the first message has it", 1, 0) { listOf(soundsOf(worstTornado("w1")), soundsOf(worstTornado("w2", "w1"))) },
        way("a flash flood", 1, 1, 0, 1, title = FLOOD) {
            listOf(soundsOf(flood("f1")), soundsOf(worstFlood("f2", "f1")), soundsOf(flood("f3", "f1", "f2")), soundsOf(worstFlood("f4", "f1", "f2", "f3")))
        },
        way("what it follows expired in the same sync", 1, 1, 0) {
            val first = soundsOf(tornado("w1", ends = 10))
            phone.pass(15)
            listOf(first, soundsOf(worstTornado("w2", "w1")), soundsOf(worstTornado("w2", "w1")))
        },
        way("the cache was cleared before it", 1, 1, 0) {
            listOf(soundsOf(tornado("w1")), soundsAfterAClear(worstTornado("w2", "w1")), soundsOf(worstTornado("w2", "w1")))
        },
        way("the cache is cleared after it", 1, 1, 0, 0) {
            listOf(
                soundsOf(tornado("w1")), soundsOf(worstTornado("w2", "w1")), soundsAfterAClear(worstTornado("w2", "w1")),
                soundsAfterAClear(worstTornado("w3", "w1", "w2"))
            )
        },
        way("the cache was cleared after the threat had fallen", 1, 0, 1) {
            listOf(soundsOf(worstTornado("w1")), soundsOf(tornado("w2", "w1")), soundsAfterAClear(worstTornado("w3", "w1", "w2")))
        },
        way("the phone was restarted before it", 1, 1, 0) {
            val first = soundsOf(tornado("w1"))
            phone.startPhone(2)
            listOf(first, soundsOf(worstTornado("w2", "w1")), soundsOf(worstTornado("w2", "w1")))
        },
        way("the phone was restarted after it", 1, 1, 0) {
            val sounds = listOf(soundsOf(tornado("w1")), soundsOf(worstTornado("w2", "w1")))
            phone.startPhone(2)
            sounds + soundsOf(worstTornado("w2", "w1"))
        },
        way("notifications were off during the rise and are allowed again", 1, 0, 1, 0) {
            val first = soundsOf(tornado("w1"))
            phone.allowNotifications(false)
            val whileOff = soundsOf(worstTornado("w2", "w1"))
            phone.allowNotifications(true)
            listOf(first, whileOff, soundsOf(worstTornado("w2", "w1")), soundsOf(worstTornado("w2", "w1")))
        },
        way("it comes in the sync that announces what was missed", 0, 1) {
            phone.allowNotifications(false)
            val whileOff = soundsOf(tornado("w1"))
            phone.allowNotifications(true)
            listOf(whileOff, soundsOf(worstTornado("w2", "w1")))
        },
        way("the place has two tabs", 1, 1, 0) {
            phone = NwsSyncRig(listOf(DULUTH, DULUTH))
            listOf(soundsOf(tornado("w1")), soundsOf(worstTornado("w2", "w1")), soundsOf(worstTornado("w2", "w1")))
        },
        way("the language was changed", 1, 1, 0) {
            speak(otherLanguage)
            val sounds = listOf(soundsOf(tornado("w1")), soundsOf(worstTornado("w2", "w1")))
            speak(language)
            sounds + soundsOf(worstTornado("w2", "w1"))
        },
        way("it falls and rises again", 1, 1, 0, 1, 0) {
            listOf(
                soundsOf(tornado("w1")), soundsOf(worstTornado("w2", "w1")), soundsOf(tornado("w3", "w1", "w2")),
                soundsOf(worstTornado("w4", "w1", "w2", "w3")), soundsOf(worstTornado("w5", "w1", "w2", "w3", "w4"))
            )
        },
        way("two alerts at once", 2, 1, 0, count = 2) {
            listOf(
                soundsOf(blizzard("b"), tornado("w1")), soundsOf(blizzard("b"), worstTornado("w2", "w1")), soundsOf(worstTornado("w2", "w1"), blizzard("b"))
            )
        },
        // Of two that name the same message one goes on with its notification, and the other is new: an accepted limit (NwsSimulationTest).
        way("two that name the same message, after a clear: the other one can still rise", 1, 2, 1, count = 2) {
            listOf(
                soundsOf(tornado("w1")), soundsOf(tornado("a", "w1"), worstTornado("b", "w1")),
                soundsAfterAClear(worstTornado("a2", "a", "w1"), worstTornado("b2", "b", "w1"))
            )
        },
        way("the phone first sees it in the message that it will run out", 1, 0) {
            listOf(soundsOf(tornadoRunningOut("w2", "w1")), soundsOf(tornadoRunningOut("w2", "w1")))
        },
        way("the cache was cleared before it, and it comes in the message that the warning will run out", 1, 1, 0) {
            listOf(
                soundsOf(tornado("w1")), soundsAfterAClear(tornadoRunningOut("w2", "w1")), soundsOf(tornadoRunningOut("w2", "w1"))
            )
        },
        way("the cache is cleared after it, and then the emergency will run out", 1, 0, 0) {
            listOf(
                soundsOf(worstTornado("w1")), soundsAfterAClear(tornadoRunningOut("w2", "w1")), soundsOf(tornadoRunningOut("w2", "w1"))
            )
        },
        way("it falls: the notification and the banner are those of the warning again", 1, 0, title = "Tornado Warning") {
            listOf(soundsOf(worstTornado("w1")), soundsOf(tornado("w2", "w1")))
        }
    )

    private fun speak(language: String) {
        RuntimeEnvironment.setQualifiers(language)
        Locale.setDefault(Locale.forLanguageTag(language))
    }

    private fun checkEveryWay(language: String) {
        this.language = language
        for (way in ways()) {
            phone = NwsSyncRig()
            assertEquals(way.name, way.sounds, way.play())
            assertEquals(way.name, way.title, titleOfTheFirst())
            assertEquals(way.name, way.banner, bannerTexts(DULUTH).take(way.banner.size))
        }
    }

    private fun titleOfTheFirst(): String {
        val first = DisplayAlert.activeAt(phone.context, phone.preferences, DULUTH, Instant.now()).first()
        val alert = phone.shownAt(DULUTH).single { it.id == first.id }
        return phone.notificationOf(alert, DULUTH)!!.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    }

    /**
     * The visible texts of the banner on the main screen, from top to bottom, without the button. Read at once: with idle() in between, the clock of
     * the main screen could set the banner to its own place when a minute begins.
     */
    private fun bannerTexts(place: LocationItem): List<String> {
        main.alertBannerManager.updateAlertBanner(place)
        val banner: View = main.findViewById(R.id.layoutAlertBanner)
        assertEquals(View.VISIBLE, banner.visibility)
        return listOf(R.id.tvAlertHeaderTitle, R.id.tvAlertHeadline, R.id.tvAlertInstructions, R.id.tvAlertDetails, R.id.tvAlertSource)
            .map { banner.findViewById<TextView>(it) }.filter { it.visibility == View.VISIBLE }.map { it.text.toString() }
    }

    @Test
    @Config(qualifiers = "en")
    fun everyRiseSoundsOnceAndIsNamed() = checkEveryWay("en")

    /** The service's names stay English. */
    @Test
    @Config(qualifiers = "fr")
    fun everyRiseSoundsOnceAndIsNamedOnAFrenchPhone() = checkEveryWay("fr")

    @Test
    @Config(qualifiers = "en")
    fun theBannerNamesEveryEmergencyAboveTheNumber() {
        phone = NwsSyncRig()
        phone.syncListing(blizzard("b"), worstFlood("f"), flood("g"), worstTornado("t"), worstTornado("u"))

        val texts = bannerTexts(DULUTH)
        assertEquals(setOf("🚨 $TORNADO", "🚨 $FLOOD"), texts[0].lines().toSet())
        assertEquals("Each name once", 2, texts[0].lines().size)
        assertEquals(listOf("🚨 5 ACTIVE WEATHER ALERTS", "Tap to view details", "Source: U.S. National Weather Service (NWS)"), texts.drop(1))
    }

    @Test
    @Config(qualifiers = "fr")
    fun theFrenchBannerSaysTheRestInFrench() {
        phone = NwsSyncRig()
        phone.syncListing(blizzard("b"), worstTornado("t"))

        assertEquals(
            listOf(
                "🚨 TORNADO EMERGENCY", "🚨 2 ALERTES MÉTÉO EN VIGUEUR", "Touchez pour voir les détails",
                "Source\u00a0: National Weather Service des États-Unis (NWS)"
            ),
            bannerTexts(DULUTH)
        )
    }

    /** When the emergency is over, the banner has nothing left of it. */
    @Test
    @Config(qualifiers = "en")
    fun withoutAnEmergencyTheBannerGivesTheNumberOnly() {
        phone = NwsSyncRig()
        phone.syncListing(blizzard("b"), worstTornado("t"))
        bannerTexts(DULUTH)
        phone.syncListing(blizzard("b"), tornado("t2", "t"))

        assertEquals(listOf("🚨 2 ACTIVE WEATHER ALERTS", "Tap to view details", "Source: U.S. National Weather Service (NWS)"), bannerTexts(DULUTH))
    }

    /** An alert of Canada or Europe that is called like an emergency is as serious as its colour, and no more. */
    @Test
    @Config(qualifiers = "en")
    fun forTheOtherServicesTheNameChangesNothing() {
        val toronto = LocationItem(id = 3L, name = "Toronto", country = "Canada", countryCode = "CA", latitude = 43.6532, longitude = -79.3832)
        val berlin = LocationItem(id = 4L, name = "Berlin", country = "Germany", countryCode = "DE", latitude = 52.52, longitude = 13.405)
        for ((source, place) in listOf(AlertSource.ECCC to toronto, AlertSource.METEOALARM to berlin)) {
            phone = NwsSyncRig(listOf(place))
            fun alert(id: String, event: String, severity: AlertSeverity, vararg follows: String) = UnifiedAlert(
                id = id, source = source, locationLat = place.latitude, locationLon = place.longitude, severity = severity, eventNative = event,
                headline = null, description = null, instruction = null, onset = null, expires = "2099-01-01T00:00:00Z", areaDesc = null,
                msgType = if (follows.isEmpty()) "Alert" else "Update", references = follows.toList(), sent = phone.time(0).plus(Duration.ofSeconds(id.last().code.toLong())).toString()
            )

            fun sync(vararg alerts: UnifiedAlert): String = phone.sync(
                other = object : AlertProvider {
                    override val source = source
                    override suspend fun fetchAlertsForLocation(location: LocationItem) = AlertFetchResult.Success(alerts.toList())
                }
            )
            assertEquals("$source", "w1 sound", sync(alert("w1", "Tornado Warning", AlertSeverity.RED)))
            assertEquals("$source", "w2 silent", sync(alert("w2", TORNADO, AlertSeverity.RED, "w1")))
            assertEquals("$source: its severity still counts", "o1 sound, w2 stays", sync(alert("o1", TORNADO, AlertSeverity.ORANGE), alert("w2", TORNADO, AlertSeverity.RED, "w1")))
            assertEquals("$source", "🚨 2 ACTIVE WEATHER ALERTS", bannerTexts(place).first())
            assertEquals("$source", setOf(false), phone.clearCache().values.single().values.map { it.isEmergency }.toSet())
        }
    }

    private companion object {
        const val TORNADO = "TORNADO EMERGENCY"
        const val FLOOD = "FLASH FLOOD EMERGENCY"
    }
}
