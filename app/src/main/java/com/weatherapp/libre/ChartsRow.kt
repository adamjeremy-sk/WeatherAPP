// The row of the main page that opens the charts: a fact about the forecasts from what the phone holds, and an arrow to another screen.
package com.weatherapp.libre

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.weatherapp.libre.charts.ChartStore
import com.weatherapp.libre.charts.ClosestForecast
import com.weatherapp.libre.charts.screen.ChartWords
import com.weatherapp.libre.charts.screen.ChartsActivity
import com.weatherapp.libre.databinding.ItemSectionRowBinding
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/** It looks like the row of a closed section but is none: it opens a screen, and is not in Organize Menu. No request is made for it. */
class ChartsRow(private val activity: AppCompatActivity, list: LinearLayout, button: AccessibilityDelegateCompat) {

    private val row = ItemSectionRowBinding.inflate(activity.layoutInflater, list, false)
    private var shown: Pair<LocationItem, WeatherResponse>? = null
    private var reading: Job? = null

    init {
        row.ivSectionIcon.setImageResource(R.drawable.ic_chart)
        // The arrow of the sections, which points down where a page opens under the row
        row.ivSectionArrow.rotation = TO_THE_RIGHT
        row.tvSectionName.setText(R.string.charts_open)
        row.tvSectionFact.visibility = View.VISIBLE
        write(activity.getString(R.string.charts_row_question))
        row.layoutSectionButton.setOnClickListener { ChartsActivity.open(activity) }
        ViewCompat.setAccessibilityDelegate(row.layoutSectionButton, button)
        row.root.visibility = View.GONE
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            // The charts may have found out more, or a day has passed
            override fun onResume(owner: LifecycleOwner) = readTheFact()
        })
    }

    fun addTo(list: LinearLayout) {
        (row.root.layoutParams as ViewGroup.MarginLayoutParams).topMargin = activity.resources.getDimensionPixelSize(R.dimen.section_gap)
        list.addView(row.root)
    }

    /** Without a forecast for [place] there are no charts, and no row. */
    fun show(place: LocationItem, forecast: WeatherResponse?) {
        val isOther = shown?.first != place
        shown = forecast?.let { place to it }
        row.root.visibility = if (forecast == null) View.GONE else View.VISIBLE
        if (isOther) write(activity.getString(R.string.charts_row_question))
        readTheFact()
    }

    private fun readTheFact() {
        val (place, forecast) = shown ?: return
        reading?.cancel()
        reading = activity.lifecycleScope.launch {
            val closest = withContext(Dispatchers.IO) {
                ClosestForecast.ofThisWeek(ChartStore(activity.applicationContext), place.latitude, place.longitude, forecast.dateAtPlace(Instant.now()))
            }.map(ChartWords::shortName)
            write(
                when (closest.size) {
                    0 -> activity.getString(R.string.charts_row_question)
                    1 -> activity.getString(R.string.charts_row_closest, closest.single())
                    else -> activity.getString(R.string.charts_row_equal, closest.joinToString(", "))
                }
            )
        }
    }

    private fun write(fact: String) {
        row.tvSectionFact.text = fact
        row.layoutSectionButton.contentDescription = "${activity.getString(R.string.charts_open)}, $fact"
    }

    fun setPalette(colours: ColorPalette) {
        row.cardSection.setCardBackgroundColor(colours.surfaceCard)
        row.cardSection.strokeColor = colours.dividerColor
        row.ivSectionIcon.imageTintList = ColorStateList.valueOf(colours.iconOnCard)
        row.ivSectionArrow.imageTintList = ColorStateList.valueOf(colours.textSecondary)
        row.tvSectionName.setTextColor(colours.textPrimary)
        row.tvSectionFact.setTextColor(colours.textSecondary)
    }

    private companion object {
        const val TO_THE_RIGHT = -90f
    }
}
