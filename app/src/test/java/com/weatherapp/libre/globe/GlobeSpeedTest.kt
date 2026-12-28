// How long one picture takes and what it allocates, on the computer that runs the tests. The time is printed; only the memory is judged.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Picture
import android.os.Looper
import android.view.ViewGroup
import com.sun.management.ThreadMXBean
import com.weatherapp.libre.ThemedTestActivity
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.management.ManagementFactory
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobeSpeedTest {

    private val threads = ManagementFactory.getThreadMXBean() as ThreadMXBean

    /** The middle one of the times of [count] runs in milliseconds, after as many to warm up, and the bytes that one run allocates. */
    private fun measure(name: String, count: Int = 200, run: (Int) -> Unit): Long {
        repeat(count) { run(it) }
        val times = LongArray(count)
        val before = threads.getThreadAllocatedBytes(Thread.currentThread().threadId())
        for (i in 0 until count) {
            val start = System.nanoTime()
            run(i)
            times[i] = System.nanoTime() - start
        }
        val bytes = (threads.getThreadAllocatedBytes(Thread.currentThread().threadId()) - before) / count
        times.sort()
        println("GLOBE | %-34s %6.2f ms (9 of 10 within %.2f), %d bytes".format(name, times[count / 2] / 1e6, times[count * 9 / 10] / 1e6, bytes))
        return bytes
    }

    @Test
    fun onePictureOf1080Pixels() {
        val assets = RuntimeEnvironment.getApplication().assets
        measure("reading the map", 10) { GlobeMap.read(assets) }
        val map = GlobeMap.read(assets)
        val start = Instant.parse("2026-12-27T19:00:00Z").toEpochMilli()
        measure("the ways for two and a half days", 20) { SkyTracks.around(start + it) }
        val tracks = SkyTracks.around(start)
        val colours = BoutiqueThemeEngine.DARK_PALETTE.globe
        measure("a new painter", 10) { GlobePainter(map, colours, 1080, 1080).recycle() }

        val painter = GlobePainter(map, colours, 1080, 1080)
        painter.setPlace(EarthPoint(50.45, -104.62), "Regina", 42f)
        val canvas = Canvas(Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888))
        val view = GlobeOrientation().apply { centerOn(EarthPoint(50.45, -104.62)) }

        val playing = measure("a picture of a played day") { painter.draw(canvas, view, tracks, start + it * 432_000L) }
        measure("a picture while the globe turns") {
            view.centerOn(EarthPoint(50.0 - it * 0.4, -104.0 + it))
            painter.draw(canvas, view, tracks, start)
        }
        val light = measure("of that the light on the ground") { painter.surface.light(0.6f, 0f, 0.8f) }
        measure("of that the turned ground") {
            view.centerOn(EarthPoint(50.0 - it * 0.4, -104.0 + it))
            painter.surface.turnTo(view)
        }
        // Robolectric allocates a little for calls into Android; one picture of the ground alone has 2 MB of pixels.
        assertTrue("$light bytes", light < 2_000)
        assertTrue("$playing bytes", playing < 100_000)
    }

    /**
     * What one frame of the globe costs the main thread, before (the painter in onDraw) and after (the view). The canvas is one that notes
     * down what is drawn, as the main thread of a phone does; the drawing itself is another thread's there.
     */
    @Test
    fun theMainThread() {
        val activity = Robolectric.buildActivity(ThemedTestActivity::class.java).setup()
        val colours = BoutiqueThemeEngine.DARK_PALETTE.globe
        val regina = EarthPoint(50.45, -104.62)
        val start = Instant.parse("2026-12-27T19:00:00Z").toEpochMilli()
        val notes = Picture()
        fun note(draw: (Canvas) -> Unit) {
            draw(notes.beginRecording(1080, 1080))
            notes.endRecording()
        }

        val tracks = SkyTracks.around(start)
        val painter = GlobePainter(GlobeMap.read(RuntimeEnvironment.getApplication().assets), colours, 1080, 1080)
        painter.setPlace(regina, "Regina", 42f)
        val turned = GlobeOrientation().apply { centerOn(regina) }
        measure("main thread before, standing") { note { canvas -> painter.draw(canvas, turned, tracks, start) } }
        measure("main thread before, playing") { i -> note { canvas -> painter.draw(canvas, turned, tracks, start + i * 72_000L) } }
        measure("main thread before, turning") { i ->
            turned.centerOn(EarthPoint(50.0 - i * 0.4, -104.0 + i))
            note { canvas -> painter.draw(canvas, turned, tracks, start) }
        }

        LastGlobe.forget()
        val view = GlobeView(activity.get())
        activity.get().setContentView(view, ViewGroup.LayoutParams(1080, 1080))
        view.setColours(colours)
        view.setPlace(regina, "Regina")
        view.setMoment(start)
        fun finishPicture() {
            for (i in 0 until 2000) {
                note(view::draw)
                if (view.isUpToDate) return
                Thread.sleep(1)
                shadowOf(Looper.getMainLooper()).idle()
            }
            throw AssertionError("No picture")
        }
        finishPicture()
        val standing = measure("main thread now, standing") { note(view::draw) }

        // The three parts of a frame that moves: a new moment, the new picture handed over, and the view drawn. The time between them is not counted.
        val times = LongArray(200)
        var bytes = 0L
        val me = Thread.currentThread().threadId()
        for (run in 0 until 2) for (i in times.indices) {
            val allocated = threads.getThreadAllocatedBytes(me)
            val before = System.nanoTime()
            view.setMoment(start + (run * times.size + i + 1) * 72_000L)
            times[i] = System.nanoTime() - before
            bytes += threads.getThreadAllocatedBytes(me) - allocated
            finishPicture()
            val drawnAt = System.nanoTime()
            note(view::draw)
            times[i] += System.nanoTime() - drawnAt
        }
        times.sort()
        println("GLOBE | %-34s %6.2f ms (9 of 10 within %.2f), %d bytes to ask for a picture".format("main thread now, playing or turning", times[100] / 1e6, times[180] / 1e6, bytes / 400))

        val quick = GlobePainter(GlobeMap.read(RuntimeEnvironment.getApplication().assets), colours, 1080, 1080)
        quick.setPlace(regina, "Regina", 42f)
        val canvas = Canvas(Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888))
        measure("other thread, turning") {
            turned.centerOn(EarthPoint(50.0 - it * 0.4, -104.0 + it))
            quick.draw(canvas, turned, tracks, start, isMoving = true)
        }
        measure("of that the turned ground") {
            turned.centerOn(EarthPoint(50.0 - it * 0.4, -104.0 + it))
            quick.quickSurface.turnTo(turned)
        }
        measure("of that the light") { quick.quickSurface.light(0.6f, 0f, 0.8f) }
        activity.pause().stop().destroy()
        assertTrue("$standing bytes", standing < 5_000)
    }
}
