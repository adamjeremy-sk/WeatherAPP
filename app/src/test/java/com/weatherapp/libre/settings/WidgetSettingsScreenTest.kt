// Tests the widget settings screen: its rows and preview, what each control saves, redraws and syncs, and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.TextView
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.card.MaterialCardView
import com.google.android.material.slider.Slider
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.WeatherWidgetProvider2x1
import com.weatherapp.libre.WidgetPreferences
import com.weatherapp.libre.WidgetSyncWorker
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetSettingsScreenTest : CacheScreensTestBase() {

    private lateinit var widgetPrefs: WidgetPreferences
    private var widgetId = 0
    private val light = BoutiqueThemeEngine.LIGHT_PALETTE
    private val dark = BoutiqueThemeEngine.DARK_PALETTE

    @Before
    fun placeAWidget() {
        // This executor never runs a sync, so no test touches the network.
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setExecutor { }.build())
        widgetPrefs = WidgetPreferences(activity)
        val appWidgets = shadowOf(AppWidgetManager.getInstance(app))
        widgetId = appWidgets.createWidget(WeatherWidgetProvider2x1::class.java, R.layout.widget_layout_2x1)
        appWidgets.addBoundWidget(widgetId, AppWidgetProviderInfo().also {
            it.provider = ComponentName(app, WeatherWidgetProvider2x1::class.java)
            it.initialLayout = R.layout.widget_layout_2x1
        })
    }

    private fun openScreen() = open { showWidgetsSettingsScreen() }

    private fun Dialog.radios(): List<Boolean> = listOf(
        R.id.radioWidgetThemeSystem, R.id.radioWidgetThemeFollow, R.id.radioWidgetThemeCustom
    ).map { findViewById<RadioButton>(it).isChecked }

    private fun Dialog.text(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun Dialog.textColor(id: Int): Int = findViewById<TextView>(id).currentTextColor

    private fun Dialog.card(id: Int): MaterialCardView = findViewById(id)

    private fun Dialog.clickCard(id: Int) {
        card(id).performClick()
        idle()
    }

    private fun Dialog.slider(): Slider = findViewById(R.id.sliderWidgetOpacity)

    private fun Dialog.previewColor(): Int = findViewById<View>(R.id.layoutOpacityPreview).backgroundTintList!!.defaultColor

    private fun translucent(color: Int, percent: Int) = (color and 0x00FFFFFF) or ((percent * 255 / 100) shl 24)

    private fun immediateSyncIds() = WorkManager.getInstance(app)
        .getWorkInfosForUniqueWork("widget_immediate_sync").get().map { it.id }.toSet()

    private fun widgetView(): View? = shadowOf(AppWidgetManager.getInstance(app)).getViewFor(widgetId) as View?

    /** The redraw runs on a background thread, so wait for the widget to take the colour and opacity. */
    private fun assertWidgetRedrawn(textColor: Int, opacityPercent: Int) {
        val expected = textColor to opacityPercent * 255 / 100
        fun shown() = widgetView()?.findViewById<TextView>(R.id.tv_widget_temp)?.currentTextColor to
            widgetView()?.findViewById<ImageView>(R.id.iv_widget_bg)?.imageAlpha
        val deadline = System.currentTimeMillis() + 10_000
        while (shown() != expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            idle()
        }
        assertEquals(expected, shown())
    }

    private fun assertRedrawnAndSynced(textColor: Int, opacityPercent: Int, action: () -> Unit) {
        val before = immediateSyncIds()
        action()
        idle()
        val after = immediateSyncIds()
        assertEquals(1, after.size)
        assertNotEquals(before, after)
        assertWidgetRedrawn(textColor, opacityPercent)
    }

    private fun paletteOf(mode: Int) = BoutiqueThemeEngine.getThemePalette(mode)

    @Test
    fun opensWithItsRowsTheDefaultsAndTheThemeColours() {
        val dialog = openScreen()

        assertEquals(listOf(true, false, false), dialog.radios())
        val texts = dialog.texts()
        for (text in listOf(
            "Widget Settings", "Widget Theme", "System Theme", "Follow App Theme", "Custom Theme", "Theme not set",
            "Matches your device's system light or dark appearance.", "Widget Opacity", "70%"
        )) assertTrue("$text in $texts", text in texts)
        assertEquals(70f, dialog.slider().value)
        val palette = palette()
        val root = dialog.card(R.id.cardHeader).parent as View
        assertEquals(palette.backgroundLight, (root.background as ColorDrawable).color)
        assertEquals(palette.surfaceCard, dialog.card(R.id.cardHeader).cardBackgroundColor.defaultColor)
        for (id in listOf(R.id.cardWidgetThemeSystem, R.id.cardWidgetThemeFollow, R.id.cardWidgetThemeCustom)) {
            assertEquals(palette.surfaceCard, dialog.card(id).cardBackgroundColor.defaultColor)
            assertEquals(palette.dividerColor, dialog.card(id).strokeColor)
        }
        assertEquals(palette.textPrimary, dialog.textColor(R.id.tvWidgetThemeTitle))
        assertEquals(palette.textSecondary, dialog.textColor(R.id.tvWidgetThemeCustomDesc))
        val radio = dialog.findViewById<RadioButton>(R.id.radioWidgetThemeFollow).buttonTintList!!
        assertEquals(palette.brandPrimary, radio.getColorForState(intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked), 0))
        assertEquals(palette.textSecondary, radio.getColorForState(intArrayOf(android.R.attr.state_enabled), 0))
        // By day the system widget theme is the light palette, on a dark card under a light app theme.
        assertEquals(dark.surfaceCard, dialog.card(R.id.cardWidgetOpacity).cardBackgroundColor.defaultColor)
        assertEquals(translucent(light.surfaceCard, 70), dialog.previewColor())
        assertEquals(light.textPrimary, dialog.textColor(R.id.tvWidgetOpacityValue))
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun byDayThePreviewShowsTheColoursOfTheWidget() = assertPreviewEqualsWidget(light)

    @Test
    @Config(qualifiers = "+night")
    fun byNightThePreviewShowsTheColoursOfTheWidget() = assertPreviewEqualsWidget(dark)

    @Test
    fun theAppsOwnDarkThemeLeavesTheSystemPreviewOnThePhonesLook() {
        preferences.saveThemeMode(LocationPreferences.THEME_DARK)

        assertPreviewEqualsWidget(light)
    }

    private fun assertPreviewEqualsWidget(palette: ColorPalette) {
        val dialog = openScreen()

        runBlocking { WidgetSyncWorker.rebuildAndUpdate(app, widgetId) }
        idle()

        val temp = widgetView()!!.findViewById<TextView>(R.id.tv_widget_temp).currentTextColor
        val background = widgetView()!!.findViewById<ImageView>(R.id.iv_widget_bg).colorFilter
        val backgroundColor: Int = ReflectionHelpers.getField(background, "mColor")
        assertEquals(palette.textPrimary, temp)
        assertEquals(palette.surfaceCard, backgroundColor)
        assertEquals(temp, dialog.textColor(R.id.tvWidgetOpacityValue))
        assertEquals(translucent(backgroundColor, 70), dialog.previewColor())
    }

    @Test
    fun underADarkAppThemeTheOpacityCardIsWhite() {
        preferences.saveThemeMode(LocationPreferences.THEME_DARK)

        val dialog = openScreen()

        assertEquals(Color.WHITE, dialog.card(R.id.cardWidgetOpacity).cardBackgroundColor.defaultColor)
    }

    @Test
    fun aSavedSourceCustomThemeAndOpacityAreShown() {
        widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM)
        widgetPrefs.saveWidgetCustomThemeMode(LocationPreferences.THEME_DARK)
        widgetPrefs.saveWidgetOpacity(40)

        val dialog = openScreen()

        assertEquals(listOf(false, false, true), dialog.radios())
        assertEquals("Currently: Dark", dialog.text(R.id.tvWidgetThemeCustomDesc))
        assertEquals("40%", dialog.text(R.id.tvWidgetOpacityValue))
        assertEquals(40f, dialog.slider().value)
        val custom = paletteOf(LocationPreferences.THEME_DARK)
        assertEquals(translucent(custom.surfaceCard, 40), dialog.previewColor())
        assertEquals(custom.textPrimary, dialog.textColor(R.id.tvWidgetOpacityTitle))
        assertEquals(custom.textSecondary, dialog.textColor(R.id.tvWidgetOpacityDesc))
    }

    @Test
    fun theFollowAndSystemRowsSaveRedrawAndSync() {
        preferences.saveThemeMode(LocationPreferences.THEME_CREMA)
        val dialog = openScreen()

        assertRedrawnAndSynced(palette().textPrimary, 70) { dialog.clickCard(R.id.cardWidgetThemeFollow) }
        assertEquals(WidgetPreferences.WIDGET_THEME_SOURCE_FOLLOW, widgetPrefs.getWidgetThemeSource())
        assertEquals(listOf(false, true, false), dialog.radios())
        assertEquals(translucent(palette().surfaceCard, 70), dialog.previewColor())

        assertRedrawnAndSynced(light.textPrimary, 70) { dialog.clickCard(R.id.cardWidgetThemeSystem) }
        assertEquals(WidgetPreferences.WIDGET_THEME_SOURCE_SYSTEM, widgetPrefs.getWidgetThemeSource())
        assertEquals(listOf(true, false, false), dialog.radios())
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun theCustomRowOpensThePickerAndAChosenThemeIsAppliedToScreenAndWidgets() {
        val dialog = openScreen()

        assertRedrawnAndSynced(palette().textPrimary, 70) { dialog.clickCard(R.id.cardWidgetThemeCustom) }
        assertEquals(WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM, widgetPrefs.getWidgetThemeSource())
        assertEquals(listOf(false, false, true), dialog.radios())
        val picker = latest()
        assertTrue(picker !== dialog && picker.isShowing)
        assertEquals(2, manager.getMenuStackDepth())

        assertRedrawnAndSynced(dark.textPrimary, 70) { picker.click("Dark") }
        assertEquals(LocationPreferences.THEME_DARK, widgetPrefs.getWidgetCustomThemeMode())
        assertFalse(picker.isShowing)
        assertTrue(dialog.isShowing)
        assertEquals("Currently: Dark", dialog.text(R.id.tvWidgetThemeCustomDesc))
        assertEquals(translucent(dark.surfaceCard, 70), dialog.previewColor())
        assertEquals(1, manager.getMenuStackDepth())
    }

    private fun Slider.touch(action: Int, x: Float) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x, height / 2f, 0)
        onTouchEvent(event)
        event.recycle()
        idle()
    }

    @Test
    fun draggingTheSliderPreviewsAndLiftingSavesRedrawsAndSyncs() {
        val dialog = openScreen()
        val slider = dialog.slider()
        assertTrue("The slider was laid out", slider.width > 0)

        slider.touch(MotionEvent.ACTION_DOWN, 0f)
        slider.touch(MotionEvent.ACTION_MOVE, slider.width.toFloat())
        assertEquals(emptySet<java.util.UUID>(), immediateSyncIds())
        assertEquals("100%", dialog.text(R.id.tvWidgetOpacityValue))
        assertEquals(translucent(light.surfaceCard, 100), dialog.previewColor())
        assertEquals(70, widgetPrefs.getWidgetOpacity())

        assertRedrawnAndSynced(light.textPrimary, 100) { slider.touch(MotionEvent.ACTION_UP, slider.width.toFloat()) }
        assertEquals(100, widgetPrefs.getWidgetOpacity())
    }

    private fun Slider.pressKey(keyCode: Int) {
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        idle()
    }

    /** A mouse press, which the slider takes at once even inside a scrolling screen. */
    private fun Slider.mouse(action: Int, x: Float) {
        val now = SystemClock.uptimeMillis()
        val pointer = MotionEvent.PointerProperties().also { it.toolType = MotionEvent.TOOL_TYPE_MOUSE }
        val coords = MotionEvent.PointerCoords().also { it.x = x; it.y = height / 2f }
        val event = MotionEvent.obtain(
            now, now, action, 1, arrayOf(pointer), arrayOf(coords), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0
        )
        dispatchTouchEvent(event)
        event.recycle()
        idle()
    }

    // One step of the slider is 1 % (stepSize 1 in the layout), from the default of 70 %.
    @Test
    fun anArrowKeySavesTheOpacityAndRedraws() {
        val dialog = openScreen()

        assertRedrawnAndSynced(light.textPrimary, 71) { dialog.slider().pressKey(KeyEvent.KEYCODE_DPAD_RIGHT) }

        assertEquals(71, widgetPrefs.getWidgetOpacity())
        assertEquals("71%", dialog.text(R.id.tvWidgetOpacityValue))
    }

    @Test
    fun anAccessibilityServiceSavesTheOpacityAndRedraws() {
        val dialog = openScreen()
        val value = Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 40f) }
        val setProgress = AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id

        assertRedrawnAndSynced(light.textPrimary, 40) {
            assertTrue(dialog.slider().accessibilityNodeProvider.performAction(0, setProgress, value))
        }

        assertEquals(40, widgetPrefs.getWidgetOpacity())
    }

    @Test
    fun aPressThatMovesTheThumbAtOnceSavesOnlyWhenReleased() {
        val dialog = openScreen()
        val slider = dialog.slider()

        slider.mouse(MotionEvent.ACTION_DOWN, slider.width.toFloat())
        assertEquals("100%", dialog.text(R.id.tvWidgetOpacityValue))
        slider.mouse(MotionEvent.ACTION_MOVE, 0f)
        assertEquals("1%", dialog.text(R.id.tvWidgetOpacityValue))
        assertEquals(70, widgetPrefs.getWidgetOpacity())
        assertEquals(emptySet<java.util.UUID>(), immediateSyncIds())

        assertRedrawnAndSynced(light.textPrimary, 1) { slider.mouse(MotionEvent.ACTION_UP, 0f) }
        assertEquals(1, widgetPrefs.getWidgetOpacity())
    }

    @Test
    fun anArrowKeyStillSavesAfterACancelledDrag() {
        val dialog = openScreen()
        val slider = dialog.slider()
        slider.mouse(MotionEvent.ACTION_DOWN, slider.width.toFloat())
        slider.mouse(MotionEvent.ACTION_CANCEL, slider.width.toFloat())

        slider.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)

        assertEquals(99, widgetPrefs.getWidgetOpacity())
    }

    @Test
    fun theBackButtonAndTheBackKeyCloseTheScreen() {
        for (close in listOf<Dialog.() -> Unit>({ clickBackButton() }, { pressBackKey() })) {
            val dialog = openScreen()
            dialog.close()
            assertFalse(dialog.isShowing)
            assertEquals(0, manager.getMenuStackDepth())
        }
    }

    @Test
    fun aClosingActivityOpensNothing() {
        activity.finish()

        manager.showWidgetsSettingsScreen()
        idle()

        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        widgetPrefs.saveWidgetCustomThemeMode(LocationPreferences.THEME_DARK)

        val texts = openScreen().texts()

        for (text in listOf(
            "Paramètres des widgets", "Thème du widget", "Thème du système", "Suivre le thème de l'application",
            "Thème personnalisé", "Actuellement\u00a0: Sombre", "Opacité du widget",
            "Ajustez la transparence de l'arrière-plan du widget.", "70\u00a0%"
        )) assertTrue("$text in $texts", text in texts)
    }
}
