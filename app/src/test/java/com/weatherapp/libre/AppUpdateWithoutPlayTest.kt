// Tests the update check with the real Play library on a phone that has no Play Store.
package com.weatherapp.libre

import android.content.DialogInterface
import androidx.appcompat.app.AlertDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateWithoutPlayTest {

    private lateinit var activity: ThemedTestActivity
    private lateinit var manager: AppUpdateManager

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(ThemedTestActivity::class.java).setup().get()
        manager = AppUpdateManager(activity, LocationPreferences(activity))
    }

    private fun idle() = shadowOf(RuntimeEnvironment.getApplication().mainLooper).idle()

    @Test
    fun theStartupCheckStaysQuiet() {
        manager.checkPlayStoreUpdate(silent = true)
        idle()

        assertNull(ShadowDialog.getLatestDialog())
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
    }

    @Test
    fun anAskedForCheckOffersTheStorePage() {
        manager.checkPlayStoreUpdate(silent = false)
        idle()

        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals("Check Play Store for Updates", dialog.findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)!!.text.toString())
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        idle()

        assertEquals(
            "market://details?id=${activity.packageName}",
            shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.dataString
        )
    }
}
