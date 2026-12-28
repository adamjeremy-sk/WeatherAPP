// Draws the ground of the globe pixel by pixel: sea and land in the light that the Sun gives there, the city lights, and the air around.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.weatherapp.theme.GlobeColors
import java.nio.IntBuffer
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The globe with [radius] pixels, in a bitmap a little larger for the air. All that depends on the size alone is worked out here once,
 * for a quarter of the picture: the other three are its mirror images. [light] then allocates nothing.
 */
internal class EarthSurface(map: GlobeMap, private val radius: Int, private val colours: GlobeColors) {

    /** Half the side of the square, even, so that the rows of the mask have no padding. */
    private val half = (ceil(radius * AIR_REACH).toInt() + 2) / 2 * 2
    private val side = 2 * half

    val bitmap: Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)

    private val pixels = IntArray(side * side)
    private val buffer = IntBuffer.wrap(pixels)
    private val mask = LandMask(map, side, radius.toFloat())
    private val cities = CityLights(map.cities, radius.toFloat())
    private val ground = GroundColours(colours)
    private val air = pixelOf(colours.air)

    /** How far each point of the globe stands out towards the eye, in radii, and how many pixels of each row lie wholly on the globe. */
    private val depth = FloatArray(half * half)
    private val inside = IntArray(half)

    /** The pixels on the edge and in the air: where, the direction from the middle, and from 0 to 256 how much of each is globe and air. */
    private val rim: Rim

    private class Rim(size: Int) {
        val column = IntArray(size)
        val row = IntArray(size)
        val x = FloatArray(size)
        val y = FloatArray(size)
        val globe = IntArray(size)
        val air = IntArray(size)
    }

    init {
        val rimPixels = ArrayList<IntArray>()
        for (row in 0 until half) for (column in 0 until half) {
            val x = (column + 0.5f) / radius
            val y = (row + 0.5f) / radius
            val distance = hypot(x, y)
            depth[row * half + column] = sqrt((1 - distance * distance).coerceAtLeast(0f))
            if ((1 - distance) * radius >= 0.5f) {
                inside[row] = column + 1
            } else if (distance < AIR_REACH) {
                rimPixels += intArrayOf(column, row)
            }
        }
        rim = Rim(rimPixels.size)
        rimPixels.forEachIndexed { i, (column, row) ->
            val x = (column + 0.5f) / radius
            val y = (row + 0.5f) / radius
            val distance = hypot(x, y)
            rim.column[i] = column
            rim.row[i] = row
            rim.x[i] = x / distance
            rim.y[i] = y / distance
            rim.globe[i] = Math.round((((1 - distance) * radius + 0.5f).coerceIn(0f, 1f)) * 256)
            val height = ((distance - 1) / (AIR_REACH - 1)).coerceIn(0f, 1f)
            rim.air[i] = Math.round((1 - height) * (1 - height) * THICKEST_AIR * 256)
        }
    }

    private val turned = GlobeOrientation()
    private var isTurned = false

    /** Turns the ground, if it is not turned so already; [light] must follow. */
    fun turnTo(view: GlobeOrientation) {
        if (isTurned && turned.isSameAs(view)) return
        turned.copyFrom(view)
        isTurned = true
        mask.turnTo(view)
        cities.turnTo(view)
    }

    /** Draws the ground for the Sun in the direction ([sunX], [sunY], [sunZ]) of the view, a unit vector. */
    fun light(sunX: Float, sunY: Float, sunZ: Float) {
        lightGround(sunX, sunY, sunZ)
        cities.addTo(pixels, side, sunX, sunY, sunZ, colours)
        lightRim(sunX, sunY)
        buffer.rewind()
        bitmap.copyPixelsFromBuffer(buffer)
    }

    /**
     * The sine of the Sun's altitude at a point is the product of the two directions, the Sun's and the point's. This loop is most of the
     * work for a picture, so it asks the tables themselves.
     */
    private fun lightGround(sunX: Float, sunY: Float, sunZ: Float) {
        val cover = mask.cover
        val pixels = pixels
        val depth = depth
        val table = ground.table
        val dark = LightTables.darkness
        val perColumn = sunX / radius
        val perRow = sunY / radius
        for (row in 0 until half) {
            val up = perRow * (row + 0.5f)
            val upperRow = (half - 1 - row) * side + half
            val lowerRow = (half + row) * side + half
            val depthRow = row * half
            for (column in 0 until inside[row]) {
                val right = perColumn * (column + 0.5f)
                val out = sunZ * depth[depthRow + column]
                val upperRight = upperRow + column
                val upperLeft = upperRow - 1 - column
                val lowerRight = lowerRow + column
                val lowerLeft = lowerRow - 1 - column
                pixels[upperRight] = table[GroundColours.landStep(cover[upperRight]) + dark[LightTables.step(out + up + right)]]
                pixels[upperLeft] = table[GroundColours.landStep(cover[upperLeft]) + dark[LightTables.step(out + up - right)]]
                pixels[lowerRight] = table[GroundColours.landStep(cover[lowerRight]) + dark[LightTables.step(out - up + right)]]
                pixels[lowerLeft] = table[GroundColours.landStep(cover[lowerLeft]) + dark[LightTables.step(out - up - right)]]
            }
        }
    }

    private fun lightRim(sunX: Float, sunY: Float) {
        for (i in rim.column.indices) {
            val upperRow = (half - 1 - rim.row[i]) * side + half
            val lowerRow = (half + rim.row[i]) * side + half
            val right = sunX * rim.x[i]
            val up = sunY * rim.y[i]
            lightRimPixel(upperRow + rim.column[i], i, up + right)
            lightRimPixel(upperRow - 1 - rim.column[i], i, up - right)
            lightRimPixel(lowerRow + rim.column[i], i, -up + right)
            lightRimPixel(lowerRow - 1 - rim.column[i], i, -up - right)
        }
    }

    private fun lightRimPixel(at: Int, i: Int, sunSine: Float) {
        val dark = LightTables.darkness[LightTables.step(sunSine)]
        val glow = mixPixels(0, air, rim.air[i] * (GroundColours.DARK_STEPS - dark) / GroundColours.DARK_STEPS)
        pixels[at] = if (rim.globe[i] == 0) glow else mixPixels(glow, ground.at(mask.cover[at], dark), rim.globe[i])
    }

    /** Draws the bitmap with the globe's middle at ([centerX], [centerY]), one pixel for one or enlarged to [size] pixels of radius. */
    fun draw(canvas: Canvas, centerX: Float, centerY: Float, size: Float, paint: Paint) {
        val scale = size / radius
        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, -half.toFloat(), -half.toFloat(), paint)
        canvas.restore()
    }

    fun recycle() {
        bitmap.recycle()
        mask.recycle()
    }

    companion object {
        /** The air ends at this many radii. The real air would be a sixth of that: it is drawn to be seen. */
        const val AIR_REACH = 1.045f
        private const val THICKEST_AIR = 0.62f
    }
}
