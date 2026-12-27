// Tests that the crescent of the clear nights is as large as the sun of the day and stands in the middle.
package com.weatherapp.libre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NightMoonIconTest {

    /** Where the drawing has paint, in pixels of a picture with 20 pixels to a unit of the 24 by 24 icon. */
    private fun drawnPart(icon: Int): Rect {
        val size = 24 * 20
        val picture = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val drawable = RuntimeEnvironment.getApplication().getDrawable(icon)!!
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(picture))
        val part = Rect(size, size, 0, 0)
        for (x in 0 until size) {
            for (y in 0 until size) {
                if (Color.alpha(picture.getPixel(x, y)) < 128) continue
                part.set(minOf(part.left, x), minOf(part.top, y), maxOf(part.right, x + 1), maxOf(part.bottom, y + 1))
            }
        }
        return part
    }

    /** About 18 units tall (the sun with its rays is 23) and centred. */
    private fun assertLargeAndCentred(icon: Int) {
        val part = drawnPart(icon)
        assertEquals("height in units of $part", 18.0, part.height() / 20.0, 1.0)
        assertEquals("centre across of $part", 12.0, part.exactCenterX() / 20.0, 0.5)
        assertEquals("centre down of $part", 12.0, part.exactCenterY() / 20.0, 0.5)
    }

    @Test
    fun theClearNight() = assertLargeAndCentred(R.drawable.ic_condition_clear_night)

    @Test
    fun theMainlyClearNight() = assertLargeAndCentred(R.drawable.ic_condition_mainly_clear_night)
}
