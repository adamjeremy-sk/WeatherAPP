// Tests the info screen: its cards in alphabetical order, the pages they open, the links sent to other apps and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.LinearLayout
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import android.content.Intent
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.UrlConfig
import com.weatherapp.libre.withDescendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InfoScreenTest : MainScreenSettingsTestBase() {

    private fun openScreen() = open { showInfoSettingsScreen() }

    private val titleIds = setOf(
        R.id.tvAboutTitle, R.id.tvLicensesTitle, R.id.tvLunarAlmanacTitle,
        R.id.tvPrivacyTitle, R.id.tvRoadmapTitle, R.id.tvUserManualTitle
    )

    private fun Dialog.titles(): List<String> =
        root().withDescendants().filter { it.id in titleIds }.map { (it as TextView).text.toString() }

    @Test
    fun opensWithItsCardsSortedAndItsColours() {
        val dialog = openScreen()

        assertEquals(
            listOf("About", "Licenses & Sources", "Lunar Almanac", "Privacy Policy", "Production Roadmap", "User Manual"),
            dialog.titles()
        )
        assertShows(dialog, "Info")
        assertHeaderColours(dialog)
        for (card in dialog.cards().drop(1)) {
            assertEquals(palette().surfaceCard, card.cardBackgroundColor.defaultColor)
            assertEquals(palette().dividerColor, card.strokeColorStateList!!.defaultColor)
        }
        assertEquals(palette().textPrimary, dialog.colorOf(R.id.tvAboutTitle))
        assertEquals(palette().textSecondary, dialog.colorOf(R.id.tvAboutDesc))
    }

    @Test
    fun everyCardOpensItsPage() {
        val pages = mapOf(
            R.id.cardAbout to main.getString(R.string.about_page_title, com.weatherapp.libre.BuildConfig.VERSION_NAME),
            R.id.cardLicenses to "Licenses & Sources",
            R.id.cardLunarAlmanac to "Lunar Almanac",
            R.id.cardPrivacy to "Privacy Policy",
            R.id.cardRoadmap to "Production Roadmap",
            R.id.cardUserManual to "User Manual"
        ).mapValues { (card, title) -> if (card == R.id.cardRoadmap) main.getString(R.string.title_roadmap) else title }
        val info = openScreen()
        for ((card, title) in pages) {
            info.findViewById<MaterialCardView>(card).performClick()
            idle()
            val page = latest()
            assertNotSame(info, page)
            assertEquals(title, page.texts().first { it.isNotEmpty() })
            page.pressBackKey()
            assertFalse(page.isShowing)
        }
    }

    @Test
    fun donateOpensTheDonationPage() {
        manager.showDonateSettingsScreen()

        val intent = shadowOf(main).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(UrlConfig.URL_KOFI, intent.dataString)
    }

    @Test
    fun donateSaysSoWhenNoBrowserOpens() {
        shadowOf(app).checkActivities(true)

        manager.showDonateSettingsScreen()

        assertEquals("Could not open browser", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun shareSendsTheStoreAndWebsiteLinks() {
        manager.shareProject()

        val chooser = shadowOf(main).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals("Share WeatherAPP Libre", chooser.getStringExtra(Intent.EXTRA_TITLE))
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("text/plain", send.type)
        assertEquals(
            main.getString(R.string.share_message_body, "https://play.google.com/store/apps/details?id=com.weatherapp.libre", "https://www.weatherapplibre.ca"),
            send.getStringExtra(Intent.EXTRA_TEXT)
        )
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showInfoSettingsScreen() }

    @Test
    fun aClosingActivityOpensNothing() = checkNothingOpensOnAClosingActivity {
        manager.showInfoSettingsScreen()
        manager.showAboutSettingsScreen()
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrenchAndSortedInFrench() {
        val dialog = openScreen()

        assertEquals(
            listOf("Almanach lunaire", "Feuille de route de production", "Licences et sources", "Manuel de l'utilisateur", "Politique de confidentialité", "À propos"),
            dialog.titles()
        )
        assertShows(dialog, "Infos")
    }
}
