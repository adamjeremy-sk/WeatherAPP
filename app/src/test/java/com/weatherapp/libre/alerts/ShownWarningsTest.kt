// Tests how many warnings of a place a screen remembers as shown, and what it forgets first.
package com.weatherapp.libre.alerts

import android.app.Application
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.edmonton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShownWarningsTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val preferences = LocationPreferences(app)
    private val now = Instant.parse("2026-12-27T12:00:00Z")
    private val place = GlobalAlertCache.cacheKey(edmonton)

    @Before
    fun optIn() = preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)

    /** The banner's warnings for one message for each of [ids], which has [references] earlier messages. */
    private fun warnings(vararg ids: String, references: Int = 0): List<DisplayAlert> {
        GlobalAlertCache.clearAll(app)
        val messages = ids.map { id ->
            UnifiedAlert(
                id, AlertSource.ECCC, edmonton.latitude, edmonton.longitude, AlertSeverity.ORANGE, "Wind Warning", null, null, null, null, null, null,
                references = List(references) { "$id-before-$it" }, sent = now.toString()
            )
        }
        GlobalAlertCache.writeAlertsForLocation(app, edmonton, messages)
        return DisplayAlert.activeAt(app, preferences, edmonton, now).also { assertEquals(ids.size, it.size) }
    }

    /** A hundred that came and went one after the other: the first one is not new when it comes back, also after a turn. */
    @Test
    fun aHundredWarningsAreRemembered() {
        val all = (1..100).map { warnings("w$it") }
        val shown = ShownWarnings()
        all.forEach { shown.note(place, it) }
        assertTrue("Every one", all.none { shown.hasNew(place, it) })
        val restored = ShownWarnings().apply { restore(shown.save()) }
        assertTrue("Restored", all.none { restored.hasNew(place, it) })
    }

    /** Android has little room for the state of a screen: the oldest go. */
    @Test
    fun theOldestAreForgotten() {
        val all = (1..400).map { warnings("w$it") }
        val shown = ShownWarnings()
        all.forEach { shown.note(place, it) }
        assertTrue(shown.hasNew(place, all.first()))
        assertFalse(shown.hasNew(place, all.last()))
        assertTrue("${shown.save()}".length < 10_000)
    }

    /** Else the page would jump to them every minute. */
    @Test
    fun whatIsOnTheBannerIsNeverForgotten() {
        for ((ids, references) in listOf(listOf("a") to 300, listOf("a", "b") to 210, (1..250).map { "w$it" } to 0)) {
            val shown = ShownWarnings()
            shown.note(place, warnings("old"))
            val alerts = warnings(*ids.toTypedArray(), references = references)
            assertTrue(shown.hasNew(place, alerts))
            repeat(2) {
                shown.note(place, alerts)
                assertFalse("${ids.size} with $references each", shown.hasNew(place, alerts))
                for (alert in alerts) assertFalse(alert.id, shown.hasNew(place, listOf(alert)))
            }
            assertTrue("The older one made room", shown.hasNew(place, warnings("old")))
        }
    }
}
