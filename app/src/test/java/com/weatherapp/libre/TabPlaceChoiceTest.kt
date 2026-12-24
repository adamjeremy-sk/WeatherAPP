// Tests that a place chosen after a long press on a tab is saved to that tab and to no other.
package com.weatherapp.libre

import com.google.android.material.tabs.TabLayout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabPlaceChoiceTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        screen = MainScreenHarness()
    }

    @After
    fun tearDown() = screen.close()

    @Test
    fun thePlaceGoesToTheLongPressedTab() {
        screen.preferences.saveTabLocation(2, LocationPreferences.DEFAULT_HALIFAX)
        screen.preferences.saveFixedDefaultLocation(LocationPreferences.DEFAULT_OTTAWA)
        val activity = screen.open()
        val tabs = activity.findViewById<TabLayout>(R.id.tabLayoutLocations)

        tabs.getTabAt(1)!!.view.performLongClick()
        screen.idle()
        ShadowDialog.getLatestDialog().window!!.decorView.viewShowing("Ottawa, Ontario, Canada").performClick()
        screen.idle()

        val saved = LocationPreferences(screen.app)
        assertEquals("Edmonton", saved.getTabLocation(0).name)
        assertEquals("Ottawa", saved.getTabLocation(1).name)
        assertEquals("Halifax", saved.getTabLocation(2).name)
        assertEquals(LocationPreferences.DEFAULT_OTTAWA.latitude, saved.getTabLocation(1).latitude, 0.0)
        assertEquals("Ottawa", tabs.getTabAt(1)!!.text.toString())
    }
}
