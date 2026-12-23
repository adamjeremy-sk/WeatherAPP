// Tests the models screen: both lists of models, the China switch, the reload of the weather and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.view.View
import android.widget.LinearLayout
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.ForecastModel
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
class ModelsScreenTest : MainScreenSettingsTestBase() {

    private fun openScreen() = open { showModelsSettingsScreen(main.weatherDisplayManager) }

    private fun Dialog.western() = rowsOf(findViewById(R.id.rgWesternModels))

    private fun Dialog.chinese() = rowsOf(findViewById(R.id.rgChineseModels))

    private fun expected(western: Boolean, marked: ForecastModel) = ForecastModel.entries.filter { it.isWestern == western }
        .map { listOf(it.getDisplayName(main), it.getDescription(main)) to (it == marked) }

    /** A reload writes the source of the model it loads under the forecast. */
    private fun assertReloads(model: ForecastModel, action: () -> Unit) {
        main.binding.tvAttribution.text = ""
        action()
        idle()
        assertEquals(model.getSourceAttribution(main), main.binding.tvAttribution.text.toString())
    }

    @Test
    fun opensWithBothListsAndItsColours() {
        val dialog = openScreen()

        assertEquals(expected(true, ForecastModel.GEM), dialog.western())
        assertEquals(expected(false, ForecastModel.GEM), dialog.chinese())
        assertEquals(preferences.isAutoCmaChinaEnabled(), dialog.check(R.id.switchAutoChina).isChecked)
        assertShows(dialog, "Models")
        assertHeaderColours(dialog)
        for (id in listOf(R.id.tvWesternHeader, R.id.tvChineseHeader, R.id.tvAutoChinaHeader, R.id.tvAutoChinaTitle)) {
            assertEquals(palette().textPrimary, dialog.colorOf(id))
        }
        assertEquals(palette().textSecondary, dialog.colorOf(R.id.tvAutoChinaDesc))
    }

    @Test
    fun everyModelRowSavesItReloadsAndReopens() {
        openScreen()
        for (model in ForecastModel.entries.reversed()) {
            val dialog = latest()
            assertReloads(model) { dialog.click(model.getDisplayName(main)) }

            assertEquals(model, preferences.getSavedForecastModel())
            assertTrue(ShadowToast.showedToast("Model set to ${model.getDisplayName(main)}"))
            assertFalse(dialog.isShowing)
            assertNotSame(dialog, latest())
            assertTrue(latest().isShowing)
            assertEquals(expected(true, model), latest().western())
            assertEquals(expected(false, model), latest().chinese())
            assertEquals(1, manager.getMenuStackDepth())
        }
    }

    @Test
    fun theChinaSwitchSavesAndReloads() {
        val dialog = openScreen()
        val switch = dialog.check(R.id.switchAutoChina)
        val before = switch.isChecked

        assertReloads(ForecastModel.GEM) { switch.isChecked = !before }
        assertEquals(!before, preferences.isAutoCmaChinaEnabled())
        assertReloads(ForecastModel.GEM) { switch.isChecked = before }
        assertEquals(before, preferences.isAutoCmaChinaEnabled())
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showModelsSettingsScreen(main.weatherDisplayManager) }

    @Test
    fun aClosingActivityOpensNothing() =
        checkNothingOpensOnAClosingActivity { manager.showModelsSettingsScreen(main.weatherDisplayManager) }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        val dialog = openScreen()

        assertShows(dialog, "Modèles", ForecastModel.GEM.getDescription(main))
        dialog.click(ForecastModel.GEM.getDisplayName(main))
        assertTrue(ShadowToast.showedToast("Modèle défini sur ${ForecastModel.GEM.getDisplayName(main)}"))
    }
}
