// Draws the whole picture: the globe in its light, the Sun and the Moon with their ways, and the pinned place in the middle.
package com.weatherapp.libre.globe

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.GlobeColors
import kotlin.math.hypot

/** One for each size of a view and theme; it holds some megabytes of pixels until [recycle]. [draw] is for one thread at a time. */
class GlobePainter(map: GlobeMap, private val colours: GlobeColors, width: Int, height: Int) {

    private val frame = GlobeFrame().apply { place(width, height) }
    private val radius = frame.radius

    // On a large screen the ground is drawn with fewer pixels and enlarged: the time for one picture has a limit.
    internal val surface = EarthSurface(map, radius.toInt().coerceAtMost(MOST_SURFACE_RADIUS), colours)
    private val graticule = Graticule()
    private var net = graticule.turnTo(frame.view)
    private val sunPath = SkyPathPainter(
        EarthLight.LIMIT_SINES,
        intArrayOf(colours.sunDay, colours.sunGolden, colours.sunBlue, colours.sunTwilight, colours.sunNight),
        SUN_PATH_WIDTH, taperMillis = 0
    )
    private val moonPath = SkyPathPainter(FloatArray(0), intArrayOf(colours.moonPath), MOON_PATH_WIDTH, taperMillis = MOON_TAPER_MILLIS)
    private val sunPicture = SunPicture(colours)
    private val moonPicture = MoonPicture(colours)
    internal val mark = PlaceMark(colours)
    private val place = FloatArray(3)
    private var pinned = EarthPoint(0.0, 0.0)

