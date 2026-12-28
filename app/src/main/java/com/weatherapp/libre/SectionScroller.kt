// Brings the row of a section that opens to the top of the main page, and keeps it there until the user scrolls.
package com.weatherapp.libre

import android.animation.ValueAnimator
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.core.animation.doOnEnd
import androidx.core.widget.NestedScrollView

/**
 * The page of a section can get its list later, and the lists shrink and grow again at a change of place. So the row is
 * looked at after every layout, not only once. Whether the user has scrolled is seen by the position alone, so that it
 * does not matter with what: a finger, a keyboard or a screen reader.
 */
class SectionScroller(private val scroll: NestedScrollView) {

    /** The row that belongs at the top; null when none does. */
    private var held: View? = null

    /** How far below the top of the window [held] was when it was tapped; null once the page was laid out after that. */
    private var tappedAt: Int? = null

    /** Whether [held] was brought to the top. Until then the page glides, after that it jumps, because nothing should move. */
    private var hasArrived = false
    private var putAt = 0
    private var glide: ValueAnimator? = null
    private var glideEnd = 0

    /** On its way to the top of the page, which no change of the page ends. */
    private var isGoingToTop = false

    init {
        scroll.getChildAt(0).addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> afterLayout() }
    }

    /** Call before the pages change: a page above [row] that closes would move the row away from the finger. */
    fun bringToTop(row: View) {
        letGo()
        held = row
        tappedAt = topOf(row) - scroll.scrollY
        hasArrived = false
    }

    /** For a page that is open already, when the phone is turned. */
    fun keepAtTop(row: View) {
        letGo()
        held = row
        tappedAt = null
        hasArrived = true
        putAt = scroll.scrollY
    }

    fun letGo() {
        held = null
        glide?.cancel()
        isGoingToTop = false
    }

    fun goToTop() {
        letGo()
        scroll.scrollTo(0, 0)
    }

    /** As [goToTop], but the page glides as it does to a row. */
    fun glideToTop() {
        if (isGoingToTop) return
        letGo()
        scroll.smoothScrollBy(0, 0) // ends a scroll that goes on after the finger was lifted
        if (scroll.scrollY == 0 || ExpandCollapseHelper.isReducedMotionEnabled(scroll.context)) return scroll.scrollTo(0, 0)
        isGoingToTop = true
        putAt = scroll.scrollY
        glideTo(0)
    }

    /** Whether there was a glide to the top to stop. */
    fun stopOnTheWayToTheTop(): Boolean = isGoingToTop.also { if (it) letGo() }

    /** Whether the page under [row] is what fills the window: the row is at the top, above it, or as near as it gets. */
    fun isAtTop(row: View): Boolean = (held === row && isWherePut()) || (topOf(row) > 0 && scroll.scrollY >= topOf(row))

    private fun afterLayout() {
        val row = held ?: return
        val before = tappedAt
        if (before != null) {
            tappedAt = null
            put(topOf(row) - before)
        } else if (!isWherePut()) {
            letGo()
            return
        }
        moveTo(topOf(row))
    }

    private fun isWherePut(): Boolean = scroll.scrollY == putAt

    private fun put(position: Int) {
        scroll.scrollTo(0, position)
        putAt = scroll.scrollY
    }

    private fun moveTo(top: Int) {
        val end = top.coerceIn(0, lowest())
        val isGliding = glide != null
        if (isGliding && end == glideEnd) return
        glide?.cancel()
        val glides = (isGliding || !hasArrived) && end != scroll.scrollY && !ExpandCollapseHelper.isReducedMotionEnabled(scroll.context)
        hasArrived = end == top
        if (glides) glideTo(end) else put(end)
    }

    private fun glideTo(end: Int) {
        glideEnd = end
        glide = ValueAnimator.ofInt(scroll.scrollY, end).apply {
            duration = ExpandCollapseHelper.EXPAND_COLLAPSE_DURATION_MS
            interpolator = ExpandCollapseHelper.FAST_OUT_SLOW_IN_INTERPOLATOR
            addUpdateListener {
                val position = it.animatedValue as Int
                if (isGoingToTop) put(minOf(position, scroll.scrollY)) else if (isWherePut()) put(position) else letGo()
            }
            doOnEnd {
                glide = null
                isGoingToTop = false
            }
            start()
        }
    }

    /** The scroll position that has [row] at the top of the window. */
    private fun topOf(row: View): Int {
        val place = Rect()
        scroll.offsetDescendantRectToMyCoords(row, place)
        return place.top - scroll.paddingTop
    }

    /** The end of the page. */
    private fun lowest(): Int {
        val content = scroll.getChildAt(0)
        val margins = (content.layoutParams as ViewGroup.MarginLayoutParams).let { it.topMargin + it.bottomMargin }
        return (content.height + margins - (scroll.height - scroll.paddingTop - scroll.paddingBottom)).coerceAtLeast(0)
    }
}
