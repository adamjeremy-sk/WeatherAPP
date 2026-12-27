// Which pixels of the globe are land: 0 for water to 255 for land, for one view, with smooth coasts.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import java.nio.ByteBuffer

/** A square of [side] pixels, a multiple of four, with the globe of [radius] pixels in its middle. Outside of the globe it holds anything. */
internal class LandMask(map: GlobeMap, private val side: Int, private val radius: Float) {

    val cover = ByteArray(side * side)

    private val land = ShapeProjector(map.land)
    private val lakes = ShapeProjector(map.lakes)
    private val path = Path()
    private val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ALPHA_8)
    private val canvas = Canvas(bitmap)
    private val buffer = ByteBuffer.wrap(cover)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val erase = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    init {
        check(bitmap.rowBytes == side) // [cover] takes the rows without a gap
    }

    fun turnTo(view: GlobeOrientation) {
        bitmap.eraseColor(0)
        draw(land, view, fill)
        draw(lakes, view, erase)
        buffer.rewind()
        bitmap.copyPixelsToBuffer(buffer)
    }

    private fun draw(shapes: ShapeProjector, view: GlobeOrientation, paint: Paint) {
        shapes.project(view)
        shapes.writeTo(path, side / 2f, side / 2f, radius)
        canvas.drawPath(path, paint)
    }

    fun recycle() = bitmap.recycle()
}
