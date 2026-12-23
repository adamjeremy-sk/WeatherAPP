// Tests the location search and recent-locations dialogs, with a canned geocoding service in place of the network.
package com.weatherapp.libre

import android.app.Application
import android.app.Dialog
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ActivityMainBinding
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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
import org.robolectric.shadows.ShadowToast
import java.io.IOException
import java.time.Duration
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocationDialogManagerTest {

    /** Answers by the searched name; a name in [held] is answered only after its latch opens. */
    private class Geocoder : Interceptor {
        val asked: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())
        val held = mutableMapOf<String, CountDownLatch>()
        val answered = mutableMapOf<String, CountDownLatch>()
        var offline = false

        override fun intercept(chain: Interceptor.Chain): Response {
            val name = chain.request().url.queryParameter("name")!!
            asked.add(name)
            held[name]?.await(10, TimeUnit.SECONDS)
            if (offline) throw IOException("offline")
            val body = when (name) {
                "Nowhere" -> """{"generationtime_ms":0.5}"""
                else -> """{"results":[{"id":7,"name":"$name City","latitude":45.50884012345678,""" +
                    """"longitude":-73.58781012345678,"elevation":216.5,"country_code":"CA","country":"Canada","admin1":"Quebec"}]}"""
            }
            answered[name]?.countDown()
            return Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
    }

    private lateinit var app: Application
    private lateinit var controller: ActivityController<ThemedTestActivity>
    private lateinit var activity: ThemedTestActivity
    private lateinit var preferences: LocationPreferences
    private lateinit var manager: LocationDialogManager
    private val geocoder = Geocoder()
    private val selected = mutableListOf<LocationItem>()

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        controller = Robolectric.buildActivity(ThemedTestActivity::class.java).setup()
        activity = controller.get()
        preferences = LocationPreferences(activity)
        manager = LocationDialogManager(
            activity, ActivityMainBinding.inflate(activity.layoutInflater), preferences,
            WeatherRepository(OkHttpClient.Builder().addInterceptor(geocoder).build()), activity.lifecycleScope
        )
    }

    @After
    fun tearDown() {
        geocoder.held.values.forEach { it.countDown() }
        ShadowDialog.getShownDialogs().forEach { it.dismiss() }
        if (!activity.isDestroyed) controller.pause().stop().destroy()
    }

    private fun idle() = shadowOf(app.mainLooper).idle()

    /** Lets the pause after typing go by on the test's own clock. */
    private fun endTypingPause() = shadowOf(app.mainLooper).idleFor(Duration.ofMillis(300))

    /** Runs the main looper until the answer, which comes from a background thread, has been handled. */
    private fun await(what: String, condition: () -> Boolean) {
        repeat(1000) {
            idle()
            if (condition()) return
            Thread.sleep(5)
        }
        fail("Timed out waiting for $what")
    }

    private fun openSearch(forDefault: Boolean = false): Dialog {
        manager.showSearchLocationDialog(isSettingDefaultLocation = forDefault) { selected.add(it) }
        idle()
        return ShadowDialog.getLatestDialog()
    }

    private fun Dialog.type(text: String) {
        findViewById<EditText>(R.id.etSearchLocation).setText(text)
        idle()
    }

    private fun Dialog.spinner(): View = findViewById(R.id.pbSearchLoading)
    private fun Dialog.notice(): TextView = findViewById(R.id.tvEmptySearch)

    private fun Dialog.rows(): List<String> {
        idle()
        val list = findViewById<RecyclerView>(R.id.rvLocationResults)
        return (0 until list.adapter!!.itemCount).map {
            val row = list.findViewHolderForAdapterPosition(it) ?: throw AssertionError("Result $it is not drawn")
            row.itemView.allTexts().joinToString(" | ")
        }
    }

    private fun Dialog.search(text: String) {
        type(text)
        endTypingPause()
        await("the answer for $text") { spinner().visibility == View.GONE }
    }

    private fun Dialog.tapFirstResult() {
        rows()
        findViewById<RecyclerView>(R.id.rvLocationResults).findViewHolderForAdapterPosition(0)!!.itemView.performClick()
        idle()
    }

    @Test
    fun aSearchShowsItsResults() {
        val dialog = openSearch()

        dialog.type("Laval")
        assertEquals(View.VISIBLE, dialog.spinner().visibility)
        endTypingPause()
        await("results") { dialog.spinner().visibility == View.GONE }

        assertEquals(listOf("Laval City | Quebec, Canada"), dialog.rows())
        assertEquals(View.GONE, dialog.notice().visibility)
    }

    @Test
    fun onlyTheTextLeftAfterTypingIsSearched() {
        val dialog = openSearch()

        dialog.type("Lav")
        dialog.search("Laval")

        assertEquals(listOf("Laval"), geocoder.asked)
    }

    @Test
    fun anEmptySearchSaysNoLocationWasFound() {
        val dialog = openSearch()

        dialog.search("Nowhere")

        assertEquals(View.VISIBLE, dialog.notice().visibility)
        assertEquals("No locations found. Try another search term.", dialog.notice().text.toString())
        assertEquals(emptyList<String>(), dialog.rows())
    }

    @Test
    fun aNetworkErrorSaysTheSearchFailed() {
        val dialog = openSearch()
        dialog.search("Laval")
        geocoder.offline = true

        dialog.search("Gatineau")

        assertEquals(View.VISIBLE, dialog.notice().visibility)
        assertEquals("Error searching location.", dialog.notice().text.toString())
        assertEquals("Old results stayed under the error", emptyList<String>(), dialog.rows())
    }

    @Test
    @Config(qualifiers = "fr")
    fun theNoResultMessageIsInFrench() {
        val dialog = openSearch()

        dialog.search("Nowhere")

        assertEquals("Aucun lieu trouvé. Essayez un autre terme de recherche.", dialog.notice().text.toString())
    }

    @Test
    @Config(qualifiers = "fr")
    fun theErrorMessageIsInFrench() {
        geocoder.offline = true
        val dialog = openSearch()

        dialog.search("Laval")

        assertEquals("Erreur lors de la recherche du lieu.", dialog.notice().text.toString())
    }

    private fun failThenFindNothing(): Dialog {
        geocoder.offline = true
        val dialog = openSearch()
        dialog.search("Laval")
        geocoder.offline = false
        dialog.search("Nowhere")
        assertEquals(View.VISIBLE, dialog.notice().visibility)
        return dialog
    }

    @Test
    fun anEmptySearchAfterAFailedOneSaysNoLocationWasFound() {
        val dialog = failThenFindNothing()

        assertEquals("No locations found. Try another search term.", dialog.notice().text.toString())
    }

    @Test
    @Config(qualifiers = "fr")
    fun anEmptySearchAfterAFailedOneSaysSoInFrench() {
        val dialog = failThenFindNothing()

        assertEquals("Aucun lieu trouvé. Essayez un autre terme de recherche.", dialog.notice().text.toString())
    }

    @Test
    fun clearingTheBoxClearsTheResults() {
        val dialog = openSearch()
        dialog.search("Laval")

        dialog.type("")

        assertEquals(emptyList<String>(), dialog.rows())
        assertEquals(View.GONE, dialog.spinner().visibility)
        assertEquals(View.GONE, dialog.notice().visibility)
    }

    @Test
    fun aSecondSearchShowsOnlyItsOwnResults() {
        val release = CountDownLatch(1)
        val firstAnswered = CountDownLatch(1)
        geocoder.held["Laval"] = release
        geocoder.answered["Laval"] = firstAnswered
        val dialog = openSearch()
        dialog.type("Laval")
        endTypingPause()
        await("the first request") { "Laval" in geocoder.asked }

        dialog.search("Gatineau")
        release.countDown()
        assertTrue(firstAnswered.await(10, TimeUnit.SECONDS))
        // Time for the late answer to reach the main thread, so that a dialog that takes it shows it.
        repeat(100) {
            idle()
            Thread.sleep(5)
        }

        assertEquals(listOf("Gatineau City | Quebec, Canada"), dialog.rows())
    }

    @Test
    fun theKeyboardSearchKeySearches() {
        val dialog = openSearch()
        val box = dialog.findViewById<EditText>(R.id.etSearchLocation)
        box.setText("Laval")

        box.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        endTypingPause()
        await("results") { dialog.spinner().visibility == View.GONE }

        assertEquals(listOf("Laval City | Quebec, Canada"), dialog.rows())
        assertEquals(listOf("Laval"), geocoder.asked)
    }

    @Test
    fun choosingAResultHandsItToTheCallerWithDoubleCoordinates() {
        val dialog = openSearch()
        dialog.search("Laval")

        dialog.tapFirstResult()

        val place = selected.single()
        assertEquals("Laval City", place.name)
        // Delta 0.0: the value in the canned answer must arrive with every digit.
        assertEquals(45.50884012345678, place.latitude, 0.0)
        assertEquals(-73.58781012345678, place.longitude, 0.0)
        assertEquals(216.5, place.elevationMeters, 0.0)
        val saved = LocationPreferences(activity).getLastUsedLocation()
        assertEquals("Laval City", saved.name)
        assertEquals(45.50884012345678, saved.latitude, 0.0)
        assertEquals(-73.58781012345678, saved.longitude, 0.0)
        assertFalse(dialog.isShowing)
    }

    @Test
    fun choosingTheDefaultPlaceSavesItAndLeavesTheScreenAlone() {
        preferences.saveLastUsedLocation(LocationPreferences.DEFAULT_HALIFAX)
        val dialog = openSearch(forDefault = true)
        dialog.search("Laval")

        dialog.tapFirstResult()

        assertEquals(LocationPreferences.STARTUP_FIXED_DEFAULT, preferences.getStartupMode())
        assertEquals(45.50884012345678, preferences.getFixedDefaultLocation().latitude, 0.0)
        assertEquals("Halifax", preferences.getLastUsedLocation().name)
        assertEquals("The shown tab must not change", emptyList<LocationItem>(), selected)
        assertEquals("Default startup location set to Laval City", ShadowToast.getTextOfLatestToast())
        assertFalse(dialog.isShowing)
    }

    @Test
    fun closeLeavesEverythingAsItWas() {
        val dialog = openSearch()

        dialog.findViewById<View>(R.id.btnCloseDialog).performClick()
        idle()

        assertFalse(dialog.isShowing)
        assertEquals(emptyList<LocationItem>(), selected)
    }

    @Test
    fun anAnswerAfterTheScreenIsGoneIsDropped() {
        val release = CountDownLatch(1)
        val answered = CountDownLatch(1)
        geocoder.held["Laval"] = release
        geocoder.answered["Laval"] = answered
        val dialog = openSearch()
        dialog.type("Laval")
        endTypingPause()
        await("the request") { "Laval" in geocoder.asked }

        controller.pause().stop().destroy()
        release.countDown()
        assertTrue(answered.await(10, TimeUnit.SECONDS))
        repeat(100) {
            idle()
            Thread.sleep(5)
        }

        assertEquals("The destroyed screen was still updated", View.VISIBLE, dialog.spinner().visibility)
    }

    @Test
    fun aClosingScreenOpensNoDialog() {
        activity.finish()

        manager.showSearchLocationDialog { }
        manager.showRecentLocationsDialog { }
        idle()

        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }

    private fun openRecent(forDefault: Boolean = false): Dialog {
        preferences.saveFixedDefaultLocation(LocationPreferences.DEFAULT_OTTAWA)
        preferences.saveLastUsedLocation(LocationPreferences.DEFAULT_HALIFAX)
        manager.showRecentLocationsDialog(isSettingDefaultLocation = forDefault) { selected.add(it) }
        idle()
        return ShadowDialog.getLatestDialog()
    }

    @Test
    fun aRecentPlaceIsHandedToTheCallerAndBecomesTheLastUsed() {
        val dialog = openRecent()

        dialog.window!!.decorView.viewShowing("Ottawa, Ontario, Canada").performClick()
        idle()

        assertEquals(listOf(LocationPreferences.DEFAULT_OTTAWA), selected)
        assertEquals("Ottawa", preferences.getLastUsedLocation().name)
        assertFalse(dialog.isShowing)
    }

    @Test
    fun aRecentPlaceChosenAsDefaultDoesNotChangeTheScreen() {
        val dialog = openRecent(forDefault = true)

        dialog.window!!.decorView.viewShowing("Halifax, Nova Scotia, Canada").performClick()
        idle()

        assertEquals("Halifax", preferences.getFixedDefaultLocation().name)
        assertEquals(LocationPreferences.STARTUP_FIXED_DEFAULT, preferences.getStartupMode())
        assertEquals(emptyList<LocationItem>(), selected)
    }

    @Test
    fun searchForANewCityReplacesTheRecentList() {
        val recent = openRecent()

        recent.findViewById<View>(R.id.btnSearchNewCity).performClick()
        idle()
        val search = ShadowDialog.getLatestDialog()
        search.search("Laval")
        search.tapFirstResult()

        assertFalse(recent.isShowing)
        assertEquals("Laval City", selected.single().name)
    }
}
