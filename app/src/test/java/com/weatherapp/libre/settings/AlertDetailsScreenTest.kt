// Tests the screen with the full text of the warnings in force, opened by a tap on the banner (R5.1, audit M3).
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import com.weatherapp.libre.withDescendants
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Duration
import java.time.Instant
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertDetailsScreenTest : MainScreenSettingsTestBase() {

    private val edmonton = LocationPreferences.DEFAULT_EDMONTON
    private lateinit var savedZone: TimeZone

    @Before
    fun optIn() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
    }

    @After
    fun restoreZone() = TimeZone.setDefault(savedZone)

    private fun alert(
        id: String,
        severity: AlertSeverity,
        instruction: String? = "Do $id",
        description: String? = "About $id",
        source: AlertSource = AlertSource.ECCC,
        sent: String? = "2098-12-30T09:30:00-06:00",
        expires: String? = "2098-12-31T18:00:00-06:00",
        isTest: Boolean = false
    ) = UnifiedAlert(
        id = id, source = source, locationLat = edmonton.latitude, locationLon = edmonton.longitude, severity = severity,
        eventNative = id, headline = "$id headline", description = description, instruction = instruction, onset = null,
        expires = expires, areaDesc = "$id area", sent = sent, isTest = isTest
    )

    private val yellow = alert("frost", AlertSeverity.YELLOW)
    private val red = alert("tornado", AlertSeverity.RED)
    private val orange = alert("wind", AlertSeverity.ORANGE)

    private val banner: View get() = main.findViewById(R.id.layoutAlertBanner)

    private fun write(vararg alerts: UnifiedAlert) = GlobalAlertCache.writeAlertsForLocation(app, edmonton, alerts.toList())

    private fun showOnBanner(vararg alerts: UnifiedAlert) {
        write(*alerts)
        main.alertBannerManager.updateAlertBanner(edmonton)
        idle()
    }

    private fun tapBanner(): Dialog {
        banner.performClick()
        idle()
        return latest()
    }

    private fun View.headerTitles(): List<TextView> = withDescendants().filter { it.id == R.id.tvAlertHeaderTitle }.map { it as TextView }

    /** The events on the screen, from top to bottom. */
    private fun Dialog.events(): List<String> = root().headerTitles().map { it.text.toString().removePrefix("🚨 ") }

    private fun Dialog.dismissButtons(): List<View> = root().withDescendants().filter { it.id == R.id.btnDismissAlert }

    @Test
    fun twoOrMoreWarningsOpenAsAListWithTheMostSevereFirst() {
        showOnBanner(yellow, red, orange)
        val screen = tapBanner()

        assertEquals(listOf("TORNADO", "WIND", "FROST"), screen.events())
        assertEquals("One of the app's screens", 1, manager.getMenuStackDepth())
    }

    @Test
    fun ofEquallySevereWarningsTheLatestComesFirst() {
        fun sentAt(id: String, time: String?) = alert(id, AlertSeverity.ORANGE, sent = time)
        // The offsets make the order of the texts another one than that of the moments.
        showOnBanner(
            sentAt("middle", "2098-12-30T11:00:00-06:00"), sentAt("undated", null),
            sentAt("latest", "2098-12-30T10:00:00-09:00"), sentAt("earliest", "2098-12-30T12:00:00+00:00")
        )

        assertEquals(listOf("LATEST", "MIDDLE", "EARLIEST", "UNDATED"), tapBanner().events())
    }

    @Test
    fun eachWarningIsShownInFull() {
        val long = "Line of the description.\n".repeat(80).trim()
        showOnBanner(yellow, red.copy(description = long))

        val screen = tapBanner()
        val all = screen.texts().joinToString("\n")

        for (text in listOf("tornado headline", "Do tornado", long, "tornado area", "frost headline", "Do frost", "About frost", "frost area")) {
            assertTrue("'${text.take(30)}' in $all", text in all)
        }
        assertEquals(2, all.split("Issued: Tue, Dec 30 • 9:30 AM • Expires: Wed, Dec 31 • 6:00 PM CST").size - 1)
        assertEquals(2, all.split("Source: Environment and Climate Change Canada (ECCC / CAP-CP Protocol)").size - 1)
        for (view in screen.root().withDescendants().filterIsInstance<TextView>()) {
            assertTrue("'${view.text}' is cut", view.maxLines == Int.MAX_VALUE || view.maxLines == -1 || view.text.length < 60)
        }
    }

    @Test
    fun theColourOfEachWarningIsThatOfItsSeverity() {
        showOnBanner(yellow, red, orange, alert("notice", AlertSeverity.UNKNOWN))

        val titles = tapBanner().root().headerTitles()

        val expected = listOf(palette().alertExtreme, palette().alertSevere, palette().alertModerate, palette().alertMinor)
        assertEquals(expected, titles.map { it.currentTextColor })
        val cards = titles.map { title -> generateSequence<Any>(title) { (it as View).parent }.filterIsInstance<MaterialCardView>().first() }
        assertEquals(expected, cards.map { it.strokeColorStateList!!.defaultColor })
        assertEquals(setOf(palette().surfaceCard), cards.map { it.cardBackgroundColor.defaultColor }.toSet())
    }

    @Test
    fun theBannersOwnDismissIsThereForOneWarningOnly() {
        showOnBanner(yellow, red)
        assertEquals(View.GONE, banner.findViewById<View>(R.id.btnDismissAlert).visibility)

        preferences.dismissAlert("frost", edmonton)
        main.alertBannerManager.updateAlertBanner(edmonton)

        assertEquals(View.VISIBLE, banner.findViewById<View>(R.id.btnDismissAlert).visibility)
        banner.findViewById<View>(R.id.btnDismissAlert).performClick()
        assertTrue(preferences.isAlertDismissed("tornado", edmonton))
    }

    @Test
    fun dismissTakesItsOwnWarningAwayAndTheLastOneClosesTheScreen() {
        showOnBanner(yellow, red)
        val screen = tapBanner()

        screen.dismissButtons()[1].performClick()
        idle()
        assertEquals("Dismissed", listOf(false, true), listOf("tornado", "frost").map { preferences.isAlertDismissed(it, edmonton) })
        assertEquals(listOf("TORNADO"), screen.events())
        assertEquals("The banner follows", "🚨 TORNADO", banner.findViewById<TextView>(R.id.tvAlertHeaderTitle).text.toString())

        screen.dismissButtons().single().performClick()
        idle()
        assertFalse(screen.isShowing)
        assertEquals(0, manager.getMenuStackDepth())
        assertEquals(View.GONE, banner.visibility)
    }

    @Test
    fun eachDismissSaysWhichWarningItDismisses() {
        showOnBanner(yellow, red)

        assertEquals(listOf("Dismiss: tornado", "Dismiss: frost"), tapBanner().dismissButtons().map { it.contentDescription?.toString() })
    }

    @Test
    fun aWarningThatExpiresLeavesTheOpenList() {
        showOnBanner(yellow.copy(expires = Instant.now().plusSeconds(3).toString()), red)
        val screen = tapBanner()
        assertEquals(listOf("TORNADO", "FROST"), screen.events())

        // The cache reads the real clock, the wait is on the main looper.
        Thread.sleep(3_100)
        org.robolectric.Shadows.shadowOf(app.mainLooper).idleFor(Duration.ofSeconds(5))

        assertEquals(listOf("TORNADO"), screen.events())
    }

    @Test
    fun aWarningThatASyncEndsOrAddsIsFollowedAtOnce() {
        showOnBanner(yellow, red)
        val screen = tapBanner()

        write(orange, red.copy(id = "end", msgType = "Cancel", references = listOf("tornado"), sent = "2098-12-30T10:00:00-06:00"))
        idle()
        assertEquals(listOf("WIND", "FROST"), screen.events())

        write(
            orange.copy(id = "end1", msgType = "Cancel", references = listOf("wind"), sent = "2098-12-30T10:00:00-06:00"),
            yellow.copy(id = "end2", msgType = "Cancel", references = listOf("frost"), sent = "2098-12-30T10:00:00-06:00")
        )
        idle()
        assertFalse("Nothing is left", screen.isShowing)
        assertEquals(View.GONE, banner.visibility)
    }

    @Test
    fun aClosedScreenStaysClosedWhenTheWarningsChange() {
        showOnBanner(yellow, red)
        tapBanner().pressBackKey()
        ShadowDialog.reset()

        write(orange)
        idle()

        assertEquals(null, ShadowDialog.getLatestDialog())
    }

    @Test
    fun aClosedScreenNoLongerListensToTheStoredWarnings() {
        showOnBanner(yellow, red)
        val title = { banner.findViewById<TextView>(R.id.tvAlertHeaderTitle).text.toString() }
        val screen = tapBanner()
        write(orange)
        idle()
        assertEquals("Sanity: the open screen updates the banner too", "🚨 3 ACTIVE WEATHER ALERTS", title())

        screen.pressBackKey()
        write(alert("rain", AlertSeverity.YELLOW))
        idle()

        assertEquals("Without the screen the banner waits for its own next update", "🚨 3 ACTIVE WEATHER ALERTS", title())
    }

    @Test
    fun theSourceIsNamedUnlessThereAreSeveral() {
        val source = { banner.findViewById<TextView>(R.id.tvAlertSource).text.toString() }
        showOnBanner(yellow, red)
        assertEquals("Source: Environment and Climate Change Canada (ECCC / CAP-CP Protocol)", source())

        showOnBanner(orange.copy(source = AlertSource.METEOALARM))
        assertEquals("Multiple alert sources", source())
    }

    @Test
    fun oneWarningOpensTheSameScreenWithTheTextThatTheBannerLeavesOut() {
        showOnBanner(red)
        val onBanner = banner.withDescendants().filterIsInstance<TextView>().map { it.text.toString() }
        assertFalse("The banner leaves out the description: $onBanner", onBanner.any { "About tornado" in it })

        val screen = tapBanner()

        assertEquals(listOf("TORNADO"), screen.events())
        assertTrue("${screen.texts()}", screen.texts().any { "Do tornado" in it && "About tornado" in it })
    }

    @Test
    fun aWarningWithEmptyInstructionsOrWithoutTimesShowsWhatItHas() {
        showOnBanner(red.copy(instruction = "", sent = null), yellow.copy(description = null, expires = null))

        val all = tapBanner().texts().joinToString("\n")

        assertTrue(all, "About tornado" in all && "Do frost" in all)
        assertEquals("Only the frost has instructions", 1, all.split("Instructions:").size - 1)
        assertEquals("Only the tornado has a description", 1, all.split("Description:").size - 1)
        assertTrue(all, "Expires: Wed, Dec 31 • 6:00 PM CST" in all)
        assertTrue(all, "Issued: Tue, Dec 30 • 9:30 AM • In effect until further notice" in all)
    }

    @Test
    fun aWarningWithNeitherASendTimeNorAnEndSaysThatItIsInEffect() {
        showOnBanner(red.copy(sent = null, expires = null))

        val lines = tapBanner().texts().flatMap { it.lines() }

        assertTrue("$lines", "In effect until further notice" in lines)
        assertFalse("$lines", lines.any { "Issued" in it || "Expires" in it })
    }

    @Test
    fun aTestAlertIsMarkedAsOne() {
        showOnBanner(red.copy(isTest = true), yellow)

        assertEquals(listOf("TEST — TORNADO", "FROST"), tapBanner().events())
    }

    @Test
    fun backClosesIt() {
        showOnBanner(yellow, red)
        checkClosing { banner.performClick() }
    }

    @Test
    fun aSecondTapDoesNotStackASecondScreen() {
        showOnBanner(yellow, red)
        tapBanner()
        banner.performClick()
        idle()

        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun itHasTheHeaderOfTheOtherScreens() {
        showOnBanner(yellow, red)

        val screen = tapBanner()

        assertHeaderColours(screen)
        assertShows(screen, "Active Weather Alerts")
        assertTrue("A heading for screen readers", screen.findViewById<TextView>(R.id.tvHeaderTitle).isAccessibilityHeading)
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        showOnBanner(yellow, red)
        val screen = tapBanner()

        assertShows(screen, "Alertes météo en vigueur", "Ignorer")
        assertTrue(screen.texts().any { "Consignes\u00a0:\nDo tornado" in it && "Description\u00a0:\nAbout tornado" in it })
        assertEquals("Ignorer\u00a0: tornado", screen.dismissButtons().first().contentDescription)
    }
}
