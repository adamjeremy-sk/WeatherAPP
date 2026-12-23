// The activity, settings manager and view helpers shared by the tests of the cache screens.
package com.weatherapp.libre.settings

import android.app.Application
import android.app.Dialog
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.SettingsDialogManager
import com.weatherapp.libre.ThemedTestActivity
import com.weatherapp.libre.allTexts
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.viewShowing
import com.weatherapp.libre.withDescendants
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

abstract class CacheScreensTestBase {

    protected lateinit var app: Application
    protected lateinit var activity: ThemedTestActivity
    protected lateinit var preferences: LocationPreferences
    protected lateinit var manager: SettingsDialogManager

    @Before
    fun setUpScreens() {
        app = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        activity = Robolectric.buildActivity(ThemedTestActivity::class.java).setup().get()
        preferences = LocationPreferences(activity)
        preferences.saveThemeMode(LocationPreferences.THEME_CREMA)
        manager = SettingsDialogManager(activity, ActivityMainBinding.inflate(activity.layoutInflater), preferences)
        ShadowDialog.reset()
    }

    @After
    fun closeDialogs() {
        manager.cleanup()
        idle()
    }

    protected fun idle() = shadowOf(app.mainLooper).idle()

    protected fun palette(): ColorPalette = BoutiqueThemeEngine.getThemePalette(preferences.getSavedThemeMode())

    protected fun latest(): Dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "No dialog was shown" }

    protected fun open(show: SettingsDialogManager.() -> Unit): Dialog {
        manager.show()
        idle()
        return latest().also { assertTrue(it.isShowing) }
    }

    protected fun Dialog.root(): View = window!!.decorView

    protected fun Dialog.texts(): List<String> = root().allTexts()

    protected fun Dialog.click(text: String) {
        var view: View = root().viewShowing(text)
        while (!view.hasOnClickListeners()) view = view.parent as View
        view.performClick()
        idle()
    }

    protected fun Dialog.cards(): List<MaterialCardView> = root().withDescendants().filterIsInstance<MaterialCardView>()

    protected fun Dialog.clickBackButton() {
        root().withDescendants().filterIsInstance<ImageButton>().single().performClick()
        idle()
    }

    protected fun Dialog.pressBackKey() {
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        idle()
    }

    protected fun immediateSyncs(): Int =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork("GlobalAlertImmediateSyncWork").get().size
}