    private val sun = Body(GlobeFrame.SUN)
    private val moon = Body(GlobeFrame.MOON)
    private var litShare = 0f
    private var isEclipse = false
    private var isTurned = false

    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val netLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = NET_WIDTH
        color = ColorUtils.setAlphaComponent(colours.air, NET_ALPHA)
    }
    private val edgeLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = EDGE_WIDTH * radius
        color = colours.edge
    }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        val clear = ColorUtils.setAlphaComponent(colours.shadow, 0)
        shader = RadialGradient(
            frame.centerX, frame.centerY, radius,
            intArrayOf(clear, clear, ColorUtils.setAlphaComponent(colours.shadow, SHADE_ALPHA / 4), ColorUtils.setAlphaComponent(colours.shadow, SHADE_ALPHA)),
            floatArrayOf(0f, 0.5f, 0.8f, 1f), Shader.TileMode.CLAMP
        )
    }

    /** The Sun or the Moon at the moment that is drawn: its direction in the view, and its picture. */
    private inner class Body(private val size: Float) {
        private val direction = FloatArray(3)
        var right = 0f
        var up = 0f
        var towardsEye = 0f
        val x: Float get() = frame.skyX(right)
        val y: Float get() = frame.skyY(up)
        val radius: Float get() = size * frame.radius * GlobeFrame.nearness(towardsEye)
        val isBeforeGlobe: Boolean get() = towardsEye > 0 || hypot(right, up) * GlobeFrame.HEIGHT * frame.radius > frame.radius + radius

        fun move(track: SkyTrack, epochMillis: Long) {
            track.directionAt(epochMillis, direction)
            right = frame.view.right(direction, 0)
            up = frame.view.up(direction, 0)
            towardsEye = frame.view.towardsEye(direction, 0)
        }
    }

    /** The place that has the pin, its short [name], and the size of its letters in pixels. */
    fun setPlace(point: EarthPoint, name: String, letterSize: Float) {
        pinned = point
        writeDirection(point.latitudeDegrees, point.longitudeDegrees, place, 0)
        mark.set(name, letterSize, radius)
    }

    /** Works out all that the first picture needs of [view], so that it is drawn as fast as the others. */
    fun prepare(view: GlobeOrientation) {
        turnTo(view)
        surface.light(0f, 0f, 1f)
    }

    private fun turnTo(view: GlobeOrientation) {
        if (isTurned && frame.view.isSameAs(view)) return
        frame.view.copyFrom(view)
        surface.turnTo(view)
        net = graticule.turnTo(view)
        isTurned = true
    }

    /** Draws the globe turned as [view] says at [epochMillis], for which [tracks] must hold the 24 hours around it. */
    fun draw(canvas: Canvas, view: GlobeOrientation, tracks: SkyTracks, epochMillis: Long) {
        turnTo(view)
        sun.move(tracks.sun, epochMillis)
        moon.move(tracks.moon, epochMillis)
        litShare = (1 - (sun.right * moon.right + sun.up * moon.up + sun.towardsEye * moon.towardsEye)) / 2
        isEclipse = litShare < LIT_SHARE_AT_AN_ECLIPSE && isMoonOnSun(pinned, epochMillis)
        surface.light(sun.right, sun.up, sun.towardsEye)

        drawSky(canvas, tracks, epochMillis, inFront = false)
        drawGlobe(canvas)
        drawSky(canvas, tracks, epochMillis, inFront = true)
        drawMark(canvas)
    }

    private fun drawGlobe(canvas: Canvas) {
        surface.draw(canvas, frame.centerX, frame.centerY, radius, picture)
        canvas.save()
        canvas.translate(frame.centerX, frame.centerY)
        canvas.scale(radius, radius)
        canvas.drawPath(net, netLine)
        canvas.restore()
        canvas.drawCircle(frame.centerX, frame.centerY, radius, shade)
        canvas.drawCircle(frame.centerX, frame.centerY, radius, edgeLine)
    }

    /**
     * The two ways and bodies, as far as they are before the globe or behind it. A body behind it that the globe does not touch is drawn
     * with those in front, over their lines. The Sun lies over the Moon: both stand at one height here, and at a new moon the Moon
     * would hide it, as if there were an eclipse. Only at a real one, as the pinned place sees it, the Moon lies on the Sun.
     */
    private fun drawSky(canvas: Canvas, tracks: SkyTracks, epochMillis: Long, inFront: Boolean) {
        moonPath.draw(canvas, frame, tracks.moon, epochMillis, inFront)
        sunPath.draw(canvas, frame, tracks.sun, epochMillis, inFront)
        if (moon.isBeforeGlobe == inFront && !isEclipse) drawMoon(canvas)
        if (sun.isBeforeGlobe == inFront) drawSun(canvas)
        if (moon.isBeforeGlobe == inFront && isEclipse) drawMoon(canvas)
    }

    private fun drawSun(canvas: Canvas) {
        val layer = beginSeeThrough(canvas, sun, SunPicture.GLOW)
        sunPicture.draw(canvas, sun.x, sun.y, sun.radius, sun.towardsEye)
        if (layer) canvas.restore()
    }

    private fun drawMoon(canvas: Canvas) {
        val layer = beginSeeThrough(canvas, moon, 1f)
        moonPicture.draw(canvas, moon.x, moon.y, moon.radius, litShare, sun.x, sun.y)
        if (layer) canvas.restore()
    }

    /** Before the pin a body is half transparent, and fully there again when it has gone on by a little more than its own size. */
    private fun beginSeeThrough(canvas: Canvas, body: Body, reach: Float): Boolean {
        val away = hypot(body.x - frame.centerX, body.y - frame.centerY) / body.radius
        val there = if (body.towardsEye <= 0) 1f else ((away - 1f) / 1.8f).coerceIn(0f, 1f)
        if (there >= 1f) return false
        val r = body.radius * reach + 1
        canvas.saveLayerAlpha(body.x - r, body.y - r, body.x + r, body.y + r, (255 * (SEE_THROUGH + (1 - SEE_THROUGH) * there)).toInt())
        return true
    }

    /** While the globe turns, the new place comes up from the edge. */
    private fun drawMark(canvas: Canvas) {
        if (frame.view.towardsEye(place, 0) < PLACE_COMES_UP) return
        mark.draw(
            canvas, frame.centerX + frame.view.right(place, 0) * radius, frame.centerY - frame.view.up(place, 0) * radius,
            sun.x, sun.y, if (sun.towardsEye > 0) sun.radius else 0f,
            moon.x, moon.y, if (moon.towardsEye > 0) moon.radius else 0f
        )
    }

    fun recycle() = surface.recycle()

    private companion object {
        const val MOST_SURFACE_RADIUS = 480
        const val SUN_PATH_WIDTH = 0.026f
        const val MOON_PATH_WIDTH = 0.0095f
        const val MOON_TAPER_MILLIS = 5_400_000L
        const val NET_WIDTH = 0.004f
        const val NET_ALPHA = 32
        const val EDGE_WIDTH = 0.008f
        const val SHADE_ALPHA = 120
        const val SEE_THROUGH = 0.6f

        /** With 1.7° between them, seen from the middle of the Earth. Farther apart, no place on it sees one before the other. */
        const val LIT_SHARE_AT_AN_ECLIPSE = 0.00022f
        const val PLACE_COMES_UP = 0.35f
    }
}
