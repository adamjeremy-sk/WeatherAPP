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
        LastGlobe.forget() // of the test before
        // Frames come with the time that a test lets pass, not all at once.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val activity = controller.setup().get()
        page = FrameLayout(activity)
        activity.setContentView(page)
        addGlobe()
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

    /** The picture of what was set last, drawn on the other thread meanwhile; the clock of the test stands still. */
    private fun newest(): Bitmap {
        val nowhere = Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888))
        repeat(1000) {
            view.draw(nowhere)
            if (view.isUpToDate) return picture()!!
            Thread.sleep(5)
            shadowOf(Looper.getMainLooper()).idle()
        }
        throw AssertionError("No new picture in 5 seconds")
    }

    private fun set(place: EarthPoint = regina, name: String = "Regina") {
        view.setColours(BoutiqueThemeEngine.DARK_PALETTE.globe)
        view.setPlace(place, name)
        view.setMoment(moment)
    }

    private fun showRegina() {
        set()
        await { picture() != null }
        newest()
    }

    private fun addGlobe() {
        view = GlobeView(controller.get())
        page.addView(view, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun resize(width: Int) {
        view.layoutParams = view.layoutParams.apply { this.width = width }
        passMillis(100)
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
        repeat(3) { passMillis(16) } // the frames that the page has for itself
        var millis = 48L
        val pictures = ArrayList<Bitmap>()
        while (view.isTurning && millis < 5000) {
            passMillis(100)
            millis += 100
            pictures += newest()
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
        val there = newest()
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
            assertTrue("Never empty on the way", picture() != null)
            val now = newest()
            assertFalse("Hour $hour", now.sameAs(last))
            last = now
        }
        shadowOf(Looper.getMainLooper()).idle()
        view.setMoment(moment)
        assertTrue(picture() != null)
    }

    /** A jump of a week: the old picture for a moment, then the new one by itself. */
    @Test
    fun aFarMomentComesByItself() {
        showRegina()
        val before = picture()!!
        view.setMoment(moment + 7 * 86_400_000L)
        assertTrue(before.sameAs(picture()))
        await { !before.sameAs(picture()) }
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
        val there = newest()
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
        newest()
        assertFalse("Sanity", view.isTurning || before.sameAs(picture()))
        page.visibility = View.GONE
        view.setPlace(regina, "Regina")
        page.visibility = View.VISIBLE
        passMillis(100)
        hideAndShow()
        assertTrue(before.sameAs(newest()))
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

    /** A page that scrolls and a view that is drawn again for another reason: the one bitmap, and no work on either thread. */
    @Test
    fun drawnAgainWithoutAChangeItWorksOutNothing() {
        showRegina()
        val bitmap = view.shownBitmap!!
        val generation = bitmap.generationId
        val tasks = GlobeThread.taskCount
        repeat(100) {
            view.invalidate()
            picture()
            view.setMoment(moment)
            view.setPlace(regina, "Regina")
            view.setColours(BoutiqueThemeEngine.DARK_PALETTE.globe)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(tasks, GlobeThread.taskCount)
        assertTrue(bitmap === view.shownBitmap && generation == bitmap.generationId)
    }

    /** The next picture is made in the other bitmap; the one that the screen has is left alone until the view has drawn the new one. */
    @Test
    fun aPictureOnTheScreenIsNeverPaintedOn() {
        showRegina()
        val bitmaps = mutableSetOf<Bitmap>()
        for (step in 1..30) {
            val onScreen = view.shownBitmap!!
            val asItWas = onScreen.copy(Bitmap.Config.ARGB_8888, false)
            view.setMoment(moment + step * 600_000L)
            await { view.shownBitmap !== onScreen }
            bitmaps += view.shownBitmap!!
            view.setMoment(moment + step * 600_000L + 300_000L) // waits until the new one was drawn
            passMillis(16)
            Thread.sleep(20)
            assertTrue("Step $step", onScreen.sameAs(asItWas))
            newest()
            bitmaps += view.shownBitmap!!
        }
        assertEquals("Two take turns", 2, bitmaps.size)
    }

    /** From where it is, and without a jump back. */
    @Test
    fun anotherPlaceInTheMiddleOfATurn() {
        set(EarthPoint(48.85, 2.35), "Paris")
        await { picture() != null }
        val paris = newest()
        view.setPlace(regina, "Regina")
        passMillis(2000)
        newest()
        view.setPlace(sydney, "Sydney")
        passMillis(500)
        val onTheWay = newest()
        view.setPlace(EarthPoint(48.85, 2.35), "Paris")
        assertTrue("It stays until the new turn begins", view.isTurning && onTheWay.sameAs(picture()))
        passMillis(2000)
        assertFalse(view.isTurning)
        assertTrue(paris.sameAs(newest()))
    }

    /** The turn does not begin in the frame in which the page is laid out for the new place. */
    @Test
    fun theTurnWaitsForThePage() {
        showRegina()
        val before = picture()!!
        view.setPlace(sydney, "Sydney")
        val tasks = GlobeThread.taskCount
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        assertTrue(view.isTurning && before.sameAs(picture()))
        assertEquals(tasks, GlobeThread.taskCount)
    }

    @Test
    fun atANewSizeTheOldPictureServes() {
        showRegina()
        val large = picture()!!
        resize(400)
        assertEquals(400, view.width)
        assertTrue("Never empty on the way", picture() != null)
        assertFalse(large.sameAs(newest()))
        val tasks = GlobeThread.taskCount
        resize(800)
        assertTrue("Never empty on the way", picture() != null)
        assertTrue(large.sameAs(newest()))
        assertEquals("One picture, and no new painter", tasks + 1, GlobeThread.taskCount)
    }

    /** As when Android builds the screen again for another theme or language. */
    @Test
    fun aNewViewShowsTheLastPictureAtOnce() {
        showRegina()
        val before = picture()!!
        page.removeAllViews()
        addGlobe()
        passMillis(16)
        set()
        assertTrue(before.sameAs(picture()))
        await { view.isUpToDate || picture() == null }
        assertTrue(before.sameAs(picture()))
    }

    /**
     * Android may leave the old screen in the window until the new one is drawn. The new globe has its picture all the same, and does not
     * draw on it while the old one shows it. When the old one comes to the front again, as under a second screen, it goes on.
     */
    @Test
    fun aNewViewBesideTheOldOne() {
        showRegina()
        val before = picture()!!
        val old = view
        val onOld = old.shownBitmap!!
        addGlobe()
        passMillis(16)
        set()
        assertTrue(before.sameAs(picture()))
        for (step in 1..4) {
            view.setMoment(moment + step * 3_600_000L)
            newest()
        }
        assertTrue(onOld === old.shownBitmap)
        val asItWas = Bitmap.createBitmap(old.width, old.height, Bitmap.Config.ARGB_8888).also { old.draw(Canvas(it)) }
        assertTrue(before.sameAs(asItWas))

        view.visibility = View.GONE
        old.visibility = View.GONE
        view = old
        view.visibility = View.VISIBLE
        view.setMoment(moment + 3_600_000L)
        assertFalse(before.sameAs(newest()))
    }

    /** The picture of another place is no picture of this one. */
    @Test
    fun aNewViewOfAnotherPlaceDoesNotShowTheLastPicture() {
        showRegina()
        page.removeAllViews()
        addGlobe()
        passMillis(16)
        set(sydney, "Sydney")
        assertEquals(null, picture())
        await { picture() != null }
    }

    /** In the middle of a picture and in the middle of a turn. */
    @Test
    fun itCanGoAtAnyTime() {
        showRegina()
        val before = picture()!!
        for (millis in listOf(0L, 16L, 48L, 300L)) {
            view.setPlace(sydney, "Sydney")
            passMillis(millis)
            view.setMoment(view.epochMillis + 3_600_000)
            page.removeAllViews()
            passMillis(2000)
            assertFalse(view.isTurning)
            addGlobe()
            showRegina()
            assertTrue("$millis ms", before.sameAs(newest()))
        }
    }
}
