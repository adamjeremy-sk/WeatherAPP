// Tests that a MeteoAlarm warning keeps the name of the service that issued it, and that a warning stored before the app kept it stays as it was told.
package com.weatherapp.libre.alerts

import android.app.NotificationManager
import android.content.Context
import com.google.gson.JsonParser
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoGateSenderNameTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: MeteoGateSyncRig

    @Before
    fun newPhone() {
        phone = MeteoGateSyncRig(folder.newFolder())
    }

    private fun shownName(): String? = phone.shownAt(BERLIN).single().senderName

    private fun nameFrom(sent: String?): String? {
        newPhone()
        phone.add("a", senderName = sent)
        phone.sync(0)
        return shownName()
    }

    @Test
    fun theNameIsKeptAsItWasSent() = assertEquals("Hnms Forecaster", nameFrom("Hnms Forecaster"))

    @Test
    fun anEmptyNameIsNone() {
        for (sent in listOf(null, "", "   ", "\n\t")) assertEquals("'$sent'", null, nameFrom(sent))
    }

    @Test
    fun aNameOfMoreThan120CharactersIsCutAtAWord() {
        val whole = "Wetterdienst ".repeat(9) + "Ost" // 120 characters
        assertEquals(120, whole.length)
        assertEquals(whole, nameFrom(whole))
        assertEquals("Wetterdienst ".repeat(9).trim() + "…", nameFrom(whole + "en"))
        assertEquals("A word that ends just there is whole", "Wetterdienst ".repeat(9) + "Os…", nameFrom("Wetterdienst ".repeat(9) + "Os und West"))
        assertEquals("One word only", "x".repeat(119) + "…", nameFrom("x".repeat(121)))
    }

    /** As an app before this field stored it. */
    private fun forgetTheNameInTheCache() {
        val stored = phone.context.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)
        val key = GlobalAlertCache.cacheKey(BERLIN)
        val entry = JsonParser.parseString(stored.getString(key, null)).asJsonObject
        val alert = entry["alerts"].asJsonArray.single().asJsonObject
        assertNotNull("Sanity: the name was stored", alert.remove("senderName"))
        stored.edit().putString(key, entry.toString()).commit()
        assertEquals(null, shownName())
    }

    private fun logged(): Int = runBlocking { AlertLogRepository.getAllEntries(phone.context) }.size

    /** A warning that the user was told of, stored without the name. */
    private fun toldWithoutTheName() {
        phone.add("a", senderName = "Deutscher Wetterdienst")
        assertEquals("a (sound)", phone.sync(0))
        forgetTheNameInTheCache()
    }

    @Test
    fun aStoredWarningGetsItsNameWithoutANewNotification() {
        toldWithoutTheName()
        val before = phone.shownAt(BERLIN).single()
        val notification = phone.notificationOf(before, BERLIN)

        phone.sync(15)

        val after = phone.shownAt(BERLIN).single()
        assertEquals("Only the name is new", before.copy(senderName = "Deutscher Wetterdienst"), after)
        assertSame("The notification of the first sync", notification, phone.notificationOf(after, BERLIN))
        assertEquals("One entry for each sound", 1, logged())
    }

    @Test
    fun aNotificationThatWasSwipedAwayStaysAwayWhenTheNameComes() {
        toldWithoutTheName()
        (phone.context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()

        assertEquals("a (no notification)", phone.sync(15))

        assertEquals("Deutscher Wetterdienst", shownName())
        assertEquals(1, logged())
    }

    @Test
    fun aDismissedWarningStaysDismissedWhenTheNameComes() {
        toldWithoutTheName()
        val preferences = LocationPreferences(phone.context)
        preferences.dismissAlert("cap.a", BERLIN)
        fun onTheBanner() = DisplayAlert.activeAt(phone.context, preferences, BERLIN, Instant.now()).map { it.id }
        assertEquals(emptyList<String>(), onTheBanner())

        phone.sync(15)

        assertEquals("Deutscher Wetterdienst", shownName())
        assertTrue(preferences.isAlertDismissed("cap.a", BERLIN))
        assertEquals(emptyList<String>(), onTheBanner())
        assertEquals(1, logged())
        assertFalse("Its text has no name of a service", "Wetterdienst" in phone.notificationOf(phone.shownAt(BERLIN).single(), BERLIN)?.extras.toString())
    }
}
