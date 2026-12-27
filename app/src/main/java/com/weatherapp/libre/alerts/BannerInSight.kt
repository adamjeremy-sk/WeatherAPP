// Brings the alert banner of the main page into sight when it has a warning that this screen has not shown yet, and moves nothing for the others.
package com.weatherapp.libre.alerts

import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.Lifecycle
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.SectionScroller
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.databinding.ActivityMainBinding

/** Which warnings were on the screen, by place and by every name of a warning, each with how serious it was then and whether it was quiet. */
class ShownWarnings {

    /** Twice the level, and one more when it was announced: one number for each name, for the state of the screen. */
    private val levels = mutableMapOf<String, LinkedHashMap<String, Int>>()

    /** Whether one of [alerts] was not shown for [place], or was less serious or only quiet when it was. */
    fun hasNew(place: String, alerts: List<DisplayAlert>): Boolean = alerts.any { alert ->
        val shown = alert.names.mapNotNull { levels[place]?.get(it) }
        shown.none { it / 2 >= alert.level } || (!alert.isQuiet && shown.none { it % 2 == 1 })
    }

    fun note(place: String, alerts: List<DisplayAlert>) {
        val ofPlace = levels.getOrPut(place) { LinkedHashMap() }
        for (alert in alerts) for (name in alert.names) {
            ofPlace.remove(name) // so that it stands at the end, with the latest
            ofPlace[name] = alert.level * 2 + if (alert.isQuiet) 0 else 1
        }
        // Never one of these, however many there are: it would be new again in the next minute
        val isNeeded = alerts.flatMap { it.names }.toSet()
        while (ofPlace.size > maxOf(MAX_NAMES, isNeeded.size)) ofPlace.remove(ofPlace.keys.first())
    }

    fun save() = Bundle().apply {
        for ((place, names) in levels) {
            putStringArray(NAMES + place, names.keys.toTypedArray())
            putIntArray(LEVELS + place, names.values.toIntArray())
        }
    }

    fun restore(saved: Bundle) {
        for (key in saved.keySet().filter { it.startsWith(NAMES) }) {
            val place = key.removePrefix(NAMES)
            val names = saved.getStringArray(key).orEmpty()
            levels[place] = LinkedHashMap(names.zip((saved.getIntArray(LEVELS + place) ?: IntArray(0)).toList()).toMap())
        }
    }

    private companion object {
        const val NAMES = "names:"
        const val LEVELS = "levels:"

        /** Android has little room for the state of a screen. */
        const val MAX_NAMES = 200
    }
}

/**
 * [onBanner] and [onTouch] are to be told of every update of the banner and every touch of the page. What was shown is kept
 * with the state of the screen: a turn of the phone does not make a warning new, a new start does.
 */
class BannerInSight(private val activity: ComponentActivity, binding: ActivityMainBinding, private val scroller: SectionScroller) {

    private val banner: View = binding.layoutAlertBanner.root
    private val scroll = binding.scrollMain
    private val shown = ShownWarnings()
    private val note = Runnable { noteIfInSight() }

    private var place = ""
    private var alerts: List<DisplayAlert> = emptyList()

    private var isFingerDown = false

    /** The page is to go to the top when the finger is lifted, although the banner has nothing new: after a tap on a notification. */
    private var isAwaited = false

    init {
        activity.savedStateRegistry.consumeRestoredStateForKey(STATE)?.let(shown::restore)
        activity.savedStateRegistry.registerSavedStateProvider(STATE, shown::save)
        // The banner can come into sight by its layout, by scrolling and when a screen that covers the page closes
        scroll.getChildAt(0).addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> look() }
        scroll.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, _, _, _ -> look() })
        scroll.viewTreeObserver.addOnWindowFocusChangeListener { noteIfInSight() }
    }

    fun onBanner(location: LocationItem, active: List<DisplayAlert>) {
        place = GlobalAlertCache.cacheKey(location)
        alerts = active
        if (hasNew() && !isFingerDown) scroller.glideToTop()
        noteIfInSight()
    }

    /** For the page's own touches, after the page has had them. */
    fun onTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isFingerDown = true
                isAwaited = scroller.stopOnTheWayToTheTop() && !hasNew()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isFingerDown = false
                scroll.post { if (!isFingerDown && (isAwaited || hasNew())) goThere() } // after the click that this touch may be
            }
        }
    }

    /** To the top of the page, where the banner is: at once, or when the finger is lifted. */
    fun goThere() {
        isAwaited = isFingerDown
        if (!isFingerDown) scroller.glideToTop()
    }

    private fun isInFront(): Boolean = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun hasNew(): Boolean = isInFront() && shown.hasNew(place, alerts)

    /** A moment later: while the page is laid out it can be at places where nobody sees it. */
    private fun look() {
        scroll.removeCallbacks(note)
        scroll.post(note)
    }

    private fun noteIfInSight() {
        if (alerts.isNotEmpty() && isInFront() && isInSight()) shown.note(place, alerts)
    }

    /** Whether its first line is on the screen and no other window covers it. At the top of the page nothing more can be done for it. */
    private fun isInSight(): Boolean {
        if (banner.visibility != View.VISIBLE || banner.isLayoutRequested || banner.height == 0 || !banner.hasWindowFocus()) return false
        val top = Rect().also { scroll.offsetDescendantRectToMyCoords(banner, it) }.top
        return scroll.scrollY == 0 || top in scroll.scrollY until scroll.scrollY + scroll.height
    }

    private companion object {
        const val STATE = "shown_warnings"
    }
}
