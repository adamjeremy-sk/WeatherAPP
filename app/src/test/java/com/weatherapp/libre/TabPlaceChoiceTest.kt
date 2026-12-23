// Tests that a place chosen after a long press on a tab is saved to that tab and to no other.
package com.weatherapp.libre

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.tabs.TabLayout
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabPlaceChoiceTest {

    private lateinit var app: Application
    private var controller: ActivityController<MainActivity>? = null
    private var previousSelector: ProxySelector? = null

    /** The main screen loads weather as it opens; this sends every request to a closed local port, so none leaves the machine. */
    private object NoNetwork : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 1)))
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
    }

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        previousSelector = ProxySelector.getDefault()
        ProxySelector.setDefault(NoNetwork)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @After
    fun tearDown() {
        controller?.let {
            ShadowDialog.getShownDialogs().forEach { dialog -> dialog.dismiss() }
            it.pause().stop().destroy()
        }
        ProxySelector.setDefault(previousSelector)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_UNSPECIFIED)
    }

    @Test
    fun thePlaceGoesToTheLongPressedTab() {
        val preferences = LocationPreferences(app)
        preferences.setFirstLaunchCompleted()
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_OUT)
        preferences.saveTabCount(3)
        preferences.saveTabLocation(0, LocationPreferences.DEFAULT_EDMONTON)
        preferences.saveTabLocation(1, LocationPreferences.DEFAULT_MONTREAL)
        preferences.saveTabLocation(2, LocationPreferences.DEFAULT_HALIFAX)
        preferences.saveFixedDefaultLocation(LocationPreferences.DEFAULT_OTTAWA)
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller!!.get()
        val tabs = activity.findViewById<TabLayout>(R.id.tabLayoutLocations)

        tabs.getTabAt(1)!!.view.performLongClick()
        shadowOf(app.mainLooper).idle()
        ShadowDialog.getLatestDialog().window!!.decorView.viewShowing("Ottawa, Ontario, Canada").performClick()
        shadowOf(app.mainLooper).idle()

        val saved = LocationPreferences(app)
        assertEquals("Edmonton", saved.getTabLocation(0).name)
        assertEquals("Ottawa", saved.getTabLocation(1).name)
        assertEquals("Halifax", saved.getTabLocation(2).name)
        assertEquals(LocationPreferences.DEFAULT_OTTAWA.latitude, saved.getTabLocation(1).latitude, 0.0)
        assertEquals("Ottawa", tabs.getTabAt(1)!!.text.toString())
    }
}
