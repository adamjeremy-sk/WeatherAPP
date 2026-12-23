// Tests that a warning goes as soon as a later message replaces or cancels it, before MeteoGate is listed in full again.
package com.weatherapp.libre.alerts

import android.content.Context
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertFetchResult
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.alerts.providers.MeteoAlarmProvider
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateDetailMemo
import com.weatherapp.libre.alerts.providers.meteoalarm.MeteoGateLiveLinks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoGateReplacedTest {

    @get:Rule
    val cache = TemporaryFolder()

    // GlobalAlertCache drops expired alerts by the real clock, so the made-up warnings expire in 2099.
    private val expires = Instant.parse("2099-01-01T00:00:00Z").toEpochMilli()
    private var clock = T0
    private val service = FakeMeteoGate({ clock })
    private val liveLinks = MeteoGateLiveLinks()
    private val memo = MeteoGateDetailMemo()

    private fun alerts(): List<UnifiedAlert> {
        val result = runBlocking {
            MeteoAlarmProvider(
                api = service,
                detailMemo = memo,
                nowMillis = { clock },
                cacheDirectory = cache.root,
                liveLinks = liveLinks,
                phoneLanguage = { "en" }
            ).fetchAlertsForLocation(BERLIN)
        }
        assertTrue("Expected Success, got $result", result is AlertFetchResult.Success)
        return (result as AlertFetchResult.Success).alerts
    }

    private fun ids() = alerts().map { it.id }

    // The form of the recorded messages, such as "emk@hnms.gr,2.49.0.0.300.0.GR.261221133900.001000007,2026-12-21T13:39:00+00:00".
    private fun referenceTo(id: String) = "sender@test,cap.$id,2026-12-14T23:00:00+00:00"

    /** Lists "old", "apart" and [more] at T0, then sets the clock to the next sync. */
    private fun firstSync(vararg more: String) {
        for (id in listOf("old", "apart") + more) service.addWarning(id, T0 - HOUR, expiresMillis = expires)
        assertEquals(listOf("cap.old", "cap.apart") + more.map { "cap.$it" }, ids())
        clock = T0 + 15 * MINUTE
    }

    @Test
    fun updateReplacesTheWarningsItRefersTo() {
        firstSync("older")
        service.addWarning(
            "update", T0 + MINUTE, expiresMillis = expires, msgType = "Update", references = "${referenceTo("older")} ${referenceTo("old")}"
        )

        assertEquals(setOf("cap.apart", "cap.update"), ids().toSet())
        clock = T0 + 30 * MINUTE
        assertEquals("And at every later sync", setOf("cap.apart", "cap.update"), ids().toSet())
    }

    @Test
    fun updateForAnotherPlaceReplacesNothingHere() {
        firstSync()
        service.addWarning(
            "update", T0 + MINUTE, shape = square(8.0, 47.0, 8.5, 47.5), expiresMillis = expires, msgType = "Update", references = referenceTo("old")
        )

        assertEquals(listOf("cap.old", "cap.apart"), ids())
    }

    // Two messages that name each other must not make both disappear.
    @Test
    fun onlyALaterMessageReplaces() {
        service.addWarning("first", T0 - 2 * HOUR, expiresMillis = expires, references = referenceTo("second"))
        service.addWarning("second", T0 - HOUR, expiresMillis = expires, references = "${referenceTo("first")} ${referenceTo("second")}")

        assertEquals(listOf("cap.second"), ids())
    }

    @Test
    fun cancelEndsTheWarningAndIsNeverShown() {
        val context: Context = RuntimeEnvironment.getApplication()
        firstSync()
        clock = T0
        GlobalAlertCache.writeAlertsForLocation(context, BERLIN, alerts())
        assertEquals(2, GlobalAlertCache.readAlertsForLocation(context, BERLIN).size)

        clock = T0 + 15 * MINUTE
        service.addWarning("end", T0 + MINUTE, expiresMillis = expires, msgType = "Cancel", references = referenceTo("old"))
        val fetched = alerts()
        assertEquals(listOf("Alert", "Cancel"), fetched.map { it.msgType })

        GlobalAlertCache.writeAlertsForLocation(context, BERLIN, fetched)
        assertEquals(listOf("cap.apart"), GlobalAlertCache.readAlertsForLocation(context, BERLIN).map { it.id })
    }

    // The end of a warning can be sent as green, and its message can expire at once; the cached warning must still go.
    @Test
    fun greenOrExpiredCancelStillEndsTheWarning() {
        val context: Context = RuntimeEnvironment.getApplication()
        for ((name, level, end) in listOf(Triple("green", "1; green; Minor", expires), Triple("expired", "3; orange; Severe", T0 + 2 * MINUTE))) {
            clock = T0
            service.addWarning("of$name", T0 - HOUR, expiresMillis = expires)
            GlobalAlertCache.writeAlertsForLocation(context, BERLIN, alerts())
            assertTrue(GlobalAlertCache.readAlertsForLocation(context, BERLIN).any { it.id == "cap.of$name" })

            clock = T0 + 15 * MINUTE
            // The service lists the message as active, although its own expiry has passed.
            service.addWarning("end$name", T0 + MINUTE, expiresMillis = end, msgType = "Cancel", level = level, references = referenceTo("of$name"))
            service.alwaysActive += "end$name"
            GlobalAlertCache.writeAlertsForLocation(context, BERLIN, alerts())
            val shown = GlobalAlertCache.readAlertsForLocation(context, BERLIN).map { it.id }
            assertFalse("$name: $shown", "cap.of$name" in shown || "cap.end$name" in shown)
            File(cache.root, "meteogate/DE.json").delete()
        }
    }

    private companion object {
        // A fixed clock (AGENTS.md rule 20): 2026-12-15T00:00:00Z.
        const val T0 = 1_797_292_800_000L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
