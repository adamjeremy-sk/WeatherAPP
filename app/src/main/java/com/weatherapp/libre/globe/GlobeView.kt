// The globe as a view: it holds the place, the moment and the theme, turns to a new place, and has everything heavy worked out off the main thread.
package com.weatherapp.libre.globe

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.PathInterpolator
import com.weatherapp.libre.ExpandCollapseHelper
import com.weatherapp.theme.GlobeColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The owner gives it [setColours], [setPlace] and [setMoment], the last once a minute or for each picture of a played day. The pictures
 * are made on another thread ([GlobeDrawer]); until a new one is there the last one stays, also at another size, and before the first
 * one it is empty. While it cannot be seen it works out nothing.
 */
class GlobeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private var colours: GlobeColors? = null
    internal var place: EarthPoint? = null
        private set
    internal var name = ""
        private set
    internal var epochMillis = 0L
        private set
    private var hasMoment = false

    private var map: GlobeMap? = null
    private var tracks: SkyTracks? = null

    /** What a painter is made for. */
    private data class PainterLook(val colours: GlobeColors, val side: Int)

    /** The one in use at the end, before it the one of the size before: a phone that was turned is often turned back. */
    private val painters = ArrayDeque<Pair<PainterLook, GlobePainter>>()

    private var scope: CoroutineScope? = null
    private var reading: Job? = null
    private var drawer: GlobeDrawer? = null

    /** What is to be seen now. */
    private val scene = GlobeScene()
    private val box = Rect()
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)

    private val view = GlobeOrientation()
    private val start = GlobeOrientation()
    private val goal = GlobeOrientation()
    private val turn = GlobeTurn()

    private val turning = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = TURN_MILLIS
        interpolator = PathInterpolator(0.45f, 0f, 0.15f, 1f)
        addUpdateListener {
            isMoving = it.animatedFraction < 1f
            if (isMoving) turn.at((it.animatedValue as Float).toDouble(), view) else view.copyFrom(goal)
            askForPicture()
        }
    }
    private var isMoving = false

    /** A new place has the page laid out in the next frame, which takes long; the turn begins in the frame after it. */
    private var framesUntilTurn = 0
    private val beginTurn: Runnable = Runnable {
        if (--framesUntilTurn > 0) waitAFrame() else turning.start()
    }

    private fun waitAFrame() = postOnAnimation(beginTurn)

    /** Whether it has a picture to show. */
    internal val hasPicture: Boolean get() = drawer?.shown != null

    /** Whether the globe is on its way to another place, or about to be. */
    val isTurning: Boolean get() = framesUntilTurn > 0 || turning.isStarted

    /** Whether the picture that was drawn last shows the place, the moment and the colours that were set last, turned as it is now. */
    internal val isUpToDate: Boolean get() = framesUntilTurn == 0 && fillScene() && drawer?.hasDrawn(scene) == true

    /** The bitmap that the view shows. */
    internal val shownBitmap: Bitmap? get() = drawer?.shown?.bitmap

    fun setColours(colours: GlobeColors) {
        if (colours == this.colours) return
        this.colours = colours
        prepare() // until then the old colours
    }

    /** Pins [place], with its short [name]. From an earlier place the globe turns there; the first one is simply in the middle. */
    fun setPlace(place: EarthPoint, name: String) {
        val before = this.place
        if (place == before && name == this.name) return
        this.place = place
        this.name = name
        if (place != before) {
            stopTurn()
            goal.centerOn(place)
            if (before == null || !hasPicture || !isShown || ExpandCollapseHelper.isReducedMotionEnabled(context)) {
                view.copyFrom(goal)
            } else {
                start.copyFrom(view)
                turn.set(start, goal)
                framesUntilTurn = 2
                waitAFrame()
            }
        }
        if (before == null) drawer?.run { if (shown?.place != place) shown = null } // kept from another screen
        invalidate()
        askForPicture()
    }

    private fun stopTurn() {
        removeCallbacks(beginTurn)
        framesUntilTurn = 0
        turning.cancel()
        isMoving = false
    }

    private fun endTurn() {
        stopTurn()
        view.copyFrom(goal)
    }

    /** Shows the light, the Sun and the Moon of the moment [epochMillis]. */
    fun setMoment(epochMillis: Long) {
        if (hasMoment && epochMillis == this.epochMillis) return
        if (!hasMoment) invalidate()
        hasMoment = true
        this.epochMillis = epochMillis
        prepare()
        askForPicture()
    }

    /** Reads what is missing. New ways of the Sun and the Moon are worked out while the old ones still serve, also in the middle of a played day. */
    private fun prepare() {
        val scope = scope ?: return
        if (reading?.isActive == true || !isShown) return
        val needsMap = map == null
        val moment = epochMillis
        val needsTracks = hasMoment && tracks?.coversDayAround(moment) != true
        val look = wantedLook()?.takeIf { painter() == null }
        if (!needsMap && !needsTracks && look == null) return
        reading = scope.launch {
            val map = map ?: GlobeMapStore.OF_THE_APP.map(context.applicationContext.assets).also { map = it }
            if (needsTracks) tracks = withContext(Dispatchers.Default) { SkyTracks.around(moment) }
            if (look != null) addPainter(look, withContext(GlobeThread.dispatcher) { GlobePainter(map, look.colours, look.side, look.side) })
            reading = null
            askForPicture()
            prepare() // the moment or the size may have changed meanwhile
        }
    }

    private fun wantedLook(): PainterLook? = colours?.takeIf { width > 0 && height > 0 }?.let { PainterLook(it, minOf(width, height)) }

    /** The painter for the size and the colours that the view has now; null while there is none. */
    private fun painter(): GlobePainter? {
        val (look, painter) = painters.lastOrNull() ?: return null
        if (look.colours === colours && look.side == minOf(width, height)) return painter
        val other = painters.first()
        if (other.first != wantedLook()) return null
        painters.remove(other)
        painters.addLast(other)
        return other.second
    }

    private fun addPainter(look: PainterLook, painter: GlobePainter) {
        val old = painters.filter { it.first.colours != look.colours } + painters.filter { it.first.colours == look.colours }.dropLast(1)
        painters.removeAll(old)
        recycle(old)
        painters.addLast(look to painter)
    }

    /** After the pictures that they still work on. */
    private fun recycle(painters: List<Pair<PainterLook, GlobePainter>>) {
        for ((_, painter) in painters) GlobeThread.execute(painter::recycle)
    }

    private fun askForPicture() {
        if (framesUntilTurn > 0 || !isShown || !fillScene()) return
        val tracks = tracks?.takeIf { it.covers(epochMillis) } ?: return
        drawer?.ask(scene, tracks)
    }

    private fun fillScene(): Boolean {
        scene.painter = painter() ?: return false
        scene.place = place ?: return false
        scene.name = name
        scene.letterSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, NAME_SP, resources.displayMetrics)
        scene.epochMillis = epochMillis
        scene.isMoving = isMoving
        scene.view.copyFrom(view)
        return hasMoment
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mostDp = minOf(MOST_HEIGHT_DP, resources.configuration.screenHeightDp * MOST_OF_THE_SCREEN)
        val most = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, mostDp, resources.displayMetrics).toInt()
        val width = getDefaultSize(most, widthMeasureSpec)
        setMeasuredDimension(width, resolveSize(minOf(width, most), heightMeasureSpec))
    }

    /** One bitmap and nothing else, so that a page that scrolls has no work with it. */
    override fun onDraw(canvas: Canvas) {
        val drawer = drawer ?: return
        val picture = drawer.shown ?: return
        if (place == null || !hasMoment) return
        val side = minOf(width, height)
        box.set(0, 0, side, side)
        box.offset(width / 2 - side / 2, height / 2 - side / 2) // whole pixels, so that a picture of this size stays sharp
        canvas.drawBitmap(picture.bitmap, null, box, smooth)
        drawer.drawn()
        askForPicture()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        prepare()
        askForPicture()
    }

    /** The height depends on that of the window, also where the width stays the same. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        requestLayout()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        drawer = LastGlobe.follow(place, ::invalidate)
        prepare()
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        reading = null
        endTurn()
        drawer?.let(LastGlobe::leave)
        drawer = null
        recycle(painters)
        painters.clear()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) {
            if (drawer?.isClosed == true) drawer = LastGlobe.follow(place, ::invalidate) // a second screen had come over this one
            prepare()
            askForPicture()
        } else {
            endTurn()
        }
    }

    private companion object {
        const val TURN_MILLIS = 1100L
        const val MOST_HEIGHT_DP = 360f

        /** On a phone that lies on its side the temperature is to be seen with the globe. */
        const val MOST_OF_THE_SCREEN = 0.6f
        const val NAME_SP = 14f
    }
}
