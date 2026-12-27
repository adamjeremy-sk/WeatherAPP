// Tests that a place chosen in the recent list or in the search is saved to the tab from which it was opened, and to no other.
package com.weatherapp.libre

import android.view.View
import androidx.recyclerview.widget.RecyclerView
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

    // From the name of the place at the top

    private fun places(): List<String> = LocationPreferences(screen.app).let { saved -> (0..2).map { saved.getTabLocation(it).name } }

    private fun openTheList() {
        screen.preferences.saveRecentLocation(LocationPreferences.DEFAULT_OTTAWA)
        screen.main.binding.layoutLocationClickable.performClick()
        screen.idle()
    }

    private fun chooseOttawa() {
        ShadowDialog.getLatestDialog().window!!.decorView.viewShowing("Ottawa, Ontario, Canada").performClick()
        screen.idle()
    }

    /** The search of the open list, and Ottawa among its results. */
    private fun chooseOttawaInTheSearch() {
        ShadowDialog.getLatestDialog().findViewById<View>(R.id.btnSearchNewCity).performClick()
        screen.idle()
        val results = ShadowDialog.getLatestDialog().findViewById<RecyclerView>(R.id.rvLocationResults)
        (results.adapter as LocationSearchAdapter).submitList(listOf(LocationPreferences.DEFAULT_OTTAWA))
        val row = results.adapter!!.createViewHolder(results, 0)
        @Suppress("UNCHECKED_CAST")
        (results.adapter as RecyclerView.Adapter<RecyclerView.ViewHolder>).bindViewHolder(row, 0)
        row.itemView.performClick()
        screen.idle()
    }

    private fun assertOttawaTookThePlaceOfEdmontonAndIsShown() {
        assertEquals(listOf("Ottawa", "Montreal", "Sydney"), places())
        assertEquals(0, screen.preferences.getActiveTabIndex())
        assertEquals("Ottawa", screen.main.weatherDisplayManager.currentLocation.name)
        val tabs = screen.main.binding.tabLayoutLocations
        assertEquals(listOf("Ottawa", "Montreal", "Sydney"), (0 until tabs.tabCount).map { tabs.getTabAt(it)!!.text.toString() })
        assertEquals(0, tabs.selectedTabPosition)
    }

    @Test
    fun thePlaceGoesToTheTabFromWhichTheListWasOpened() {
        screen.open()
        openTheList()
        screen.selectTab(1) // as the notification of a warning does
        chooseOttawa()
        assertOttawaTookThePlaceOfEdmontonAndIsShown()
    }

    @Test
    fun aPlaceOfTheSearchGoesThereToo() {
        screen.open()
        openTheList()
        screen.selectTab(1)
        chooseOttawaInTheSearch()
        assertOttawaTookThePlaceOfEdmontonAndIsShown()
    }

    /** There are fewer tabs than when the list was opened. */
    @Test
    fun aChoiceForATabThatIsGoneDoesNothing() {
        for (open in listOf({ openTheList() }, { longPressTheLastTab() })) {
            screen.preferences.saveTabCount(3)
            screen.preferences.saveActiveTabIndex(2)
            screen.open()
            open()
            screen.preferences.saveTabCount(2)
            screen.main.setupLocationTabs()
            chooseOttawa()
            assertEquals(listOf("Edmonton", "Montreal", "Sydney"), places())
            assertEquals(1, screen.preferences.getActiveTabIndex())
            assertEquals("Montreal", screen.main.weatherDisplayManager.currentLocation.name)
            screen.controller.pause().stop().destroy()
        }
        screen.open()
    }

    private fun longPressTheLastTab() {
        screen.preferences.saveRecentLocation(LocationPreferences.DEFAULT_OTTAWA)
        screen.main.binding.tabLayoutLocations.getTabAt(2)!!.view.performLongClick()
        screen.idle()
    }
}
