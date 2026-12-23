// Tests the update check and the 500-launch dialog, with the Play library's own fake in place of the Play Store.
package com.weatherapp.libre

import android.app.Application
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import com.google.android.play.core.appupdate.AppUpdateManager as PlayUpdateManager

/** Stands in for the factory: hands out [fake], or throws when there is none. */
@Implements(AppUpdateManagerFactory::class)
class ShadowUpdateFactory {
    companion object {
        var fake: PlayUpdateManager? = null

        /** How often the app went to ask for an update. */
        var asked = 0

        @JvmStatic
        @Implementation
        fun create(context: Context): PlayUpdateManager {
            asked++
            return fake ?: throw IllegalStateException("Play library unavailable")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowUpdateFactory::class], instrumentedPackages = ["com.google.android.play.core.appupdate"])
class AppUpdateManagerTest {

    private lateinit var app: Application
    private lateinit var controller: ActivityController<ThemedTestActivity>
    private lateinit var activity: ThemedTestActivity
    private lateinit var preferences: LocationPreferences
    private lateinit var play: FakeAppUpdateManager
    private lateinit var manager: AppUpdateManager

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        controller = Robolectric.buildActivity(ThemedTestActivity::class.java).setup()
        activity = controller.get()
        preferences = LocationPreferences(activity)
        play = FakeAppUpdateManager(activity)
        ShadowUpdateFactory.fake = play
        manager = AppUpdateManager(activity, preferences)
    }

    @After
    fun tearDown() {
        ShadowUpdateFactory.fake = null
        ShadowDialog.getShownDialogs().forEach { it.dismiss() }
        if (!activity.isDestroyed) controller.pause().stop().destroy()
    }

    private fun idle() = shadowOf(app.mainLooper).idle()

    private fun check(silent: Boolean = true) {
        manager.checkPlayStoreUpdate(silent)
        idle()
    }

    private fun shownDialog(): AlertDialog? = ShadowDialog.getLatestDialog() as AlertDialog?

    private fun title(): String = shownDialog()!!.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!.text.toString()

    private fun message(): String = shownDialog()!!.findViewById<TextView>(android.R.id.message)!!.text.toString()

    private fun press(button: Int) {
        shownDialog()!!.getButton(button).performClick()
        idle()
    }

    private fun startedIntent(): Intent? = shadowOf(app).nextStartedActivity

    private fun assertStorePage(intent: Intent?) {
        assertEquals(Intent.ACTION_VIEW, intent!!.action)
        assertEquals("market://details?id=${activity.packageName}", intent.dataString)
        assertEquals("com.android.vending", intent.`package`)
    }

    @Test
    fun aNewerVersionIsOffered() {
        play.setUpdateAvailable(BuildConfig.VERSION_CODE + 1)

        check()

        assertEquals("A new version of WeatherAPP Libre is available.", message())
        assertNull("Nothing may open before the user asks", startedIntent())
    }

    @Test
    fun viewUpdateOpensTheStorePage() {
        play.setUpdateAvailable(BuildConfig.VERSION_CODE + 1)
        check()

        press(DialogInterface.BUTTON_POSITIVE)

        assertStorePage(startedIntent())
        assertEquals(false, shownDialog()!!.isShowing)
    }

    @Test
    fun notNowClosesTheOfferAndOpensNothing() {
        play.setUpdateAvailable(BuildConfig.VERSION_CODE + 1)
        check()

        press(DialogInterface.BUTTON_NEGATIVE)

        assertEquals(false, shownDialog()!!.isShowing)
        assertNull(startedIntent())
    }

    @Test
    fun aSilentCheckSaysNothingWhenThereIsNoUpdate() {
        play.setUpdateNotAvailable()

        check()

        assertNull(shownDialog())
        assertEquals(0, ShadowToast.shownToastCount())
    }

    @Test
    fun anAskedForCheckSaysTheAppIsUpToDate() {
        play.setUpdateNotAvailable()

        check(silent = false)

        assertEquals("Checking for WeatherAPP updates…", ShadowToast.getTextOfLatestToast())
        assertEquals("You are running the latest version.", message())
    }

