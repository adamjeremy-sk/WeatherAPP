// Checks that phones cut nothing off the app icon: all of it lies in the circle every phone shows, and the themed icon has the same outline.
package com.weatherapp.libre.rails

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.appcompat.content.res.AppCompatResources
import com.weatherapp.libre.R
import java.io.File
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppIconTest {
    private val app = RuntimeEnvironment.getApplication()

    private fun drawn(icon: Drawable): Bitmap {
        val picture = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, SIZE, SIZE)
        icon.draw(Canvas(picture))
        System.getenv("ICON_DIR")?.let { folder ->
            File(folder, "icon-${drawnCount++}.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return picture
    }

    /** How far the outermost painted point lies from the middle, in the 108 units of an adaptive icon. */
    private fun reach(picture: Bitmap): Double {
        var farthest = 0.0
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                if (picture.getPixel(x, y) ushr 24 > 127) farthest = maxOf(farthest, hypot(x + 0.5 - SIZE / 2, y + 0.5 - SIZE / 2))
            }
        }
        return farthest * FIELD / SIZE
    }

    @Test
    fun nothingOfTheIconIsCutOff() {
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = AppCompatResources.getDrawable(app, id) as AdaptiveIconDrawable
            assertNotNull(icon.monochrome)
            val colour = reach(drawn(icon.foreground))
            val themed = reach(drawn(icon.monochrome!!))
            assertTrue("the icon reaches to $colour", colour in 30.0..SAFE)
            assertEquals("the themed icon has the same size", colour, themed, 0.1)
        }
    }

    private companion object {
        const val SIZE = 432
        const val FIELD = 108.0

        /** Android shows at least this radius of the 108 units, whatever the shape of the phone's icons. */
        const val SAFE = 33.0
        var drawnCount = 0
    }
}
