// The clock above the globe: the time and the date at the place, and whose time it is when the phone's clock shows another.
package com.weatherapp.libre

import android.content.Context
import android.text.format.DateFormat
import android.view.View
import android.widget.TextView
import com.weatherapp.libre.databinding.ActivityMainBinding
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes [new] if it is another text: one that is written anew has the page laid out again. */
internal fun TextView.write(new: CharSequence?) {
    if (text.toString() != new?.toString().orEmpty()) text = new
}

class PlaceClock(private val context: Context, private val binding: ActivityMainBinding) {

    /**
     * Shows [moment] at the place [name]. Its [zone] is null while no forecast has told it; the phone's time would be a wrong one then.
     * [isForecast]: the weather under it is the forecast for that moment and not that of now, and the clock says so.
     */
    fun show(name: String, zone: ZoneId?, moment: Instant, isForecast: Boolean = false) {
        val there = zone?.let(moment::atZone)
        val isOtherTime = zone != null && zone.rules.getOffset(moment) != ZoneId.systemDefault().rules.getOffset(moment)
        val date = there?.format(wholeDateFormatter()).orEmpty()
        binding.tvPlaceTime.write(there?.format(timeFormatter(context)) ?: NO_VALUE)
        binding.tvPlaceDate.write(if (isForecast) context.getString(R.string.label_forecast_for, date) else date.replaceFirstChar { it.titlecase(Locale.getDefault()) })
        binding.tvPlaceTimeOf.write(context.getString(R.string.label_local_time_in, name))
        binding.tvPlaceTimeOf.visibility = if (isOtherTime) View.VISIBLE else View.GONE

        // One stop for a screen reader, and the heading of what stands under it
        val shown = listOf(binding.tvPlaceTime, binding.tvPlaceDate, binding.tvPlaceTimeOf).filter { zone != null && it.visibility == View.VISIBLE }
        binding.layoutPlaceClock.contentDescription = (listOf(context.getString(R.string.subtab_current_weather)) + shown.map { it.text }).joinToString(", ")
    }

    /** "23:25, Sunday, December 27". */
    fun inWords(zone: ZoneId, moment: Instant): String =
        moment.atZone(zone).run { "${format(timeFormatter(context))}, ${format(wholeDateFormatter())}" }

    /** The names of the day and the month written out, in the order of the language: "Sunday, December 27". */
    private fun wholeDateFormatter(): DateTimeFormatter {
        val language = Locale.getDefault()
        wholeDate?.let { (of, formatter) -> if (of == language) return formatter }
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(language, "EEEEMMMMd"), language).also { wholeDate = language to it }
    }

    /** To find the order of a language takes long, and a day that plays asks for it some fifteen times a second. */
    private var wholeDate: Pair<Locale, DateTimeFormatter>? = null
}