    @Test
    fun theInstalledVersionIsNotOfferedAsAnUpdate() {
        play.setUpdateAvailable(BuildConfig.VERSION_CODE)

        check(silent = false)

        assertEquals("You are running the latest version.", message())
    }

    @Test
    fun aSilentCheckStaysQuietWhenThePlayLibraryThrows() {
        ShadowUpdateFactory.fake = null

        check()

        assertNull(shownDialog())
        assertNull(startedIntent())
    }

    @Test
    fun anAskedForCheckOpensTheStoreWhenThePlayLibraryThrows() {
        ShadowUpdateFactory.fake = null

        check(silent = false)

        assertStorePage(startedIntent())
    }

    @Test
    fun anOfferArrivingWhileTheScreenClosesIsDropped() {
        play.setUpdateAvailable(BuildConfig.VERSION_CODE + 1)
        manager.checkPlayStoreUpdate(silent = true)

        activity.finish()
        idle()

        assertNull(shownDialog())
    }

    @Test
    fun anAnswerArrivingAfterTheScreenIsGoneShowsNothing() {
        play.setUpdateNotAvailable()
        manager.checkPlayStoreUpdate(silent = false)

        controller.pause().stop().destroy()
        idle()

        assertNull(shownDialog())
    }

    @Test
    fun theMilestoneDialogStartsTheCountAgain() {
        repeat(500) { preferences.incrementAppLaunchCount() }

        manager.show500LaunchMilestoneDialog()
        idle()

        assertEquals("🎉 500 App Launches!", title())
        assertEquals("The dialog would come back at every start", 0, preferences.getAppLaunchCount())
    }

    @Test
    fun aClosingScreenKeepsTheCountForTheNextStart() {
        repeat(500) { preferences.incrementAppLaunchCount() }
        activity.finish()

        manager.show500LaunchMilestoneDialog()
        idle()

        assertNull(shownDialog())
        assertEquals(500, preferences.getAppLaunchCount())
    }

    @Test
    fun leaveAReviewOpensTheStorePage() {
        manager.show500LaunchMilestoneDialog()
        idle()

        press(DialogInterface.BUTTON_POSITIVE)

        assertStorePage(startedIntent())
    }

    @Test
    fun donateOpensKofi() {
        manager.show500LaunchMilestoneDialog()
        idle()

        press(DialogInterface.BUTTON_NEUTRAL)

        assertEquals(UrlConfig.URL_KOFI, startedIntent()!!.dataString)
    }

    @Test
    fun maybeLaterOpensNothing() {
        manager.show500LaunchMilestoneDialog()
        idle()

        press(DialogInterface.BUTTON_NEGATIVE)

        assertNull(startedIntent())
    }

    // The next two run on a device where nothing resolves an intent unless the test registers it.
    @Test
    fun withoutAPlayStoreAppTheWebPageOfTheStoreIsOpened() {
        registerBrowserFor("https://play.google.com/store/apps/details?id=${activity.packageName}")
        shadowOf(app).checkActivities(true)

        manager.openPlayStorePage()

        assertEquals("https://play.google.com/store/apps/details?id=${activity.packageName}", startedIntent()!!.dataString)
    }

    @Test
    fun donateWithoutABrowserSaysSoInsteadOfCrashing() {
        shadowOf(app).checkActivities(true)
        manager.show500LaunchMilestoneDialog()
        idle()

        press(DialogInterface.BUTTON_NEUTRAL)

        assertEquals("Could not open browser", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun theStorePageWithoutAStoreOrABrowserSaysSoInsteadOfCrashing() {
        shadowOf(app).checkActivities(true)

        manager.openPlayStorePage()

        assertEquals("Could not open browser", ShadowToast.getTextOfLatestToast())
    }

    private fun registerBrowserFor(url: String) {
        val component = android.content.ComponentName("test.browser", "test.browser.View")
        val packages = shadowOf(app.packageManager)
        packages.addActivityIfNotPresent(component)
        packages.addIntentFilterForActivity(
            component,
            android.content.IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme(android.net.Uri.parse(url).scheme)
            }
        )
    }
}
