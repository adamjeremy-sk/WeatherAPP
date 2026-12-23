// Tests the widget theme picker: its two sorted lists, the marked theme, what a row saves and calls, and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.WidgetPreferences
import com.weatherapp.libre.allTexts
import com.weatherapp.libre.withDescendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetThemePickerScreenTest : CacheScreensTestBase() {

    private val widgetPrefs get() = WidgetPreferences(activity)

    /** The saved custom theme at each time the screen reported a choice. */
    private val chosen = mutableListOf<Int>()

    private fun openPicker() = open { showWidgetCustomThemePickerScreen(widgetPrefs) { chosen.add(widgetPrefs.getWidgetCustomThemeMode()) } }

    private fun Dialog.rows(listId: Int): List<MaterialCardView> {
        val list = findViewById<LinearLayout>(listId)
        return (0 until list.childCount).map { list.getChildAt(it) as MaterialCardView }
    }

    private fun Dialog.allRows() = rows(R.id.layoutLightThemes) + rows(R.id.layoutDarkThemes)

    private fun MaterialCardView.title() = allTexts().first { it.isNotEmpty() }

    private fun MaterialCardView.radio() = withDescendants().filterIsInstance<RadioButton>().single()

    private fun Dialog.marked(): List<String> = allRows().filter { it.radio().isChecked }.map { it.title() }

    @Test
    fun opensWithBothListsSortedByNameNothingMarkedAndTheThemeColours() {
        val dialog = openPicker()

        assertEquals(
            listOf("Crema", "Frost", "Frutiger Aero", "Light", "Orange Grove", "Terracotta"),
            dialog.rows(R.id.layoutLightThemes).map { it.title() }
        )
        assertEquals(
            listOf("Aurora", "Charcoal", "Cobalt", "Dark", "Hardy Heron", "Jade"),
            dialog.rows(R.id.layoutDarkThemes).map { it.title() }
        )
        val texts = dialog.texts()
        for (text in listOf("Select Theme", "Light Themes", "Dark Themes", "Modern bluish dark slate background for nighttime comfort")) {
            assertTrue("$text in $texts", text in texts)
        }
        assertEquals(emptyList<String>(), dialog.marked())
        val palette = palette()
        val header = dialog.findViewById<MaterialCardView>(R.id.cardHeader)
        assertEquals(palette.backgroundLight, ((header.parent as View).background as ColorDrawable).color)
        assertEquals(palette.surfaceCard, header.cardBackgroundColor.defaultColor)
        assertEquals(palette.textPrimary, dialog.findViewById<TextView>(R.id.tvDarkThemesHeader).currentTextColor)
        for (row in dialog.allRows()) {
            assertEquals(palette.surfaceCard, row.cardBackgroundColor.defaultColor)
            assertEquals(palette.dividerColor, row.strokeColor)
        }
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun theSavedThemeIsMarked() {
        widgetPrefs.saveWidgetCustomThemeMode(LocationPreferences.THEME_JADE)

        assertEquals(listOf("Jade"), openPicker().marked())
    }

    @Test
    fun aRowSavesItsThemeReportsItAndClosesTheScreen() {
        val dialog = openPicker()

        dialog.click("Cobalt")

        assertEquals(LocationPreferences.THEME_COBALT, widgetPrefs.getWidgetCustomThemeMode())
        assertEquals(listOf(LocationPreferences.THEME_COBALT), chosen)
        assertEquals(listOf("Cobalt"), dialog.marked())
        assertFalse(dialog.isShowing)
        assertEquals(0, manager.getMenuStackDepth())
    }

    @Test
    fun everyRowSavesItsOwnTheme() {
        val modes = mapOf(
            "Light" to LocationPreferences.THEME_LIGHT, "Crema" to LocationPreferences.THEME_CREMA,
            "Frost" to LocationPreferences.THEME_FROST, "Frutiger Aero" to LocationPreferences.THEME_FRUTIGER_AERO,
            "Orange Grove" to LocationPreferences.THEME_ORANGE_GROVE, "Terracotta" to LocationPreferences.THEME_TERRACOTTA,
            "Dark" to LocationPreferences.THEME_DARK, "Aurora" to LocationPreferences.THEME_AURORA,
            "Charcoal" to LocationPreferences.THEME_CHARCOAL, "Cobalt" to LocationPreferences.THEME_COBALT,
            "Hardy Heron" to LocationPreferences.THEME_HARDY_HERON, "Jade" to LocationPreferences.THEME_JADE
        )
        for ((title, mode) in modes) {
            openPicker().click(title)
            assertEquals(title, mode, widgetPrefs.getWidgetCustomThemeMode())
        }
    }

    @Test
    fun theBackButtonAndTheBackKeyCloseTheScreenWithoutChoosing() {
        for (close in listOf<Dialog.() -> Unit>({ clickBackButton() }, { pressBackKey() })) {
            val dialog = openPicker()
            dialog.close()
            assertFalse(dialog.isShowing)
            assertEquals(0, manager.getMenuStackDepth())
        }
        assertEquals(emptyList<Int>(), chosen)
        assertEquals(WidgetPreferences.WIDGET_THEME_UNSET, widgetPrefs.getWidgetCustomThemeMode())
    }

    @Test
    fun aClosingActivityOpensNothing() {
        activity.finish()

        manager.showWidgetCustomThemePickerScreen(widgetPrefs) { }
        idle()

        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrenchAndTheListsSortedByTheFrenchNames() {
        val dialog = openPicker()

        assertEquals(
            listOf("Clair", "Crème", "Frutiger Aero", "Givre", "Orangeraie", "Terre cuite"),
            dialog.rows(R.id.layoutLightThemes).map { it.title() }
        )
        val texts = dialog.texts()
        for (text in listOf("Sélectionner le thème", "Thèmes clairs", "Thèmes sombres", "Sombre", "Anthracite")) {
            assertTrue("$text in $texts", text in texts)
        }
    }
}
