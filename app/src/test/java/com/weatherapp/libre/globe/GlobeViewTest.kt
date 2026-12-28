// The globe as a view: it comes by itself, turns to a new place or is there at once, and does nothing while it cannot be seen.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import com.weatherapp.libre.ThemedTestActivity
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobeViewTest {

    private val controller = Robolectric.buildActivity(ThemedTestActivity::class.java)
    private lateinit var view: GlobeView
    private lateinit var page: FrameLayout

    private val regina = EarthPoint(50.45, -104.62)
    private val sydney = EarthPoint(-33.87, 151.21)
    private val moment = Instant.parse("2026-12-27T19:00:00Z").toEpochMilli()

    @Before
    fun setUp() {
        animations(true)
        // Frames come with the time that a test lets pass, not all at once.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val activity = controller.setup().get()
        view = GlobeView(activity)
        page = FrameLayout(activity).apply { addView(view, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT) }
        activity.setContentView(page)
        passMillis(100)
    }

    @After
    fun tearDown() {
        controller.pause().stop().destroy()
        animations(true)
    }

    private fun animations(areOn: Boolean) {
        Settings.Global.putFloat(org.robolectric.RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, if (areOn) 1f else 0f)
    }

    /** What the view shows now, or null while it is empty. */
    private fun picture(): Bitmap? {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap.takeIf { it.getPixel(it.width / 2, it.height / 2) != 0 }
    }

    /** Gives the work off the main thread its time, until [isDone]. */
    private fun await(isDone: () -> Boolean) {
        repeat(200) {
            passMillis(16)
            if (isDone()) return
            Thread.sleep(20)
        }
        throw AssertionError("Not done in 4 seconds")
    }

    private fun showRegina() {
        view.setColours(BoutiqueThemeEngine.DARK_PALETTE.globe)
        view.setPlace(regina, "Regina")
        view.setMoment(moment)
        await { picture() != null }
    }

    /** In steps of some frames, as time passes on a phone. */
    private fun passMillis(millis: Long) {
        for (step in 0 until millis step 100) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(100, millis - step)))
    }

    @Test
    fun itIsAsWideAsThePageAndNotTooHigh() {
        assertEquals(800, view.width)
        assertEquals(720, view.height)
    }

    @Test
    fun theFirstPlaceIsSimplyThere() {
        showRegina()
        assertFalse(view.isTurning)
        val before = picture()!!
        passMillis(2000)
        assertTrue(before.sameAs(picture()))
    }

    @Test
    fun itTurnsToANewPlaceInAboutASecond() {
        showRegina()
        val start = picture()!!
        view.setPlace(sydney, "Sydney")
        assertTrue(view.isTurning)
        var millis = 0L
        val pictures = ArrayList<Bitmap>()
        while (view.isTurning && millis < 5000) {
            passMillis(100)
            millis += 100
            pictures += picture()!!
        }
        assertTrue("$millis ms", millis in 1000..1300)
        // It never stands still on the way, and where it ends it is as if it had always been there.
        (listOf(start) + pictures).zipWithNext { before, after -> assertFalse(before.sameAs(after)) }
        val end = pictures.last()
        passMillis(1000)
        assertTrue(end.sameAs(picture()))
    }

    @Test
    fun withReducedMotionItIsThereAtOnce() {
        showRegina()
        val start = picture()!!
        animations(false)
        view.setPlace(sydney, "Sydney")
        assertFalse(view.isTurning)
        val there = picture()!!
        assertFalse(there.sameAs(start))
        passMillis(2000)
        assertTrue(there.sameAs(picture()))
    }

    @Test
    fun anyMomentOfTheNextDayCanBeShownAtOnce() {
        showRegina()
        var last = picture()!!
        for (hour in 1..24) {
            view.setMoment(moment + hour * 3_600_000L)
            val now = picture()!!
            assertFalse("Hour $hour", now.sameAs(last))
            last = now
        }
        shadowOf(Looper.getMainLooper()).idle()
        view.setMoment(moment)
        assertTrue(picture() != null)
    }

    /** A jump of a week: empty for a moment, then there by itself. */
    @Test
    fun aFarMomentComesByItself() {
        showRegina()
        view.setMoment(moment + 7 * 86_400_000L)
        await { picture() != null }
    }

    @Test
    fun whileItCannotBeSeenItReadsNothing() {
        page.visibility = View.GONE
        view.setColours(BoutiqueThemeEngine.DARK_PALETTE.globe)
        view.setPlace(regina, "Regina")
        view.setMoment(moment)
        Thread.sleep(300)
        passMillis(1000)
        assertEquals(null, picture())

        page.visibility = View.VISIBLE
        await { picture() != null }
    }

    @Test
    fun aTurnEndsWhenItIsHidden() {
        showRegina()
        view.setPlace(sydney, "Sydney")
        passMillis(200)
        page.visibility = View.GONE
        assertFalse(view.isTurning)
        page.visibility = View.VISIBLE
        val there = picture()!!
        passMillis(2000)
        assertTrue(there.sameAs(picture()))
    }

    private fun hideAndShow() {
        page.visibility = View.GONE
        passMillis(100)
        page.visibility = View.VISIBLE
        passMillis(100)
    }

    /** An animator that is ended without having started runs to its end first: that turned the globe to the North Pole. */
    @Test
    fun hiddenAndShownAgainItIsAsBefore() {
        showRegina()
        val before = picture()!!
        repeat(2) {
            hideAndShow()
            await { picture() != null }
            assertTrue(before.sameAs(picture()))
        }
    }

    /** The turn to Sydney is over; it must not come back when the globe is hidden for the second time. */
    @Test
    fun anOldTurnDoesNotComeBack() {
        showRegina()
        val before = picture()!!
        view.setPlace(sydney, "Sydney")
        passMillis(2000)
        assertFalse("Sanity", view.isTurning || before.sameAs(picture()))
        page.visibility = View.GONE
        view.setPlace(regina, "Regina")
        page.visibility = View.VISIBLE
        passMillis(100)
        hideAndShow()
        await { picture() != null }
        assertTrue(before.sameAs(picture()))
    }

    /** The first picture and every return: what is heavy is not worked out while the screen is drawn. */
    @Test
    fun drawingNeverMakesThePainter() {
        view.setColours(BoutiqueThemeEngine.DARK_PALETTE.globe)
        view.setPlace(regina, "Regina")
        view.setMoment(moment)
        await {
            val hadPicture = view.hasPicture
            val isDrawn = picture() != null
            assertTrue("Made while it was drawn", hadPicture == view.hasPicture && (hadPicture || !isDrawn))
            isDrawn
        }
        page.visibility = View.GONE
        passMillis(100)
        page.visibility = View.VISIBLE
        val hadPicture = view.hasPicture
        assertEquals("At a return", hadPicture, picture() != null)
        assertTrue("A return shows the globe at once", hadPicture)
    }

    @Test
    fun aNewThemeChangesTheColours() {
        showRegina()
        val dark = picture()!!
        view.setColours(BoutiqueThemeEngine.JADE_PALETTE.globe)
        assertTrue("Never empty on the way", picture() != null)
        await { !dark.sameAs(picture()) }
    }
}
