// Tests the behaviour screen: the volume key cycling, its speed, the units and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.LinearLayout
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import android.view.KeyEvent
import android.widget.SeekBar
import com.weatherapp.libre.ForecastModel
import com.weatherapp.libre.UnitSystem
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
class BehaviourScreenTest : MainScreenSettingsTestBase() {

    private fun openScreen() = open { showBehaviourSettingsScreen() }

    private fun Dialog.speed(): SeekBar = findViewById(R.id.seekBarVolumeSpeed)

    private fun Dialog.speedRows(): Int = findViewById<View>(R.id.layoutVolumeSpeedContainer).visibility

    private fun label(index: Int) = "Cycling Speed: ${preferences.getVolumeScrollSpeedLabel(main, index)}"

    @Test
    fun opensWithItsRowsTheSavedValuesAndColours() {
        preferences.saveVolumeScrollEnabled(true)
        preferences.saveVolumeScrollSpeedIndex(5)
        preferences.saveUnitSystem(UnitSystem.US_CUSTOMARY)

        val dialog = openScreen()

        assertTrue(dialog.check(R.id.switchVolumeScroll).isChecked)
        assertEquals(View.VISIBLE, dialog.speedRows())
        assertEquals(6, dialog.speed().max)
        assertEquals(4, dialog.speed().progress)
        assertEquals(label(5), dialog.textOf(R.id.tvVolumeSpeedLabel))
        assertEquals("US (°F, mph, mi)", dialog.textOf(R.id.btnUnitsChoice))
        assertEquals("US Customary (°F, mph, miles)", dialog.textOf(R.id.tvUnitsDesc))
        assertShows(dialog, "Behaviour", "Units")
        assertHeaderColours(dialog)
        for (id in listOf(R.id.tvVolumeScrollTitle, R.id.tvVolumeSpeedLabel, R.id.tvUnitsTitle)) {
            assertEquals(palette().textPrimary, dialog.colorOf(id))
        }
        assertEquals(palette().textSecondary, dialog.colorOf(R.id.tvVolumeScrollDesc))
    }

    @Test
    fun theSwitchSavesAndShowsOrHidesTheSpeed() {
        preferences.saveVolumeScrollEnabled(false)
        val dialog = openScreen()
        assertEquals(View.GONE, dialog.speedRows())

        dialog.check(R.id.switchVolumeScroll).isChecked = true
        assertTrue(preferences.isVolumeScrollEnabled())
        assertEquals(View.VISIBLE, dialog.speedRows())

        dialog.check(R.id.switchVolumeScroll).isChecked = false
        assertFalse(preferences.isVolumeScrollEnabled())
        assertEquals(View.GONE, dialog.speedRows())
    }

    @Test
    fun onlyTheUsersMoveOfTheSliderIsSaved() {
        preferences.saveVolumeScrollSpeedIndex(2)
        val dialog = openScreen()

        dialog.speed().progress = 5
        assertEquals(label(6), dialog.textOf(R.id.tvVolumeSpeedLabel))
        assertEquals(2, preferences.getVolumeScrollSpeedIndex())

        dialog.speed().onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(7, preferences.getVolumeScrollSpeedIndex())
        assertEquals(label(7), dialog.textOf(R.id.tvVolumeSpeedLabel))
    }

    @Test
    fun theUnitsButtonSwitchesClearsTheCacheAndReloads() {
        val dialog = openScreen()
        preferences.savePersistentCache("old", "{}", System.currentTimeMillis())
        main.binding.tvAttribution.text = ""

        dialog.press(R.id.btnUnitsChoice)

        assertEquals(UnitSystem.US_CUSTOMARY, preferences.getUnitSystem())
        assertEquals("US (°F, mph, mi)", dialog.textOf(R.id.btnUnitsChoice))
        assertEquals("US Customary (°F, mph, miles)", dialog.textOf(R.id.tvUnitsDesc))
        assertNull(preferences.getPersistentCacheJson("old"))
        assertEquals(ForecastModel.GEM.getSourceAttribution(main), main.binding.tvAttribution.text.toString())
        assertTrue(ShadowToast.showedToast("Units updated"))

        dialog.press(R.id.btnUnitsChoice)
        assertEquals(UnitSystem.METRIC, preferences.getUnitSystem())
        assertEquals("Metric (°C, km/h, km)", dialog.textOf(R.id.btnUnitsChoice))
        assertEquals("Metric (°C, km/h, km)", dialog.textOf(R.id.tvUnitsDesc))
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showBehaviourSettingsScreen() }

    @Test
    fun aClosingActivityOpensNothing() = checkNothingOpensOnAClosingActivity { manager.showBehaviourSettingsScreen() }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        val dialog = openScreen()

        assertShows(dialog, "Comportement", "Unités", "Métrique (°C, km/h, km)")
        assertTrue(dialog.textOf(R.id.tvVolumeSpeedLabel).startsWith("Vitesse de défilement : "))
        dialog.press(R.id.btnUnitsChoice)
        assertEquals("Unités américaines (°F, mph, miles)", dialog.textOf(R.id.tvUnitsDesc))
        assertTrue(ShadowToast.showedToast("Unités mises à jour"))
    }
}
