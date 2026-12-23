// Puts the settings screens on the real main screen, for the tests of the screens that act on it.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.widget.CompoundButton
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.R
import com.weatherapp.libre.allTexts
import com.weatherapp.libre.withDescendants
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowDialog
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

abstract class MainScreenSettingsTestBase : CacheScreensTestBase() {

    protected var controller: ActivityController<MainActivity>? = null
    private var previousSelector: ProxySelector? = null
    protected lateinit var main: MainActivity

    /** The main screen loads weather as it opens; this sends every request to a closed local port, so none leaves the machine. */
    private object NoNetwork : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 1)))
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
    }

    @Before
    fun openTheMainScreen() {
        previousSelector = ProxySelector.getDefault()
        ProxySelector.setDefault(NoNetwork)
        preferences.setFirstLaunchCompleted()
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        preferences.saveTabCount(2)
        preferences.saveTabLocation(0, LocationPreferences.DEFAULT_EDMONTON)
        preferences.saveTabLocation(1, LocationPreferences.DEFAULT_MONTREAL)
        // The main screen opens on the system theme: a fixed night mode would recreate the activities of earlier tests.
        preferences.saveThemeMode(LocationPreferences.THEME_SYSTEM)
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        main = controller!!.get()
        preferences.saveThemeMode(LocationPreferences.THEME_CREMA)
        manager = main.settingsDialogManager
        idle()
        ShadowDialog.reset()
    }

    @After
    fun closeTheMainScreen() {
        ShadowDialog.getShownDialogs().forEach { it.dismiss() }
        controller?.pause()?.stop()?.destroy()
        ProxySelector.setDefault(previousSelector)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_UNSPECIFIED)
    }

    protected fun Dialog.check(id: Int): CompoundButton = findViewById(id)

    protected fun Dialog.textOf(id: Int): String = findViewById<TextView>(id).text.toString()

    protected fun Dialog.colorOf(id: Int): Int = findViewById<TextView>(id).currentTextColor

    protected fun Dialog.press(id: Int) {
        findViewById<android.view.View>(id).performClick()
        idle()
    }

    protected fun assertShows(dialog: Dialog, vararg expected: String) {
        val texts = dialog.texts()
        for (text in expected) org.junit.Assert.assertTrue("$text in $texts", text in texts)
    }

    /** The header card's colours, which every screen sets the same way. */
    protected fun assertHeaderColours(dialog: Dialog) {
        val header: MaterialCardView = dialog.findViewById(R.id.cardHeader)
        val row = header.getChildAt(0) as LinearLayout
        assertEquals(palette().surfaceCard, header.cardBackgroundColor.defaultColor)
        assertEquals(palette().dividerColor, header.strokeColorStateList!!.defaultColor)
        assertEquals(getAaaTitleColor(palette().surfaceCard), (row.getChildAt(1) as TextView).currentTextColor)
        assertEquals(1, row.withDescendants().filterIsInstance<ImageButton>().size)
    }

    /** A selectable row: its texts, its mark and its looks. */
    protected fun rowsOf(container: LinearLayout): List<Pair<List<String>, Boolean>> {
        val density = main.resources.displayMetrics.density
        return (0 until container.childCount).map { container.getChildAt(it) as MaterialCardView }.map { card ->
            assertEquals(12 * density, card.radius, 0.01f)
            assertEquals((1 * density).toInt(), card.strokeWidth)
            assertEquals(palette().dividerColor, card.strokeColorStateList!!.defaultColor)
            assertEquals(palette().surfaceCard, card.cardBackgroundColor.defaultColor)
            assertEquals((10 * density).toInt(), (card.layoutParams as LinearLayout.LayoutParams).bottomMargin)
            val (title, desc) = card.withDescendants().filter { it.javaClass == TextView::class.java }.map { it as TextView }
            assertEquals(palette().textPrimary, title.currentTextColor)
            assertEquals(palette().textSecondary, desc.currentTextColor)
            assertEquals(15f * main.resources.displayMetrics.scaledDensity, title.textSize, 0.01f)
            assertEquals(13f * main.resources.displayMetrics.scaledDensity, desc.textSize, 0.01f)
            val mark = card.withDescendants().filterIsInstance<android.widget.RadioButton>().single()
            assertFalse(mark.isClickable)
            card.allTexts().filter { it.isNotEmpty() } to mark.isChecked
        }
    }

    protected fun checkClosing(show: () -> Unit) {
        for (close in listOf<Dialog.() -> Unit>({ press(R.id.btnBack) }, { pressBackKey() })) {
            val dialog = open { show() }
            assertEquals(1, manager.getMenuStackDepth())
            dialog.close()
            assertFalse(dialog.isShowing)
            assertEquals(0, manager.getMenuStackDepth())
        }
    }

    protected fun checkNothingOpensOnAClosingActivity(show: () -> Unit) {
        main.finish()
        show()
        idle()
        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }
}
