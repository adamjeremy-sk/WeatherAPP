// Tests the cache settings screen: its rows, what the switch and the duration rows save, its two sub-screens and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.widget.CompoundButton
import android.widget.RadioButton
import androidx.activity.ComponentDialog
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.allTexts
import com.weatherapp.libre.withDescendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CacheSettingsScreenTest : CacheScreensTestBase() {

    private fun openSettings() = open { showCacheSettingsScreen() }

    private fun Dialog.switch(): CompoundButton = findViewById(R.id.switchCacheEnabled)

    /** For each duration row, its title and whether it is marked. */
    private fun Dialog.durations(): List<Pair<String, Boolean>> = cards()
        .filter { card -> card.withDescendants().any { it is RadioButton } }
        .map { card -> card.allTexts().first { it.isNotEmpty() } to card.withDescendants().filterIsInstance<RadioButton>().single().isChecked }

    private val titles = listOf(
        "30 Minutes", "60 Minutes (1 Hour - Default)", "120 Minutes (2 Hours)", "240 Minutes (4 Hours)", "360 Minutes (6 Hours)"
    )

    private fun marked(title: String) = titles.map { it to (it == title) }

    @Test
    fun opensWithItsRowsTheSavedDurationMarkedAndTheThemeColours() {
        val dialog = openSettings()

        assertEquals(marked(titles[1]), dialog.durations())
        assertTrue(dialog.switch().isChecked)
        val texts = dialog.texts()
        for (text in listOf("Alert Log", "Cached Data", "Refreshes weather data if older than 30 minutes.", "Maximum cache TTL duration for offline resilience.")) {
            assertTrue("$text in $texts", text in texts)
        }
        val root = dialog.findViewById<android.view.View>(R.id.layoutCacheSettingsRoot)
        assertEquals(palette().backgroundLight, (root.background as ColorDrawable).color)
        assertEquals(palette().textPrimary, dialog.findViewById<android.widget.TextView>(R.id.tvTtlHeader).currentTextColor)
        assertEquals(palette().tempHigh, dialog.findViewById<android.widget.TextView>(R.id.tvRateLimitingHeader).currentTextColor)
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun theSwitchSavesTheSetting() {
        val dialog = openSettings()

        dialog.switch().isChecked = false
        assertFalse(LocationPreferences(activity).isCacheTtlEnabled())
        dialog.switch().isChecked = true
        assertTrue(LocationPreferences(activity).isCacheTtlEnabled())
    }

    @Test
    fun aSavedSwitchAndDurationAreShown() {
        preferences.saveCacheTtlEnabled(false)
        preferences.saveCacheTtlMinutes(240)

        val dialog = openSettings()

        assertFalse(dialog.switch().isChecked)
        assertEquals(marked(titles[3]), dialog.durations())
    }

    @Test
    fun aDurationRowSavesItAndReopensTheScreen() {
        val dialog = openSettings()

        dialog.click("120 Minutes (2 Hours)")

        assertEquals(120, LocationPreferences(activity).getCacheTtlMinutes())
        assertEquals("Cache TTL set to 120 Minutes (2 Hours)", ShadowToast.getTextOfLatestToast())
        assertFalse(dialog.isShowing)
        assertNotSame(dialog, latest())
        assertTrue(latest().isShowing)
        assertEquals(marked(titles[2]), latest().durations())
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun everyDurationRowSavesItsMinutes() {
        openSettings()
        for ((title, minutes) in titles.zip(listOf(30, 60, 120, 240, 360))) {
            latest().click(title)
            assertEquals(title, minutes, preferences.getCacheTtlMinutes())
        }
    }

    @Test
    fun theBackButtonAndTheBackKeyCloseTheScreen() {
        for (close in listOf<Dialog.() -> Unit>({ clickBackButton() }, { pressBackKey() })) {
            val dialog = openSettings()
            dialog.close()
            assertFalse(dialog.isShowing)
            assertEquals(0, manager.getMenuStackDepth())
        }
    }

    private fun checkSubScreen(card: String, title: String) {
        val dialog = openSettings() as ComponentDialog

        dialog.click(card)
        assertSame(dialog, latest())
        assertTrue(dialog.texts().let { title in it && "Cache Duration (TTL)" !in it })

        dialog.clickBackButton()
        assertTrue(dialog.isShowing)
        assertEquals(marked(titles[1]), dialog.durations())

        dialog.click(card)
        dialog.onBackPressedDispatcher.onBackPressed()
        idle()
        assertTrue(dialog.isShowing)
        assertEquals(marked(titles[1]), dialog.durations())

        dialog.onBackPressedDispatcher.onBackPressed()
        idle()
        assertFalse(dialog.isShowing)
        assertEquals(0, manager.getMenuStackDepth())
    }

    @Test
    fun theAlertLogCardShowsTheLogAndBackReturns() = checkSubScreen("Alert Log", "Newest First")

    @Test
    fun theCachedDataCardShowsTheInspectorAndBackReturns() = checkSubScreen("Cached Data", "Cached Data Inspector")

    private fun checkBackKeyOnSubScreen(card: String) {
        val dialog = openSettings()
        dialog.click(card)

        dialog.pressBackKey()

        assertTrue(dialog.isShowing)
        assertEquals(marked(titles[1]), dialog.durations())
        assertEquals(1, manager.getMenuStackDepth())

        dialog.pressBackKey()

        assertFalse(dialog.isShowing)
        assertEquals(0, manager.getMenuStackDepth())
    }

    @Test
    fun theBackKeyOnTheAlertLogReturnsToTheSettings() = checkBackKeyOnSubScreen("Alert Log")

    @Test
    fun theBackKeyOnTheCachedDataReturnsToTheSettings() = checkBackKeyOnSubScreen("Cached Data")

    @Test
    fun clearingTheCacheFromTheSubScreenClosesTheDialog() {
        val dialog = openSettings()
        dialog.click("Cached Data")

        dialog.click("Clear All Cache")

        assertFalse(dialog.isShowing)
        assertEquals("Cache cleared. Pull down to refresh.", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun aClosingActivityOpensNothing() {
        activity.finish()

        manager.showCacheSettingsScreen()
        idle()

        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        val dialog = openSettings()

        val texts = dialog.texts()
        for (text in listOf(
            "Journal des alertes", "Données en cache", "60 minutes (1 heure - Par défaut)",
            "Actualise les données météo si elles datent de plus de 30 minutes."
        )) assertTrue("$text in $texts", text in texts)
        dialog.click("30 minutes")
        assertEquals("TTL du cache défini sur 30 minutes", ShadowToast.getTextOfLatestToast())
    }
}
