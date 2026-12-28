// "Play the day" on the front page: the button and the bar under the globe, and what the clock, the globe and the weather show while it is not now.
package com.weatherapp.libre

import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.weatherapp.libre.databinding.ActivityMainBinding
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** [dayAt] works out the day of a moment at the place, with its Sun. [showNow] draws the present again. */
class PlayDay(
    private val binding: ActivityMainBinding,
    private val clock: PlaceClock,
    private val card: TodayCard,
    private val dayAt: (Instant) -> DayForecast?,
    private val showNow: () -> Unit
) {

    private val controls = binding.sectionPlayDay
    private val player = DayPlayer(controls.root) { if (isNow) comeBack() else showMoment() }

    private var place: LocationItem? = null
    private var zone: ZoneId? = null
    private var hours: List<HourlyForecast> = emptyList()
    private val days = mutableMapOf<LocalDate, DayForecast?>()

    /** What the texts show, so that each is written only when it changes. */
    private var shownMillis: Long? = null
    private var shownHour: Instant? = null

    /** While a finger moves the bar, nothing else does. */
    private var isBarHeld = false

    /** Whether the page shows the present, which others then keep up to date. */
    val isNow: Boolean get() = player.isNow

    init {
        controls.barDay.max = DayPlayer.DAY_MINUTES
        controls.barDay.keyProgressIncrement = STEP_OF_A_KEY
        ViewCompat.setAccessibilityDelegate(controls.barDay, HourByHour())
        controls.btnPlayDay.setOnClickListener { if (player.state == DayPlayer.State.PLAYING) player.pause() else player.play() }
        controls.btnDayNow.setOnClickListener { player.backToNow() }
        controls.barDay.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) player.moveTo(progress)
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                isBarHeld = true
                player.pause()
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                isBarHeld = false
                showControls()
            }
        })
        showControls()
    }

    /** Another place or another forecast: the page is at now again, and the caller draws it. */
    fun startWith(place: LocationItem, zone: ZoneId?, response: WeatherResponse?) {
        this.place = place
        this.zone = zone
        hours = response?.let(HourlyMapper::mapHourly).orEmpty()
        days.clear()
        player.reset()
        forgetShown()
    }

    /** When the app goes to the back. */
    fun leave() = player.backToNow()

    private fun forgetShown() {
        shownMillis = null
        shownHour = null
        showControls()
    }

    private fun comeBack() {
        forgetShown()
        showNow()
    }

    private fun showMoment() {
        showControls()
        binding.globe.setMoment(player.momentMillis)
        if (player.shownMillis == shownMillis) return
        shownMillis = player.shownMillis
        val place = place ?: return
        val moment = Instant.ofEpochMilli(player.shownMillis)
        val hour = hours.hourAt(moment)
        clock.show(place.name, zone, moment, isForecast = hour != null)
        sayOnTheBar(zone?.let { clock.inWords(it, moment) } ?: shortDuration(controls.root.context, player.minutes))

        // The hour of the clock at the place, also where the forecast has none
        val hourOfClock = hour?.time ?: zone?.let { moment.atZone(it).withMinute(0).toInstant() }
        if (hourOfClock != null && hourOfClock == shownHour) return card.showMinute(moment)
        shownHour = hourOfClock
        val day = zone?.let { days.getOrPut(moment.atZone(it).toLocalDate()) { dayAt(moment) } }
        card.showHour(hour, day, place, zone, moment)
    }

    private fun showControls() {
        val isPlaying = player.state == DayPlayer.State.PLAYING
        controls.btnPlayDay.setText(if (isPlaying) R.string.btn_pause else R.string.btn_play_day)
        controls.btnPlayDay.setIconResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        controls.btnDayNow.visibility = if (isNow) View.INVISIBLE else View.VISIBLE
        if (!isBarHeld) controls.barDay.progress = player.minutes
        if (isNow) sayOnTheBar(controls.root.context.getString(R.string.label_now))
    }

    /** What a screen reader says of the place of the bar, instead of a percentage. */
    private fun sayOnTheBar(text: String) {
        if (ViewCompat.getStateDescription(controls.barDay) != text) ViewCompat.setStateDescription(controls.barDay, text)
    }

    /** A swipe of a screen reader moves the bar by an hour. */
    private inner class HourByHour : AccessibilityDelegateCompat() {
        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
            val step = when (action) {
                AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD -> STEP_OF_A_KEY
                AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD -> -STEP_OF_A_KEY
                else -> return super.performAccessibilityAction(host, action, args)
            }
            if (isNow && step < 0) return false
            player.moveTo(player.minutes + step)
            return true
        }
    }

    private companion object {
        const val STEP_OF_A_KEY = 60
    }
}
