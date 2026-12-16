// Tests that the search and recent-locations dialogs are full-screen dialogs, not bottom sheets.
package com.weatherapp.libre

import android.content.SharedPreferences
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.weatherapp.libre.alerts.AlertBannerManagerTest.InMemorySharedPreferences
import com.weatherapp.libre.databinding.ActivityMainBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocationDialogFullScreenTest {

    class TestActivity : AppCompatActivity() {
        private val prefsMap = mutableMapOf<String, InMemorySharedPreferences>()
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
            prefsMap.getOrPut(name ?: "default") { InMemorySharedPreferences() }
    }

    private lateinit var activity: TestActivity
    private lateinit var locationPreferences: LocationPreferences
    private lateinit var manager: LocationDialogManager

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(TestActivity::class.java).setup().get()
        activity.setTheme(com.google.android.material.R.style.Theme_MaterialComponents_DayNight_NoActionBar)
        val binding = ActivityMainBinding.inflate(activity.layoutInflater)
        locationPreferences = LocationPreferences(activity)
        manager = LocationDialogManager(
            activity, binding, locationPreferences, WeatherRepository(),
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
    }

    @Test
    fun searchDialogIsFullScreenNotBottomSheet() {
        manager.showSearchLocationDialog { }
        assertFullScreen()
    }

    @Test
    fun recentLocationsDialogIsFullScreenNotBottomSheet() {
        manager.showRecentLocationsDialog { }
        assertFullScreen()
    }

    private fun assertFullScreen() {
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("No dialog was shown", dialog)
        assertFalse("A BottomSheetDialog was shown", dialog is BottomSheetDialog)
        val params = dialog.window!!.attributes
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, params.width)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, params.height)
    }
}
