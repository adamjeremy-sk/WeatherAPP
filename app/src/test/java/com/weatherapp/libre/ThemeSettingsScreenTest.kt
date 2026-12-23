// Tests the theme settings screen: what a choice and the follow-system switch save, show and survive.
package com.weatherapp.libre

import android.app.Application
import android.app.Dialog
import android.content.pm.ActivityInfo
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RadioButton
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.testing.WorkManagerTestInitHelper
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
// The package named here does not exist: naming it gives this class its own Robolectric sandbox. AppCompat keeps a static list
// of live screens, and a night mode change in a shared sandbox would recreate screens that other test classes left behind.
@Config(sdk = [34], instrumentedPackages = ["com.weatherapp.libre.ownsandbox.themesettings"])
class ThemeSettingsScreenTest {

    private lateinit var app: Application
    private lateinit var controller: ActivityController<ThemedTestActivity>
    private lateinit var activity: ThemedTestActivity
    private lateinit var binding: ActivityMainBinding
    private lateinit var preferences: LocationPreferences
    private lateinit var themes: ThemeManager

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        handleNightModeInPlace()
        // The night mode is static and outlives a test, so each test states where it starts: following a light phone.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        openMainScreen()
    }

    /** Builds the screen again with [nightMode] set first, as the app sets the night mode before its screen is built. */
    private fun openMainScreenIn(nightMode: Int) {
        controller.pause().stop().destroy()
        AppCompatDelegate.setDefaultNightMode(nightMode)
        openMainScreen()
        idle()
    }

    private fun openMainScreen() {
        controller = Robolectric.buildActivity(ThemedTestActivity::class.java).setup()
        activity = controller.get()
        binding = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(binding.root)
        preferences = LocationPreferences(activity)
        themes = ThemeManager(activity, binding, preferences)
    }

    /**
     * Declares that the test screen handles a light or dark change itself, so that AppCompat updates it in place.
     * Without this it recreates the screen, and Robolectric fails on a recreation with a dialog open.
     */
    private fun handleNightModeInPlace() {
        val info = ActivityInfo().apply {
            packageName = app.packageName
            name = ThemedTestActivity::class.java.name
            configChanges = ActivityInfo.CONFIG_UI_MODE
        }
        shadowOf(app.packageManager).addOrUpdateActivity(info)
    }

    @After
    fun tearDown() {
        // AppCompat keeps a static list of live screens; close this one so that a later test does not reach it.
        ShadowDialog.getShownDialogs().forEach { it.dismiss() }
        idle()
        if (!activity.isDestroyed) controller.pause().stop().destroy()
    }

    private fun idle() = shadowOf(app.mainLooper).idle()

    private fun open(): Dialog {
        themes.showThemeSettingsScreen()
        idle()
        return ShadowDialog.getLatestDialog()
    }

    private fun Dialog.systemSwitch(): CompoundButton = findViewById(R.id.switchSystemDefault)

    /** The card of the theme named [title]: the clickable view around its title. */
    private fun Dialog.card(title: String): View {
        var view: View = window!!.decorView.viewShowing(title)
        while (!view.hasOnClickListeners()) view = view.parent as View
        return view
    }

    private fun Dialog.checkedThemes(): List<String> =
        listOf(R.id.layoutStandardThemes, R.id.layoutBoutiqueThemes)
            .map { findViewById<LinearLayout>(it) as ViewGroup }
            .flatMap { group -> (0 until group.childCount).map { group.getChildAt(it) } }
            .filter { card -> card.withDescendants().filterIsInstance<RadioButton>().single().isChecked }
            .map { card -> card.allTexts().first { it.isNotEmpty() } }

    private fun background(): Int = (binding.main.background as ColorDrawable).color

    /**
     * Picks the theme named [title] on a screen that already has its light or dark look, so nothing is rebuilt, and checks
     * what is saved, applied and shown. One choice per test, so that each starts with a fresh app.
     */
    private fun pick(title: String, mode: Int, nightMode: Int) {
        // Starts from another theme than the picked one, so that a card that saves nothing is seen.
        val (first, second) =
            if (nightMode == light) LocationPreferences.THEME_LIGHT to LocationPreferences.THEME_CREMA
            else LocationPreferences.THEME_DARK to LocationPreferences.THEME_AURORA
        preferences.saveThemeMode(if (mode == first) second else first)
        openMainScreenIn(nightMode)
        val before = open()

        before.card(title).performClick()
        idle()

        assertEquals("$title after a restart", mode, LocationPreferences(activity).getThemeMode())
        assertEquals("$title: night mode", nightMode, AppCompatDelegate.getDefaultNightMode())
        assertFalse("$title: the old screen stayed open", before.isShowing)
        assertEquals("$title: screens open", 1, openScreens())
        assertEquals(listOf(title), ShadowDialog.getLatestDialog().checkedThemes())
        assertEquals("$title: main screen", ColorPalette.forMode(mode).background, background())
        assertFalse("$title: a reopen was left behind", preferences.consumePendingReopenThemeSettings())
    }

    private fun openScreens(): Int = ShadowDialog.getShownDialogs().count { it.isShowing }

    /**
     * Picks the theme named [title] on a screen with the other look. The rebuild that follows reopens the settings from
     * the flag, so the old screen must close without opening another.
     */
    private fun pickWithARebuild(title: String, saved: Int, shown: Int) {
        preferences.saveThemeMode(saved)
        openMainScreenIn(shown)
        val before = open()

        before.card(title).performClick()
        idle()

        assertTrue("$title: no reopen after the rebuild", preferences.consumePendingReopenThemeSettings())
        assertFalse("$title: the old screen stayed open", before.isShowing)
        assertEquals("$title: opened before the rebuild too", 0, openScreens())
    }

    @Test
    fun pickingADarkThemeOnALightScreenReopensAfterTheRebuild() =
        pickWithARebuild("Jade", LocationPreferences.THEME_LIGHT, light)

    @Test
    fun pickingALightThemeOnADarkScreenReopensAfterTheRebuild() =
        pickWithARebuild("Crema", LocationPreferences.THEME_DARK, dark)

    private val light = AppCompatDelegate.MODE_NIGHT_NO
    private val dark = AppCompatDelegate.MODE_NIGHT_YES

    @Test
    fun pickingLight() = pick("Light", LocationPreferences.THEME_LIGHT, light)

    @Test
    fun pickingCrema() = pick("Crema", LocationPreferences.THEME_CREMA, light)

    @Test
    fun pickingFrost() = pick("Frost", LocationPreferences.THEME_FROST, light)

    @Test
    fun pickingFrutigerAero() = pick("Frutiger Aero", LocationPreferences.THEME_FRUTIGER_AERO, light)

    @Test
    fun pickingOrangeGrove() = pick("Orange Grove", LocationPreferences.THEME_ORANGE_GROVE, light)

    @Test
    fun pickingTerracotta() = pick("Terracotta", LocationPreferences.THEME_TERRACOTTA, light)

    @Test
    fun pickingDark() = pick("Dark", LocationPreferences.THEME_DARK, dark)

    @Test
    fun pickingAurora() = pick("Aurora", LocationPreferences.THEME_AURORA, dark)

    @Test
    fun pickingCharcoal() = pick("Charcoal", LocationPreferences.THEME_CHARCOAL, dark)

    @Test
    fun pickingCobalt() = pick("Cobalt", LocationPreferences.THEME_COBALT, dark)

    @Test
    fun pickingHardyHeron() = pick("Hardy Heron", LocationPreferences.THEME_HARDY_HERON, dark)

    @Test
    fun pickingJade() = pick("Jade", LocationPreferences.THEME_JADE, dark)

    @Test
    fun whileTheSystemSwitchIsOnNoThemeCanBePicked() {
        preferences.saveThemeMode(LocationPreferences.THEME_SYSTEM)
        val screen = open()

        screen.card("Crema").performClick()
        idle()

        assertTrue(screen.systemSwitch().isChecked)
        assertEquals("The choices must look inactive", 0.4f, screen.findViewById<View>(R.id.layoutThemeChoicesContainer).alpha, 0.001f)
        assertEquals(emptyList<String>(), screen.checkedThemes())
        assertEquals(LocationPreferences.THEME_SYSTEM, preferences.getThemeMode())
    }

    @Test
    fun switchingToSystemSavesItAndFollowsThePhone() {
        RuntimeEnvironment.setQualifiers("+notnight")
        preferences.saveThemeMode(LocationPreferences.THEME_DARK)
        val screen = open()

        screen.systemSwitch().isChecked = true
        idle()

        assertEquals(LocationPreferences.THEME_SYSTEM, LocationPreferences(activity).getThemeMode())
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, AppCompatDelegate.getDefaultNightMode())
        assertFalse(screen.card("Dark").isEnabled)
    }

    @Test
    fun switchingSystemOffKeepsADarkThemeAndLetsOneBePicked() {
        preferences.saveThemeMode(LocationPreferences.THEME_SYSTEM)
        val screen = open()

        screen.systemSwitch().isChecked = false
        idle()

        assertEquals(LocationPreferences.THEME_DARK, LocationPreferences(activity).getThemeMode())
        assertEquals(BoutiqueThemeEngine.DARK_PALETTE.background, background())
        assertTrue(screen.card("Crema").isEnabled)
    }

    @Test
    fun switchingSystemOffSetsTheDarkNightModeAtOnce() {
        preferences.saveThemeMode(LocationPreferences.THEME_SYSTEM)
        val screen = open()

        screen.systemSwitch().isChecked = false
        idle()

        assertEquals(dark, AppCompatDelegate.getDefaultNightMode())
    }

    /** Sets the phone's look and the saved theme's night mode, then flips the system switch. */
    private fun flipSystemSwitch(phone: String, saved: Int, shown: Int) {
        RuntimeEnvironment.setQualifiers("+$phone")
        preferences.saveThemeMode(saved)
        openMainScreenIn(shown)
        val night = shown == dark || (shown != light && phone == "night")
        fun look(configuration: android.content.res.Configuration) =
            configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        assertEquals("the screen's look", night, look(activity.resources.configuration))
        assertEquals("the phone's look", phone == "night", look(android.content.res.Resources.getSystem().configuration))
        val screen = open()

        screen.systemSwitch().isChecked = !screen.systemSwitch().isChecked
        idle()
    }

    @Test
    fun switchingToSystemWithTheSameLookLeavesNoReopenBehind() {
        flipSystemSwitch("night", LocationPreferences.THEME_DARK, dark)

        assertFalse(preferences.consumePendingReopenThemeSettings())
    }

    @Test
    fun switchingToSystemWithAnotherLookReopensTheSettings() {
        flipSystemSwitch("notnight", LocationPreferences.THEME_DARK, dark)

        assertTrue(preferences.consumePendingReopenThemeSettings())
    }

    @Test
    fun switchingSystemOffOnALightPhoneReopensTheSettings() {
        flipSystemSwitch("notnight", LocationPreferences.THEME_SYSTEM, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

        assertTrue(preferences.consumePendingReopenThemeSettings())
    }

    @Test
    fun switchingSystemOffOnADarkPhoneLeavesNoReopenBehind() {
        flipSystemSwitch("night", LocationPreferences.THEME_SYSTEM, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

        assertFalse(preferences.consumePendingReopenThemeSettings())
    }

    private fun Dialog.themeCards(): List<View> =
        listOf(R.id.layoutStandardThemes, R.id.layoutBoutiqueThemes)
            .map { findViewById<LinearLayout>(it) }
            .flatMap { group -> (0 until group.childCount).map { group.getChildAt(it) } }

    @Test
    fun whileTheSystemSwitchIsOnEveryCardIsDisabledFromTheStart() {
        preferences.saveThemeMode(LocationPreferences.THEME_SYSTEM)

        val cards = open().themeCards()

        assertEquals(12, cards.size)
        assertTrue(cards.none { it.isEnabled })
        assertTrue("for a screen reader", cards.none { it.createAccessibilityNodeInfo().isEnabled })
    }

    @Test
    fun whileTheSystemSwitchIsOffEveryCardIsEnabled() {
        preferences.saveThemeMode(LocationPreferences.THEME_CREMA)

        val cards = open().themeCards()

        assertEquals(12, cards.size)
        assertTrue(cards.all { it.isEnabled })
    }

    @Test
    fun anUnknownSavedModeOpensWithNoThemeMarked() {
        preferences.saveThemeMode(99)

        val screen = open()

        assertFalse(screen.systemSwitch().isChecked)
        assertEquals(emptyList<String>(), screen.checkedThemes())
    }

    @Test
    fun aClosingScreenOpensNoSettings() {
        activity.finish()

        themes.showThemeSettingsScreen()
        idle()

        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }
}
