// Tests that an advisory or a statement of the U.S. National Weather Service is in the app only, whichever way notifications are posted, and that one that becomes a warning is announced.
package com.weatherapp.libre.alerts

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.DULUTH
import com.weatherapp.libre.alerts.models.UnifiedAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [NwsSyncRig.RecordingNotificationManager::class])
class NwsQuietAlertsTest {

    private lateinit var phone: NwsSyncRig

    @Before
    fun setUp() {
        phone = NwsSyncRig()
    }

    /** The recorded Winter Weather Advisory, moderate, as message [id]. */
    private fun advisory(id: String, follows: List<String> = emptyList(), significance: Char? = null): JsonObject = NwsRecordings.message(
        "message_expired_event_goes_on", id = id, sent = phone.time(0), expires = phone.time(600), ends = phone.time(600),
        follows = follows, significance = significance
    )

    /** The recorded Winter Storm Warning, severe. */
    private fun warning(id: String, follows: List<String> = emptyList(), significance: Char? = null, action: String? = null): JsonObject =
        NwsRecordings.message(
            "point_duluth", id = id, sent = phone.time(0), expires = phone.time(600), ends = phone.time(600), follows = follows, action = action,
            significance = significance
        )

    private fun log() = AlertLogRepository.getAllEntries(phone.context).map { it.alertEvent }

    @Test
    fun aSyncPostsAndLogsNoAdvisory() {
        assertEquals("a in the app only, w sound", phone.syncListing(advisory("a"), warning("w")))
        assertEquals("a in the app only, w stays", phone.syncListing(advisory("a"), warning("w")))
        assertEquals("The log holds what was announced", listOf("Winter Storm Warning"), log())
    }

    @Test
    fun anUpdateOfAnAdvisoryStaysQuiet() {
        phone.syncListing(advisory("a1"))

        assertEquals("a2 in the app only", phone.syncListing(advisory("a2", follows = listOf("a1"))))
    }

    @Test
    fun whenNotificationsAreAllowedLaterOnlyTheWarningIsAnnounced() {
        phone.allowNotifications(false)
        assertEquals("a in the app only, w in the app only", phone.syncListing(advisory("a"), warning("w")))

        phone.allowNotifications(true)

        assertEquals("a in the app only, w sound", phone.syncListing(advisory("a"), warning("w")))
    }

    /** With the advisory alone nothing was announced, so the sync that could not ask anyone must leave the warnings to the next one. */
    @Test
    fun anAdvisoryDoesNotCountAsAnnounced() {
        phone.allowNotifications(false)
        phone.syncListing(advisory("a"))
        phone.allowNotifications(true)
        phone.answer = { throw HttpStatusException(500) }
        assertEquals("a in the app only", phone.sync())

        assertTrue(phone.context.getSharedPreferences("global_alert_cache_prefs", 0).getBoolean("alert_notifications_missed", false))
    }

    @Test
    fun afterARestartOfThePhoneOnlyTheWarningComesBack() {
        phone.syncListing(advisory("a"), warning("w"))
        phone.startPhone(2)

        assertEquals("a in the app only, w silent", phone.syncListing(advisory("a"), warning("w")))
    }

    @Test
    fun anAdvisoryThatBecomesAWarningIsAnnounced() {
        phone.syncListing(advisory("a1"))

        assertEquals("a2 sound", phone.syncListing(advisory("a2", follows = listOf("a1"), significance = 'W')))
        assertEquals("a3 silent", phone.syncListing(advisory("a3", follows = listOf("a2"), significance = 'W')))
        assertEquals(listOf("Winter Weather Advisory"), log())
    }

    @Test
    fun aWarningThatBecomesAnAdvisoryTakesItsNotificationAway() {
        phone.syncListing(warning("w1"))

        assertEquals("w2 in the app only", phone.syncListing(warning("w2", follows = listOf("w1"), significance = 'Y')))
        assertEquals("w3 sound", phone.syncListing(warning("w3", follows = listOf("w2"))))
    }

    /** The code EXP: its own text says that the danger has passed. The warning is shown, and a later message that it goes on is news. */
    @Test
    fun aWarningThatIsFirstSeenAsItRunsOutStaysSilentUntilItGoesOn() {
        fun last() = warning("w2", follows = listOf("w1"), action = "EXP")
        assertEquals("w2 in the app only", phone.syncListing(last()))
        assertEquals("Also while the same message is listed", "w2 in the app only", phone.syncListing(last()))
        assertEquals("And in the message that repeats it", "w3 in the app only", phone.syncListing(warning("w3", follows = listOf("w1", "w2"), action = "EXP")))

        assertEquals("w4 sound", phone.syncListing(warning("w4", follows = listOf("w1", "w2", "w3"), action = "CON")))
        assertEquals("Now the user knows it", "w5 silent", phone.syncListing(warning("w5", follows = listOf("w4"), action = "EXP")))
        assertEquals("w5 stays", phone.syncListing(warning("w5", follows = listOf("w4"), action = "EXP")))
        assertEquals(1, log().size)
    }

    @Test
    fun anAdvisoryThatRunsOutAsAWarningIsQuiet() {
        phone.syncListing(advisory("a1"))

        assertEquals("w in the app only", phone.syncListing(warning("w", follows = listOf("a1"), action = "EXP")))
    }

    /** The user was never told of the advisory, so clearing the cache does not make the warning that follows it a known one. */
    @Test
    fun aClearedAdvisoryIsNotKnown() {
        phone.syncListing(advisory("a1"), warning("w"))
        val known = phone.clearCache()
        assertEquals(setOf("w"), known.values.single().keys)

        phone.answer = { NwsRecordings.answerWith(listOf(advisory("a2", follows = listOf("a1"), significance = 'W'), warning("w"))) }
        assertEquals("a2 sound, w silent", phone.sync(known))
    }

    @Test
    fun alertsStoredBeforeTheFieldAreNotQuiet() {
        phone.syncListing(warning("w"))
        val stored = Gson().toJsonTree(phone.shownAt(DULUTH).single()).asJsonObject.apply { remove("isQuiet") }

        assertFalse(Gson().fromJson(stored, UnifiedAlert::class.java).isQuiet)
    }
}
