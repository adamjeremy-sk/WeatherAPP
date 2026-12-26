// Tests what a sync does with the alerts of the U.S. National Weather Service as they are issued, updated, replaced and ended.
package com.weatherapp.libre.alerts

import com.google.gson.JsonObject
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.DULUTH
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.NEWARK
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [NwsSyncRig.RecordingNotificationManager::class])
class NwsSyncTest {

    private var phone = NwsSyncRig()

    /** The recorded [file] as message [id], sent now; [ends] and [expires] are minutes from the start of the test. */
    private fun message(
        file: String,
        id: String,
        ends: Long? = 600,
        expires: Long = ends ?: 600,
        follows: List<String> = emptyList(),
        followsExpired: List<String> = emptyList(),
        index: Int = 0,
        action: String? = null,
        event: String? = null,
        threat: String? = null
    ): JsonObject = NwsRecordings.message(
        file, index, id, sent = phone.time(0), expires = phone.time(expires), ends = ends?.let { phone.time(it) },
        follows = follows, followsExpired = followsExpired, action = action, event = event, threat = threat
    )

    private fun storm(id: String, ends: Long = 600, expires: Long = ends, follows: List<String> = emptyList(), followsExpired: List<String> = emptyList()) =
        message("point_duluth", id, ends, expires, follows, followsExpired)

    private fun blizzard(id: String, follows: List<String> = emptyList()) = message("extreme", id, follows = follows)

    private fun floodWithoutEnd(id: String, expires: Long, follows: List<String> = emptyList()) =
        message("no_end", id, ends = null, expires = expires, follows = follows)

    private fun freezeWatch(id: String) = message("point_valdosta", id, index = 2)

    private fun freezeWarning(id: String, follows: List<String> = emptyList()) = message("point_valdosta", id, index = 1, follows = follows, action = "NEW")

    private fun expiryOf(id: String) = phone.shownAt(DULUTH).single { it.id == id }.expires

    @Test
    fun aWarningSoundsOnceAndEndsWhenItIsNoLongerListed() {
        assertEquals("w sound", phone.syncListing(storm("w")))
        assertEquals("w stays", phone.syncListing(storm("w")))
        assertEquals("other sound", phone.syncListing(blizzard("other")))
        assertEquals("One Alert Log entry each", 2, AlertLogRepository.getAllEntries(phone.context).size)
    }

    @Test
    fun threeMessagesOfOneWarningAreOneNotification() {
        assertEquals("w1 sound", phone.syncListing(storm("w1")))
        assertEquals("w2 silent", phone.syncListing(storm("w2", follows = listOf("w1"))))
        assertEquals("w3 silent", phone.syncListing(storm("w3", follows = listOf("w1", "w2"))))
        assertEquals("One Alert Log entry", 1, AlertLogRepository.getAllEntries(phone.context).size)
    }

    /** The phone was offline while the second message was the current one, and the first had expired when the third was sent. */
    @Test
    fun anUpdateThatNamesTheKnownMessageAsExpiredFollowsItToo() {
        phone.syncListing(storm("w1"))

        assertEquals("w3 silent", phone.syncListing(storm("w3", follows = listOf("w2"), followsExpired = listOf("w0", "w1"))))
    }

    @Test
    fun aMoreSevereUpdateSoundsAndALessSevereOneDoesNot() {
        phone.syncListing(storm("w1"))

        assertEquals("w2 sound", phone.syncListing(blizzard("w2", follows = listOf("w1"))))
        assertEquals("w3 silent", phone.syncListing(storm("w3", follows = listOf("w2"))))
    }

    @Test
    fun theWarningThatReplacesAWatchSounds() {
        assertEquals("watch sound", phone.syncListing(freezeWatch("watch")))
        assertEquals("warning sound", phone.syncListing(freezeWarning("warning")))
    }

    @Test
    fun theWarningSoundsAlsoWhenItNamesTheWatch() {
        phone.syncListing(freezeWatch("watch"))

        assertEquals("warning sound", phone.syncListing(freezeWarning("warning", follows = listOf("watch"))))
    }

    /** As recorded for Valdosta: the warning is for this night and the watch for the next. */
    @Test
    fun aWarningBesideItsWatchLeavesTheWatch() {
        phone.syncListing(freezeWatch("watch"))

        assertEquals("warning sound, watch stays", phone.syncListing(freezeWatch("watch"), freezeWarning("warning", follows = listOf("watch"))))
    }

