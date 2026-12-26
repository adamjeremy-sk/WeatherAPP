// Tests that a warning that rises makes one sound when another sync runs before the one that a clear of the cache asked for.
package com.weatherapp.libre.alerts

import com.google.gson.JsonObject
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.AlertProvider
import com.weatherapp.libre.alerts.workers.KnownAlert
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Duration

/**
 * The clear hands on what the user was told ("known") to a sync of its own. That one waits for its turn, and a failed one is tried again later, so
 * the regular sync can come first: it finds an empty cache, announces what is listed, and caches it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [NwsSyncRig.RecordingNotificationManager::class])
class ClearedCacheRiseTest {

    private var phone = NwsSyncRig()

    private fun message(file: String, index: Int, id: String, follows: List<String>, threat: String?): JsonObject = NwsRecordings.message(
        file, index, id, sent = phone.time(0), expires = phone.time(600), ends = phone.time(600), follows = follows, threat = threat
    )

    private fun tornado(id: String, vararg follows: String) = message("tornado_whole_life", 0, id, follows.toList(), null)

    private fun emergency(id: String, vararg follows: String) = message("tornado_whole_life", 0, id, follows.toList(), "CATASTROPHIC")

    private fun logSize() = AlertLogRepository.getAllEntries(phone.context).size

    /** The sync that the clear asked for. */
    private fun syncOfTheClear(known: Map<String, Map<String, KnownAlert>>, vararg messages: JsonObject): String {
        phone.answer = { NwsRecordings.answerWith(messages.toList()) }
        return phone.sync(known)
    }

    @Test
    fun aRiseToAnEmergencySoundsOnce() {
        phone.syncListing(tornado("w1"))
        val known = phone.clearCache()

        assertEquals("w2 sound", phone.syncListing(emergency("w2", "w1")))
        assertEquals("w2 silent", syncOfTheClear(known, emergency("w2", "w1")))
        assertEquals("One for the warning, one for the rise", 2, logSize())
    }

    @Test
    fun theMessageAfterTheEmergencyIsSilent() {
        phone.syncListing(tornado("w1"))
        val known = phone.clearCache()
        phone.syncListing(emergency("w2", "w1"))

        assertEquals("w3 silent", syncOfTheClear(known, emergency("w3", "w1", "w2")))
        assertEquals(2, logSize())
    }

    @Test
    fun aRetryOfTheSyncAfterAnotherOneIsSilent() {
        phone.syncListing(tornado("w1"))
        val known = phone.clearCache()
        phone.answer = { throw IOException("no connection") }
        assertEquals("", phone.sync(known))
        assertEquals("w2 sound", phone.syncListing(emergency("w2", "w1")))

        assertEquals("w2 silent", syncOfTheClear(known, emergency("w2", "w1")))
        assertEquals(2, logSize())
    }

    @Test
    fun aThunderstormThatBecomesDestructiveSoundsOnce() {
        phone.syncListing(message("storm_with_shape", 1, "s1", emptyList(), null))
        val known = phone.clearCache()
        fun destructive() = message("storm_with_shape", 1, "s2", listOf("s1"), "DESTRUCTIVE")

        assertEquals("s2 sound", phone.syncListing(destructive()))
        assertEquals("s2 silent", syncOfTheClear(known, destructive()))
        assertEquals(2, logSize())
    }

    /** What the other sync has told counts, and not what was told before the clear, also when the threat has fallen in between. */
    @Test
    fun aSecondRiseAfterTheClearSoundsAndAFallDoesNot() {
        phone.syncListing(emergency("w1"))
        val known = phone.clearCache()
        assertEquals("Nothing says to this sync that the user knows it", "w2 sound", phone.syncListing(tornado("w2", "w1")))
        assertEquals("The second rise", "w3 sound", syncOfTheClear(known, emergency("w3", "w1", "w2")))

        phone = NwsSyncRig()
        phone.syncListing(tornado("w1"))
        val knownThen = phone.clearCache()
        phone.syncListing(emergency("w2", "w1"))
        assertEquals("The fall", "w3 silent", syncOfTheClear(knownThen, tornado("w3", "w1", "w2")))
        assertEquals("The second rise", "w4 sound", phone.syncListing(emergency("w4", "w1", "w2", "w3")))
    }

    /** Also when what the other sync cached expires just before the sync of the clear. */
    @Test
    fun whatExpiredSinceTheClearCountsToo() {
        phone.syncListing(emergency("w1"))
        val known = phone.clearCache()
        val short = NwsRecordings.message(
            "tornado_whole_life", 0, "w2", sent = phone.time(0), expires = phone.time(10), ends = phone.time(10), follows = listOf("w1")
        )
        assertEquals("w2 sound", phone.syncListing(short))
        phone.pass(15)

        assertEquals("The second rise", "w3 sound", syncOfTheClear(known, emergency("w3", "w1", "w2")))
    }

    /** The third message names only the second, and the fourth only the first: the key of the chain is what ties them together. */
    @Test
    fun anUpdateThatNamesOnlyTheFirstMessageIsKnownAfterAClear() {
        phone.syncListing(tornado("w1"))
        phone.syncListing(tornado("w2", "w1"))
        assertEquals("w3 silent", phone.syncListing(tornado("w3", "w2")))

        assertEquals("w4 silent", syncOfTheClear(phone.clearCache(), tornado("w4", "w1")))
    }

    // Canada

    private val toronto = LocationItem(id = 3L, name = "Toronto", country = "Canada", countryCode = "CA", latitude = 43.6532, longitude = -79.3832)

    private fun canadian(id: String, severity: AlertSeverity, vararg follows: String, ends: Long = 600) = UnifiedAlert(
        id = id, source = AlertSource.ECCC, locationLat = toronto.latitude, locationLon = toronto.longitude, severity = severity,
        eventNative = "Blizzard Warning", headline = null, description = null, instruction = null, onset = null, expires = phone.time(ends).toString(),
        areaDesc = null, msgType = if (follows.isEmpty()) "Alert" else "Update", references = follows.toList(),
        sent = phone.time(0).plus(Duration.ofSeconds(follows.size.toLong())).toString()
    )

    private fun syncCanada(vararg alerts: UnifiedAlert, known: Map<String, Map<String, KnownAlert>> = emptyMap()): String = phone.sync(
        known,
        other = object : AlertProvider {
            override val source = AlertSource.ECCC
            override suspend fun fetchAlertsForLocation(location: LocationItem) = AlertFetchResult.Success(alerts.toList())
        }
    )

    @Test
    fun aRiseOfACanadianWarningSoundsOnce() {
        phone = NwsSyncRig(listOf(toronto))
        syncCanada(canadian("w1", AlertSeverity.ORANGE))
        val known = phone.clearCache()
        val risen = canadian("w2", AlertSeverity.RED, "w1")

        assertEquals("w2 sound", syncCanada(risen))
        assertEquals("w2 silent", syncCanada(risen, known = known))
        assertEquals(2, logSize())
    }

    /** The key of the chain says nothing about what expired: only the NWS gives an update the key of what it follows. */
    @Test
    fun aCanadianMessageThatComesBackAfterItsUpdateExpiredSounds() {
        phone = NwsSyncRig(listOf(toronto))
        syncCanada(canadian("w1", AlertSeverity.ORANGE))
        assertEquals("w2 silent", syncCanada(canadian("w2", AlertSeverity.ORANGE, "w1", ends = 10)))
        phone.pass(15)

        assertEquals("w1 sound", syncCanada(canadian("w1", AlertSeverity.ORANGE)))
    }
}
