// Tests what MeteoAlarm asks for under its warnings on the details screen: its disclaimer, the link to its website and the time of issue (N-81).
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.Intent
import android.text.Spanned
import android.text.style.URLSpan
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.util.TimeZone

/** That it is whole in every language and with the largest letters is in `NoCutTextTest`, which has a European warning too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoAlarmNoteTest : MainScreenSettingsTestBase() {

    private val edmonton = LocationPreferences.DEFAULT_EDMONTON
    private lateinit var savedZone: TimeZone
    private val banner: View get() = main.findViewById(R.id.layoutAlertBanner)

    @Before
    fun optIn() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
    }

    @After
    fun restoreZone() = TimeZone.setDefault(savedZone)

    private fun alert(source: AlertSource, expires: String? = "2098-12-31T18:00:00-06:00") = UnifiedAlert(
        id = "storm-$source", source = source, locationLat = edmonton.latitude, locationLon = edmonton.longitude, severity = AlertSeverity.ORANGE,
        eventNative = "storm", headline = "Storm", description = "About it", instruction = "Do it", onset = null,
        expires = expires, areaDesc = "Var", sent = "2098-12-30T09:30:00-06:00"
    )

    private fun detailsOf(vararg alerts: UnifiedAlert): Dialog {
        GlobalAlertCache.writeAlertsForLocation(app, edmonton, alerts.toList())
        main.alertBannerManager.updateAlertBanner(edmonton)
        idle()
        banner.performClick()
        idle()
        return latest()
    }

    private fun Dialog.disclaimer(): TextView =
        root().withDescendants().filterIsInstance<TextView>().single { it.text.toString() == DISCLAIMER }

    @Test
    fun underAEuropeanWarningStandsTheDisclaimerToTheLetter() {
        val texts = detailsOf(alert(AlertSource.METEOALARM)).texts()

        assertEquals(listOf("Source: MeteoAlarm (EU)", "Note from MeteoAlarm", DISCLAIMER), texts.takeLast(3))
    }

    @Test
    @Config(qualifiers = "+fr")
    fun inFrenchOnlyTheLineAboveItIsTranslated() {
        val texts = detailsOf(alert(AlertSource.METEOALARM)).texts()

        assertEquals(listOf("Note de MeteoAlarm", DISCLAIMER), texts.takeLast(2))
    }

    @Test
    fun theServiceThatIssuedItIsNamedUnderTheSource() {
        val texts = detailsOf(alert(AlertSource.METEOALARM).copy(senderName = "METEO-FRANCE")).texts()

        assertTrue("$texts", "Source: MeteoAlarm (EU)\nIssued by: METEO-FRANCE" in texts)
        val onBanner = banner.withDescendants().filterIsInstance<TextView>().map { it.text.toString() }
        assertFalse("The banner is as before: $onBanner", onBanner.any { "METEO-FRANCE" in it })
    }

    @Test
    @Config(qualifiers = "+fr")
    fun inFrenchItIsNamedInFrench() {
        val texts = detailsOf(alert(AlertSource.METEOALARM).copy(senderName = "METEO-FRANCE")).texts()

        assertTrue("$texts", "Source\u00a0: MeteoAlarm (UE)\nÉmis par\u00a0: METEO-FRANCE" in texts)
    }

    @Test
    fun canadianAndAmericanWarningsHaveNoneOfIt() {
        for (source in listOf(AlertSource.ECCC, AlertSource.NWS)) {
            val screen = detailsOf(alert(source))
            assertFalse("$source: ${screen.texts()}", screen.texts().any { "MeteoAlarm" in it || "meteoalarm" in it })
            screen.dismiss()
            idle()
            GlobalAlertCache.clearAll(app)
        }
    }

    @Test
    fun besideACanadianWarningOnlyTheEuropeanOneHasIt() {
        val screen = detailsOf(alert(AlertSource.ECCC), alert(AlertSource.METEOALARM), alert(AlertSource.NWS))

        val card = generateSequence<Any>(screen.disclaimer()) { (it as View).parent }.filterIsInstance<MaterialCardView>().first()
        assertEquals("Source: MeteoAlarm (EU)", card.findViewById<TextView>(R.id.tvAlertSource).text.toString())
    }

    @Test
    fun theBannerIsAsBefore() {
        detailsOf(alert(AlertSource.METEOALARM))

        val texts = banner.withDescendants().filterIsInstance<TextView>().map { it.text.toString() }
        assertFalse("$texts", DISCLAIMER in texts || "Note from MeteoAlarm" in texts)
    }

    @Test
    fun theAddressLooksLikeALinkAndOpensInTheBrowser() {
        val disclaimer = detailsOf(alert(AlertSource.METEOALARM)).disclaimer()
        val text = disclaimer.text as Spanned
        val links = text.getSpans(0, text.length, URLSpan::class.java)
        val shown = links.map { text.subSequence(text.getSpanStart(it), text.getSpanEnd(it)).toString() }
        assertEquals(listOf("www.meteoalarm.org", "www.meteoalarm.org"), shown)
        assertEquals(setOf("https://www.meteoalarm.org/"), links.map { it.url }.toSet())

        disclaimer.performClick()

        val intent = shadowOf(main).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://www.meteoalarm.org/", intent.dataString)
    }

    @Test
    fun withoutABrowserTheToastSaysSo() {
        val disclaimer = detailsOf(alert(AlertSource.METEOALARM)).disclaimer()
        shadowOf(app).checkActivities(true)

        disclaimer.performClick()

        assertEquals("Could not open browser", ShadowToast.getTextOfLatestToast())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w600dp-h1400dp-xhdpi")
    fun thePlaceToTouchIsLargeEnoughOnAWideScreenToo() {
        val disclaimer = detailsOf(alert(AlertSource.METEOALARM)).disclaimer()

        val least = 48 * main.resources.displayMetrics.density
        assertTrue("${disclaimer.width} x ${disclaimer.height}, at least $least", disclaimer.isClickable && disclaimer.height >= least && disclaimer.width >= least)
    }

    @Test
    fun theTimeOfIssueIsShownWhenTheEndCannotBeRead() {
        val texts = detailsOf(alert(AlertSource.METEOALARM, expires = "soon")).texts()

        assertTrue("$texts", "Area: Var\nIssued: Tue, Dec 30 • 9:30 AM" in texts)
    }

    @Test
    fun aCanadianWarningWithSuchAnEndIsAsBefore() {
        val texts = detailsOf(alert(AlertSource.ECCC, expires = "soon")).texts()

        assertTrue("$texts", "Area: Var" in texts)
    }

    private companion object {
        /** Word for word from section 5 of MeteoAlarm's terms (last updated 15/03/2024). */
        const val DISCLAIMER = "Time delays between this website and the www.meteoalarm.org website are possible. For the most up-to-date awareness " +
            "information as published by the participating National Meteorological and Hydrological Services, please refer to www.meteoalarm.org."
    }
}
