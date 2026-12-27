// How long one picture takes and what it allocates, on the computer that runs the tests. The time is printed; only the memory is judged.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import com.sun.management.ThreadMXBean
import com.weatherapp.theme.BoutiqueThemeEngine
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
}