    @Test
    fun aListedWarningThatIsOverEnds() {
        for (over in listOf(
            NwsRecordings.alerts("ended_cancelled")[0], NwsRecordings.alerts("ended_replaced")[0],
            message("point_duluth", "w2", follows = listOf("w1"), action = "CAN"),
            message("point_duluth", "w2", follows = listOf("w1"), action = "UPG")
        )) {
            phone = NwsSyncRig()
            phone.syncListing(storm("w1"))
            assertEquals("", phone.syncListing(over))
            assertEquals("The end is listed, so the service is not asked again", 0, phone.waits)
        }
    }

    /** The code EXP: the warning is about to run out, and holds until it does. */
    @Test
    fun theMessageThatAnnouncesTheEndIsASilentUpdate() {
        fun last() = message("point_duluth", "w2", ends = 10, expires = 12, follows = listOf("w1"), action = "EXP")
        phone.syncListing(storm("w1", ends = 10))

        assertEquals("w2 silent", phone.syncListing(last()))
        phone.pass(9)
        assertEquals("w2 stays", phone.syncListing(last()))
        phone.pass(2)
        assertEquals("", phone.syncListing(last()))
    }

    /**
     * The words that give the highest threat are in no recorded message, so they are put into recorded ones. A Tornado Warning is of severity
     * Extreme from the start, the two others are only Severe.
     */
    @Test
    fun aRiseToTheHighestDamageThreatSoundsOnce() {
        for ((file, index, threat) in listOf(
            Triple("tornado_whole_life", 0, "CATASTROPHIC"), Triple("storm_with_shape", 3, "CATASTROPHIC"), Triple("storm_with_shape", 1, "DESTRUCTIVE")
        )) {
            phone = NwsSyncRig()
            assertEquals("w1 sound", phone.syncListing(message(file, "w1", index = index)))
            assertEquals("w2 sound", phone.syncListing(message(file, "w2", index = index, follows = listOf("w1"), threat = threat)))
            assertEquals("w3 silent", phone.syncListing(message(file, "w3", index = index, follows = listOf("w2"), threat = threat)))
            assertEquals("w4 silent", phone.syncListing(message(file, "w4", index = index, follows = listOf("w3"))))
            assertEquals("The rise is in the Alert Log too", 2, AlertLogRepository.getAllEntries(phone.context).size)
        }
    }

    @Test
    fun aWarningThatHasTheHighestDamageThreatFromTheStartSoundsOnce() {
        assertEquals("w1 sound", phone.syncListing(message("tornado_whole_life", "w1", threat = "CATASTROPHIC")))
        assertEquals("w1 stays", phone.syncListing(message("tornado_whole_life", "w1", threat = "CATASTROPHIC")))
        assertEquals("w2 silent", phone.syncListing(message("tornado_whole_life", "w2", follows = listOf("w1"), threat = "CATASTROPHIC")))
    }

    @Test
    fun twoWarningsThatNameTheSameMessageAreBothShown() {
        phone.syncListing(storm("w1"))

        assertEquals(
            "a silent, b sound",
            phone.syncListing(storm("a", follows = listOf("w1")), message("message_expired_event_goes_on", "b", follows = listOf("w1")).also(::makeAWarning))
        )
        assertEquals("a stays", phone.syncListing(storm("a", follows = listOf("w1"))))
    }

    private fun makeAWarning(alert: JsonObject) {
        val code = alert.getAsJsonObject("properties").getAsJsonObject("parameters").getAsJsonArray("VTEC")
        code.add(code.remove(0).asString.replace(".Y.", ".W."))
    }

    @Test
    fun anUpdateOfTwoMessagesLeavesOneNotification() {
        phone.syncListing(storm("a"), blizzard("b"))

        assertEquals("c silent", phone.syncListing(blizzard("c", follows = listOf("a", "b"))))
    }

    /** The user was told of the warning and not of the advisory, so the update goes on with the warning's notification. */
    @Test
    fun anUpdateOfAnAdvisoryAndAWarningFollowsTheWarning() {
        phone.syncListing(message("message_expired_event_goes_on", "advisory"), storm("warning"))

        assertEquals("both silent", phone.syncListing(storm("both", follows = listOf("advisory", "warning"))))
    }

    /** The recorded Local Area Emergency is of the highest severity and quiet all the same: the notification counts first. */
    @Test
    fun anUpdateFollowsTheAnnouncedAlertAlsoWhenAQuietOneIsMoreSevere() {
        assertEquals("missing in the app only, warning sound", phone.syncListing(message("emergency_without_code", "missing"), storm("warning")))

        assertEquals("both silent", phone.syncListing(storm("both", follows = listOf("missing", "warning"))))
    }

