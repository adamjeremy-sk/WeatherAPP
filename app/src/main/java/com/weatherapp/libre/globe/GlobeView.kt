// The globe as a view: it holds the place, the moment and the theme, turns to a new place, and has everything heavy worked out off the main thread.
package com.weatherapp.libre.globe

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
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
 * The owner gives it [setColours], [setPlace] and [setMoment], the last once a minute or for each picture of a played day. Until the
 * map and the ways of the Sun and the Moon are there it stays empty. While it cannot be seen it works out nothing; it keeps its last
 * picture, some 5 MB, so that it is there at once when it is seen again.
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
    private var painter: GlobePainter? = null

    /** What a painter is made for. */
    private data class PainterLook(val colours: GlobeColors, val width: Int, val height: Int)

    private var painterLook: PainterLook? = null

    private var scope: CoroutineScope? = null
    private var reading: Job? = null

    private val view = GlobeOrientation()
    private val start = GlobeOrientation()
    private val goal = GlobeOrientation()
    private val turn = GlobeTurn()

    private val turning = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = TURN_MILLIS
        interpolator = PathInterpolator(0.45f, 0f, 0.15f, 1f)
        addUpdateListener {
            turn.at((it.animatedValue as Float).toDouble(), view)
            invalidate()
        }
    }

    /** Whether it holds the pixels of a picture. */
    internal val hasPicture: Boolean get() = painter != null

    /** Whether the globe is on its way to another place. */
    val isTurning: Boolean get() = turning.isStarted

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
        nameThePlace()
        if (place != before) {
            turning.cancel()
            goal.centerOn(place)
            if (before == null || painter == null || !isShown || ExpandCollapseHelper.isReducedMotionEnabled(context)) {
                view.copyFrom(goal)
            } else {
                start.copyFrom(view)
                turn.set(start, goal)
                turning.start()
            }
        }
        invalidate()
    }

    /** Shows the light, the Sun and the Moon of the moment [epochMillis]. */
    fun setMoment(epochMillis: Long) {
        if (hasMoment && epochMillis == this.epochMillis) return
        hasMoment = true
        this.epochMillis = epochMillis
        prepare()
        invalidate()
    }

    /** Reads what is missing. New ways of the Sun and the Moon are worked out while the old ones still serve, also in the middle of a played day. */
    private fun prepare() {
        val scope = scope ?: return
        if (reading?.isActive == true || !isShown) return
        val needsMap = map == null
        val moment = epochMillis
        val needsTracks = hasMoment && tracks?.coversDayAround(moment) != true
        val look = wantedLook()?.takeIf { it != painterLook }
        if (!needsMap && !needsTracks && look == null) return
        reading = scope.launch {
            val map = map ?: GlobeMapStore.OF_THE_APP.map(context.applicationContext.assets).also { map = it }
            if (needsTracks) tracks = withContext(Dispatchers.Default) { SkyTracks.around(moment) }
            if (look != null) makePainter(map, look)
            reading = null
            invalidate()
            prepare() // the moment or the size may have changed meanwhile
        }
    }

    private fun wantedLook(): PainterLook? = colours?.takeIf { width > 0 && height > 0 }?.let { PainterLook(it, width, height) }

    private suspend fun makePainter(map: GlobeMap, look: PainterLook) {
        val turned = GlobeOrientation().apply { copyFrom(view) }
        val made = withContext(Dispatchers.Default) { GlobePainter(map, look.colours, look.width, look.height).apply { prepare(turned) } }
        if (look != wantedLook()) return made.recycle()
        dropPainter()
        painter = made
        painterLook = look
        nameThePlace()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mostDp = minOf(MOST_HEIGHT_DP, resources.configuration.screenHeightDp * MOST_OF_THE_SCREEN)
        val most = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, mostDp, resources.displayMetrics).toInt()
        val width = getDefaultSize(most, widthMeasureSpec)
        setMeasuredDimension(width, resolveSize(minOf(width, most), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val tracks = tracks?.takeIf { it.covers(epochMillis) } ?: return
        if (place == null || !hasMoment) return
        painter?.draw(canvas, view, tracks, epochMillis)
    }

    private fun nameThePlace() {
        val letters = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, NAME_SP, resources.displayMetrics)
        place?.let { painter?.setPlace(it, name, letters) }
    }

    private fun dropPainter() {
        painter?.recycle()
        painter = null
        painterLook = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        dropPainter()
        prepare()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        prepare()
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        reading = null
        turning.cancel()
        dropPainter()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) {
            prepare()
        } else if (turning.isStarted) { // one that does not run would start, and turn the globe to where it was before
            turning.end()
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
