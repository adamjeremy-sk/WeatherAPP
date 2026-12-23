// Tests the menu organization screen: the 7-day placement, the separators, the menu rows, the reset and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.LinearLayout
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.MenuOrganizationAdapter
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
class MenuOrganizationScreenTest : MainScreenSettingsTestBase() {

    private fun openScreen() = open { showMenuOrganizationScreen() }

    private fun Dialog.list(): RecyclerView = findViewById(R.id.rvMenuOrgItems)

    private fun Dialog.row(key: String): View {
        val adapter = list().adapter as MenuOrganizationAdapter
        return list().findViewHolderForAdapterPosition(adapter.getItemList().indexOf(key))!!.itemView
    }

    private fun Dialog.separators() = textOf(R.id.tvSeparatorCount) to preferences.getMenuOrder().count { it == "SEPARATOR" }

    private fun current() = main.astronomyManager.activeInlineSubTab

    private fun show(subTab: InlineSubTab) {
        main.astronomyManager.switchInlineSubTab(subTab, main.weatherDisplayManager.currentLocation, null)
        idle()
    }

    private fun forecastHeader() = main.findViewById<View>(R.id.tvForecastHeaderTitle).visibility

    @Test
    fun opensWithItsRowsAndColours() {
        val dialog = openScreen()

        assertFalse(dialog.check(R.id.switchSevenDayPlacement).isChecked)
        assertEquals("2" to 2, dialog.separators())
        assertEquals(preferences.getMenuOrder(), (dialog.list().adapter as MenuOrganizationAdapter).getItemList())
        assertEquals(preferences.getMenuOrder().size, dialog.list().childCount)
        assertShows(dialog, "Menu Organization", "Reset to Default", "Separator")
        assertHeaderColours(dialog)
        for (id in listOf(R.id.tvSevenDayPlacementTitle, R.id.tvNumSeparatorsTitle, R.id.tvSeparatorCount)) {
            assertEquals(palette().textPrimary, dialog.colorOf(id))
        }
        assertEquals(palette().textSecondary, dialog.colorOf(R.id.tvSevenDayPlacementDesc))
    }

    @Test
    fun theSevenDaySwitchSavesAndMovesTheForecast() {
        val dialog = openScreen()

        dialog.check(R.id.switchSevenDayPlacement).isChecked = true
        idle()
        assertTrue(preferences.getSevenDayAsMenuItem())
        assertEquals(true, preferences.getMenuEnabledFlags()[InlineSubTab.SEVEN_DAY])
        assertEquals("Displayed as a dedicated page in the dropdown menu.", dialog.textOf(R.id.tvSevenDayPlacementDesc))
        assertEquals(View.GONE, forecastHeader())

        show(InlineSubTab.SEVEN_DAY)
        dialog.check(R.id.switchSevenDayPlacement).isChecked = false
        idle()
        assertFalse(preferences.getSevenDayAsMenuItem())
        assertEquals(false, preferences.getMenuEnabledFlags()[InlineSubTab.SEVEN_DAY])
        assertEquals(InlineSubTab.CURRENT, current())
        assertEquals(View.VISIBLE, forecastHeader())
    }

    @Test
    fun theStepperAddsAndRemovesSeparatorsUpToSix() {
        val dialog = openScreen()

        repeat(7) { dialog.press(R.id.btnPlusSeparators) }
        assertEquals("6" to 6, dialog.separators())
        assertEquals(preferences.getMenuOrder(), (dialog.list().adapter as MenuOrganizationAdapter).getItemList())

        repeat(7) { dialog.press(R.id.btnMinusSeparators) }
        assertEquals("0" to 0, dialog.separators())
    }

    @Test
    fun turningOffTheShownPageSavesAndGoesBackToTheDefault() {
        show(InlineSubTab.SOLUNAR)
        val dialog = openScreen()

        dialog.row("SOLUNAR").findViewById<View>(R.id.cardOrgRow).performClick()
        idle()

        assertEquals(false, preferences.getMenuEnabledFlags()[InlineSubTab.SOLUNAR])
        assertEquals(InlineSubTab.CURRENT, current())
    }

    @Test
    fun aLongPressSavesTheDefaultPage() {
        val dialog = openScreen()

        dialog.row("DARK_SKY").findViewById<View>(R.id.cardOrgRow).performLongClick()
        idle()

        assertEquals(InlineSubTab.DARK_SKY, preferences.getDefaultLaunchSubTab())
    }

    @Test
    fun movingARowSavesTheOrder() {
        val dialog = openScreen()
        val before = preferences.getMenuOrder()

        (dialog.list().adapter as MenuOrganizationAdapter).moveItem(0, 1)

        assertEquals(listOf(before[1], before[0]) + before.drop(2), preferences.getMenuOrder())
    }

    @Test
    fun resetSavesTheDefaultsAndReopens() {
        preferences.saveSevenDayAsMenuItem(true)
        preferences.saveDefaultLaunchSubTab(InlineSubTab.DARK_SKY)
        preferences.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { it != InlineSubTab.SOLUNAR })
        preferences.saveMenuOrder(LocationPreferences.DEFAULT_MENU_ORDER.reversed())
        show(InlineSubTab.SEVEN_DAY)
        val dialog = openScreen()

        dialog.press(R.id.btnResetDefaults)

        assertEquals(LocationPreferences.DEFAULT_MENU_ORDER, preferences.getMenuOrder())
        assertEquals(InlineSubTab.entries.associateWith { true }, preferences.getMenuEnabledFlags())
        assertEquals(InlineSubTab.CURRENT, preferences.getDefaultLaunchSubTab())
        assertFalse(preferences.getSevenDayAsMenuItem())
        assertEquals(InlineSubTab.CURRENT, current())
        assertEquals(View.VISIBLE, forecastHeader())
        assertEquals("Reset to default settings", ShadowToast.getTextOfLatestToast())
        assertFalse(dialog.isShowing)
        assertNotSame(dialog, latest())
        assertTrue(latest().isShowing)
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showMenuOrganizationScreen() }

    @Test
    fun aClosingActivityOpensNothing() = checkNothingOpensOnAClosingActivity { manager.showMenuOrganizationScreen() }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        val dialog = openScreen()

        assertShows(dialog, "Organisation du menu", "Réinitialiser par défaut", "Séparateur")
        dialog.press(R.id.btnResetDefaults)
        assertEquals("Réinitialisé aux paramètres par défaut", ShadowToast.getTextOfLatestToast())
    }
}
