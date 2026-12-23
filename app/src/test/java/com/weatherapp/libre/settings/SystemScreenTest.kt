// Tests the system screen: its cards, the screen each one opens, the default location choice and the texts.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.LinearLayout
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.google.android.material.card.MaterialCardView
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
class SystemScreenTest : MainScreenSettingsTestBase() {

    private fun openScreen() = open { showSystemSettingsScreen(main.weatherDisplayManager, main.locationDialogManager) }

    private val cards = listOf(
        R.id.cardBehaviour, R.id.cardDataCache, R.id.cardLocationTabs, R.id.cardOrganizeMenu,
        R.id.cardNotifications, R.id.cardWeatherModels, R.id.cardWidgets
    )

    @Test
    fun opensWithItsCardsAndColours() {
        val dialog = openScreen()

        assertShows(dialog, "System", "Behaviour", "Data Cache", "Location Tabs", "Menu Organization", "Notifications", "Weather Models", "Widgets")
        assertHeaderColours(dialog)
        for (id in cards) {
            val card = dialog.findViewById<MaterialCardView>(id)
            assertEquals(palette().surfaceCard, card.cardBackgroundColor.defaultColor)
            assertEquals(palette().dividerColor, card.strokeColorStateList!!.defaultColor)
        }
        assertEquals(palette().textPrimary, dialog.colorOf(R.id.tvWidgetsTitle))
        assertEquals(palette().textSecondary, dialog.colorOf(R.id.tvWidgetsDesc))
    }

    @Test
    fun everyCardOpensItsScreenOnTopAndBackReturns() {
        val opened = listOf(
            R.id.switchVolumeScroll, R.id.switchCacheEnabled, R.id.switchStickyTabs, R.id.rvMenuOrgItems,
            R.id.switchAlerts, R.id.switchAutoChina, R.id.sliderWidgetOpacity
        )
        val system = openScreen()
        for ((card, view) in cards.zip(opened)) {
            system.press(card)
            val top = latest()
            assertNotSame(system, top)
            assertTrue(top.findViewById<View>(view) != null)
            assertEquals(2, manager.getMenuStackDepth())
            top.pressBackKey()
            assertFalse(top.isShowing)
            assertTrue(system.isShowing)
        }
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showSystemSettingsScreen(main.weatherDisplayManager, main.locationDialogManager) }

    @Test
    fun aClosingActivityOpensNothing() = checkNothingOpensOnAClosingActivity {
        manager.showSystemSettingsScreen(main.weatherDisplayManager, main.locationDialogManager)
    }

    @Test
    fun theDefaultLocationChoiceSavesTheStartupPlace() {
        preferences.saveRecentLocation(LocationPreferences.DEFAULT_OTTAWA)

        val dialog = open { showDefaultLocationSettingsScreen(main.locationDialogManager) }
        dialog.click("Ottawa, Ontario, Canada")

        assertEquals(LocationPreferences.STARTUP_FIXED_DEFAULT, preferences.getStartupMode())
        assertEquals("Ottawa", preferences.getFixedDefaultLocation().name)
        assertEquals("Default startup location set to Ottawa", ShadowToast.getTextOfLatestToast())
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        assertShows(openScreen(), "Système", "Comportement", "Cache de données", "Onglets de lieu", "Modèles météo")
    }
}
