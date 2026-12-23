// Tests the location tabs screen: its rows, the sticky switch, the tab count rows and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.LinearLayout
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import android.view.ViewGroup
import com.google.android.material.tabs.TabLayout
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
class LocationTabsScreenTest : MainScreenSettingsTestBase() {

    private fun openScreen() = open { showLocationTabsSettingsScreen() }

    private fun Dialog.rows() = rowsOf(findViewById(R.id.rgTabOptions))

    private val rows = listOf(
        listOf("1 Location Tab", "Displays a single location tab on the main page."),
        listOf("2 Location Tabs (Default)", "Pins two location tabs side-by-side."),
        listOf("3 Location Tabs", "Pins three location tabs for multi-city switching."),
        listOf("4 Location Tabs", "Pins four location tabs for multi-city monitoring.")
    )

    private fun tabsParent(): ViewGroup = main.binding.cardLocationTabs.parent as ViewGroup

    @Test
    fun opensWithItsRowsAndColours() {
        val dialog = openScreen()

        assertEquals(listOf(rows[0] to false, rows[1] to true, rows[2] to false, rows[3] to false), dialog.rows())
        assertTrue(dialog.check(R.id.switchStickyTabs).isChecked)
        assertShows(dialog, "Location Tabs", "Sticky Location Tabs (Default)")
        assertHeaderColours(dialog)
        assertEquals(palette().textPrimary, dialog.colorOf(R.id.tvStickyTitle))
        assertEquals(palette().textSecondary, dialog.colorOf(R.id.tvStickyDesc))
        assertEquals(palette().textPrimary, dialog.colorOf(R.id.tvTabsCountHeader))
    }

    @Test
    fun theSwitchSavesMovesTheTabsAndSaysSo() {
        val dialog = openScreen()

        dialog.check(R.id.switchStickyTabs).isChecked = false
        assertFalse(preferences.isLocationTabsSticky())
        assertEquals(main.binding.layoutScrollableTabsContainer, tabsParent())
        assertTrue(ShadowToast.showedToast("Location tabs set to scroll with page"))

        dialog.check(R.id.switchStickyTabs).isChecked = true
        assertTrue(preferences.isLocationTabsSticky())
        assertEquals(main.binding.layoutStickyTabsContainer, tabsParent())
        assertTrue(ShadowToast.showedToast("Location tabs pinned as sticky"))
    }

    @Test
    fun aCountRowSavesRebuildsTheTabsSyncsAndReopens() {
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
        val dialog = openScreen()
        val before = immediateSyncs()

        dialog.click("3 Location Tabs")

        assertEquals(3, preferences.getTabCount())
        assertEquals(3, main.findViewById<TabLayout>(R.id.tabLayoutLocations).tabCount)
        assertEquals(before + 1, immediateSyncs())
        assertTrue(ShadowToast.showedToast("Tab count updated to 3"))
        assertFalse(dialog.isShowing)
        assertNotSame(dialog, latest())
        assertTrue(latest().isShowing)
        assertEquals(listOf(false, false, true, false), latest().rows().map { it.second })
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun withoutConsentACountRowStartsNoSync() {
        openScreen().click("1 Location Tab")

        assertEquals(1, preferences.getTabCount())
        assertEquals(0, immediateSyncs())
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showLocationTabsSettingsScreen() }

    @Test
    fun aClosingActivityOpensNothing() = checkNothingOpensOnAClosingActivity { manager.showLocationTabsSettingsScreen() }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        val dialog = openScreen()

        assertShows(dialog, "Onglets de lieu", "Onglets de lieu fixes (par défaut)", "1 onglet de lieu", "2 onglets de lieu (par défaut)")
        dialog.check(R.id.switchStickyTabs).isChecked = false
        assertTrue(ShadowToast.showedToast("Onglets de lieu définis pour défiler avec la page"))
        dialog.click("1 onglet de lieu")
        assertTrue(ShadowToast.showedToast("Nombre d'onglets mis à jour à 1"))
    }
}