    /** With the emergency the update has nothing new to say; with the other warning it would. */
    @Test
    fun anUpdateOfAnEmergencyAndAnotherWarningFollowsTheEmergency() {
        fun emergency(id: String, vararg follows: String) = message("tornado_whole_life", id, follows = follows.toList(), threat = "CATASTROPHIC")
        phone.syncListing(blizzard("a"), emergency("b"))

        assertEquals("c silent", phone.syncListing(emergency("c", "a", "b")))
    }

    /** Whatever their order in the list: the notification goes on with the announced one, and of two such with the more severe one. */
    @Test
    fun ofTwoUpdatesTheMoreImportantOneGoesOnWithTheNotification() {
        fun gale(id: String) = message("several_references", id, follows = listOf("w1"))
        fun missing(id: String) = message("emergency_without_code", id, follows = listOf("w1"))
        phone.syncListing(storm("w1"))
        assertEquals("a sound, b silent", phone.syncListing(gale("a"), storm("b", follows = listOf("w1"))))

        phone = NwsSyncRig()
        phone.syncListing(storm("w1"))
        assertEquals("a in the app only, b silent", phone.syncListing(missing("a"), storm("b", follows = listOf("w1"))))
    }

    /** Nobody was told of the advisory, which is as severe as the warning that follows it. */
    @Test
    fun aWarningThatFollowsAnAdvisoryExpiredSinceTheLastSyncSounds() {
        assertEquals("a in the app only", phone.syncListing(message("message_expired_event_goes_on", "a", ends = 10)))
        phone.pass(15)

        assertEquals("w sound", phone.syncListing(message("message_expired_event_goes_on", "w", follows = listOf("a")).also(::makeAWarning)))
    }

    @Test
    fun theWarningOutlastsItsMessage() {
        phone.syncListing(storm("w", ends = 600, expires = 30))
        phone.pass(60)

        assertEquals("w stays", phone.syncListing(storm("w", ends = 600, expires = 30)))
        assertEquals(NwsRecordings.text(phone.time(600)), expiryOf("w"))
    }

    @Test
    fun aWarningUntilFurtherNoticeHoldsWhileItIsListedAndWhileTheServiceFails() {
        assertEquals("f sound", phone.syncListing(floodWithoutEnd("f", expires = 30)))
        assertNull("Until further notice", expiryOf("f"))
        phone.pass(45)

        phone.answer = { throw IOException("no connection") }
        assertEquals("f stays", phone.sync())
        assertEquals("f stays", phone.syncListing(floodWithoutEnd("f", expires = 30)))
        assertEquals("", phone.syncListing())
    }

    /** The recorded emergency under a name that is announced (see [NwsRecordedTest]): it has neither an end nor a code. */
    @Test
    fun withoutAnEndAndACodeTheAlertHoldsWhileItIsListed() {
        fun emergency() = message("emergency_without_code", "c", ends = null, expires = 30, event = "Civil Emergency Message")
        assertEquals("c sound", phone.syncListing(emergency()))
        assertEquals(NwsRecordings.text(phone.time(30)), expiryOf("c"))
        phone.pass(45)

        assertEquals("c silent", phone.syncListing(emergency()))
        assertNull("Until further notice", expiryOf("c"))
        phone.pass(15)
        assertEquals("c stays", phone.syncListing(emergency()))
        assertEquals("", phone.syncListing())
    }

    /** Extended ten minutes before its end, between two syncs. */
    @Test
    fun anUpdateOfAWarningThatExpiredSinceTheLastSyncIsSilent() {
        phone.syncListing(storm("w1", ends = 10))
        phone.pass(15)

        assertEquals("w2 silent", phone.syncListing(storm("w2", ends = 90, follows = listOf("w1"))))
        assertEquals("One Alert Log entry", 1, AlertLogRepository.getAllEntries(phone.context).size)
    }

    @Test
    fun aMoreSevereUpdateOfAWarningThatExpiredSinceTheLastSyncSounds() {
        phone.syncListing(storm("w1", ends = 10))
        phone.pass(15)

        assertEquals("w2 sound", phone.syncListing(blizzard("w2", follows = listOf("w1"))))
    }

    @Test
    fun oneWrongEmptyAnswerCostsNothing() {
        phone.syncListing(storm("w"))
        val answers = mutableListOf(emptyList(), listOf(storm("w")))
        phone.answer = { NwsRecordings.answerWith(answers.removeAt(0)) }

        assertEquals("w stays", phone.sync())
        assertEquals("Asked again after a pause", 1, phone.waits)
        assertEquals(emptyList<List<JsonObject>>(), answers)
    }

