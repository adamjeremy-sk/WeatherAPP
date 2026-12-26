// Empties the astronomy pages when the place changes, and draws the one that is open.
package com.weatherapp.libre

import android.app.Activity
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.almanac.LunarDayAdapter
import java.time.Instant
import java.time.ZoneId

/** The pages that hide their list and show a text when there is nothing to list. */
private val LISTS_WITH_TEXT = mapOf(
    R.id.rvDarkSkyWindows to R.id.tvDarkSkyEmptyState,
    R.id.rvNightVisPeriods to R.id.tvNightVisEmptyState,
    R.id.rvSolunarDays to R.id.tvSolunarEmptyState
)

private val LUNAR_CONTROLS = listOf(
    R.id.tvInlineLunarWeekTitle, R.id.btnInlineLunarPrevWeek, R.id.btnInlineLunarNextWeek, R.id.btnInlineLunarJumpToToday,
    R.id.btnInlineLunarCache, R.id.btnInlineLunarFilter
)

/** Takes away every time of the place that was shown. [isWaiting]: the zone of the new place is not known yet, and the pages say so. */
fun Activity.emptyAstronomyPages(isWaiting: Boolean) {
    val note = if (isWaiting) getString(R.string.note_waiting_for_forecast) else ""
    for ((listId, textId) in LISTS_WITH_TEXT) {
        findViewById<View>(listId)?.visibility = View.GONE
        findViewById<TextView>(textId)?.apply {
            text = note
            visibility = if (isWaiting) View.VISIBLE else View.GONE
        }
    }

    findViewById<TextView>(R.id.tvInlineSelectedDate)?.text = note
    (findViewById<RecyclerView>(R.id.rvInlineSolarPhases)?.adapter as? SolarPhaseAdapter)?.submitList(emptyList())

    // The buttons of the lunar calendar draw it for the place they were set up for.
    for (id in LUNAR_CONTROLS) findViewById<View>(id)?.setOnClickListener(null)
    findViewById<TextView>(R.id.tvInlineLunarWeekTitle)?.text = note
    (findViewById<RecyclerView>(R.id.rvInlineLunarWeek)?.adapter as? LunarDayAdapter)
        ?.submitData(emptyList(), LocationPreferences(this).getSavedThemeMode(), ZoneId.systemDefault())
}

/** Draws the page that is open; the weather pages are not of the astronomy manager. */
fun AstronomyDisplayManager.updateActivePage(now: Instant = Instant.now()) = when (activeInlineSubTab) {
    InlineSubTab.NATURAL_LIGHT -> updateInlineGoldenHourDisplay(nowInstant = now)
    InlineSubTab.DARK_SKY -> updateDarkSkyDisplay(nowInstant = now)
    InlineSubTab.NIGHT_VISIBILITY -> updateNightVisDisplay(nowInstant = now)
    InlineSubTab.SOLUNAR -> updateSolunarDisplay()
    InlineSubTab.LUNAR_CALENDAR -> updateInlineLunarCalendarDisplay()
    InlineSubTab.CURRENT, InlineSubTab.HOURLY, InlineSubTab.SEVEN_DAY -> Unit
}