    @Test
    fun anEmptyAnswerThatIsConfirmedEndsTheWarning() {
        phone.syncListing(storm("w"))
        phone.requests.clear()

        assertEquals("", phone.syncListing())
        assertEquals(2, phone.requests.size)
        assertEquals("Nothing is held any more, so the next one is believed at once", 1, phone.also { it.syncListing() }.waits)
        assertEquals(3, phone.requests.size)
    }

    @Test
    fun anEmptyAnswerThatCannotBeConfirmedEndsNothing() {
        phone.syncListing(storm("w"))
        var count = 0
        phone.answer = { if (count++ == 0) NwsRecordings.answerWith(emptyList()) else throw IOException("timeout") }

        assertEquals("w stays", phone.sync())
    }

    @Test
    fun aFailureInBetweenChangesNothing() {
        phone.syncListing(storm("w1"))
        phone.answer = { throw IOException("no connection") }
        assertEquals("w1 stays", phone.sync())

        assertEquals("w2 silent", phone.syncListing(storm("w2", follows = listOf("w1"))))
    }

    /** What cannot be read may be a warning that the phone holds. */
    @Test
    fun anAlertThatCannotBeReadEndsNothing() {
        val broken = storm("a").apply { getAsJsonObject("properties").remove("id") }
        phone.syncListing(storm("a"), blizzard("b"))

        assertEquals("a stays, b2 silent", phone.syncListing(broken, blizzard("b2", follows = listOf("b"))))
        assertEquals("a stays, b2 stays", phone.syncListing(broken))
        assertEquals("a stays", phone.syncListing(storm("a")))
    }

    /** No listing has it, so it would end at once, and an empty listing would be asked for again because of it. */
    @Test
    fun aMadeUpAlertOfTheTestMenuStaysAndIsNotAskedFor() {
        phone.syncListing(storm("t"))
        val madeUp = phone.shownAt(DULUTH).single().copy(isTest = true)
        phone = NwsSyncRig()
        GlobalAlertCache.writeAlertsForLocation(phone.context, DULUTH, listOf(madeUp))

        phone.syncListing()
        assertEquals(listOf("t"), phone.shownAt(DULUTH).map { it.id })
        assertEquals(0, phone.waits)
        phone.syncListing(blizzard("b"))
        assertEquals(setOf("b", "t"), phone.shownAt(DULUTH).map { it.id }.toSet())
    }

    @Test
    fun aPlaceOnTwoTabsIsAskedForOnce() {
        phone = NwsSyncRig(listOf(DULUTH, DULUTH))

        assertEquals("w sound", phone.syncListing(storm("w")))
        assertEquals(listOf(DULUTH), phone.requests)
        assertEquals("w stays", phone.syncListing(storm("w")))
    }

    @Test
    fun eachPlaceHasItsOwnWarnings() {
        phone = NwsSyncRig(listOf(DULUTH, NEWARK))
        phone.answer = { place -> NwsRecordings.answerWith(listOf(storm("shared")) + if (place.name == "Newark") listOf(blizzard("own")) else emptyList()) }

        assertEquals("shared sound", phone.sync())
        assertEquals("own sound, shared sound", phone.state(NEWARK))

        phone.answer = { place -> NwsRecordings.answerWith(if (place.name == "Newark") listOf(blizzard("own")) else listOf(storm("shared"))) }
        assertEquals("shared stays", phone.sync())
        assertEquals("own stays", phone.state(NEWARK))
    }

    @Test
    fun aChangeOfThePhonesLanguageChangesNothing() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            phone.syncListing(storm("w"))
            Locale.setDefault(Locale.FRANCE)
            assertEquals("w stays", phone.syncListing(storm("w")))
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun aClearedWarningComesBackSilentlyAlsoAsItsUpdate() {
        phone.syncListing(storm("a1"), blizzard("b"))
        val known = phone.clearCache()
        assertEquals("", phone.state())

        phone.answer = { NwsRecordings.answerWith(listOf(storm("a2", followsExpired = listOf("a1")), blizzard("b"))) }
        assertEquals("a2 silent, b silent", phone.sync(known))
        assertEquals("a2 stays, b stays", phone.sync())
    }

    @Test
    fun afterARestartOfThePhoneAWarningComesBackSilentlyAndAnEndedOneDoesNot() {
        phone.syncListing(storm("a"), blizzard("b"))
        phone.startPhone(2)

        assertEquals("a silent", phone.syncListing(storm("a")))
    }

    @Test
    fun anUpdateRightAfterARestartIsSilent() {
        phone.syncListing(storm("a1"))
        phone.startPhone(2)

        assertEquals("a2 silent", phone.syncListing(storm("a2", follows = listOf("a1"))))
    }
}
