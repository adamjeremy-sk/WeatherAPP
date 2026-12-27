// The entries of the alert log on screen: their rows, and the sorting, filtering and clearing that change them.
package com.weatherapp.libre.settings

import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.WholeWordsTextView
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.weatherapp.libre.alerts.AlertLogEntry
import com.weatherapp.libre.alerts.AlertTime
import com.weatherapp.libre.showInColours
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.launch

class AlertLogList(
    private val activity: AppCompatActivity,
    private val palette: ColorPalette,
    private val layoutEntries: LinearLayout
) {

    var sortMode = "newest"
    var filterMode = "show_all"
    var entries = com.weatherapp.libre.alerts.AlertLogRepository.getAllEntries(activity)

    fun renderEntries() {
        layoutEntries.removeAllViews()

        val density = activity.resources.displayMetrics.density
        val formatter = AlertTime.formatter(activity, withZone = false)
        val zoneId = java.time.ZoneId.systemDefault()

        for (entry in shownEntries()) {
            layoutEntries.addView(createEntryCard(entry, density, formatter, zoneId))
        }
    }

    private fun shownEntries(): List<AlertLogEntry> {
        var displayList = entries.toList()
        if (filterMode == "hide_tests") {
            displayList = displayList.filter { !it.isTest }
        }

        displayList = when (sortMode) {
            "severity" -> {
                displayList.sortedWith(
                    compareByDescending<AlertLogEntry> { severityRank(it.severity) }.thenByDescending { it.timestampUtc }
                )
            }
            "oldest" -> {
                displayList.sortedBy { it.timestampUtc }
            }
            else -> {
                displayList.sortedByDescending { it.timestampUtc }
            }
        }
        return displayList
    }

    /** The place of a stored severity word in "By Severity", highest first; unknown words come last. */
    private fun severityRank(stored: String): Int = when (stored.lowercase(java.util.Locale.ROOT)) {
        "red", "extreme" -> 4
        "orange", "severe" -> 3
        "yellow", "moderate" -> 2
        "info", "minor" -> 1
        else -> 0
    }

    private fun createEntryCard(
        entry: AlertLogEntry,
        density: Float,
        formatter: java.time.format.DateTimeFormatter,
        zoneId: java.time.ZoneId
    ): View {
        val card = com.google.android.material.card.MaterialCardView(activity).apply {
            radius = 8 * density
            strokeWidth = 0
            setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 0, 0, (12 * density).toInt())
            layoutParams = lp
        }

        val rowCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
        }

        val row1 = createTitleRow(entry, density)

        val eventTv = WholeWordsTextView(activity).apply {
            text = com.weatherapp.libre.alerts.eventNameShown(activity, entry.alertEvent)
            setTextColor(palette.textPrimary)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (4 * density).toInt(), 0, 0)
            layoutParams = lp
        }

        val row3 = createTimeRow(entry, density, formatter, zoneId)

        rowCol.addView(row1)
        rowCol.addView(eventTv)
        rowCol.addView(row3)
        card.addView(rowCol)
        return card
    }

    private fun createTitleRow(entry: AlertLogEntry, density: Float): View {
        val row1 = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val locTv = WholeWordsTextView(activity).apply {
            text = entry.locationName
            setTextColor(palette.textPrimary)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            layoutParams = lp
        }
        row1.addView(locTv)

        if (entry.isTest) {
            val testBadge = WholeWordsTextView(activity).apply {
                text = activity.getString(com.weatherapp.libre.R.string.alert_log_test_badge)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10f)
                setPadding((4 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (2 * density).toInt())
                val bg = android.graphics.drawable.GradientDrawable()
                bg.cornerRadius = 4 * density
                background = bg
                ControlColours(palette).badge(this, palette.tempHigh)
            }
            row1.addView(testBadge)
        }
        return row1
    }

    private fun createTimeRow(
        entry: AlertLogEntry,
        density: Float,
        formatter: java.time.format.DateTimeFormatter,
        zoneId: java.time.ZoneId
    ): View {
        val row3 = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (4 * density).toInt(), 0, 0)
            layoutParams = lp
        }
        val timeStr = java.time.Instant.ofEpochMilli(entry.timestampUtc).atZone(zoneId).format(formatter)
        val timeTv = WholeWordsTextView(activity).apply {
            text = timeStr
            setTextColor(palette.textSecondary)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            layoutParams = lp
        }
        val sevTv = WholeWordsTextView(activity).apply {
            text = severityText(entry.severity)
            setTextColor(palette.textSecondary)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        row3.addView(timeTv)
        row3.addView(sevTv)
        return row3
    }

    /** The stored severity word in the phone's language; a word that is not known shows nothing. */
    private fun severityText(stored: String): String {
        val textRes = when (stored.lowercase(java.util.Locale.ROOT)) {
            "red" -> com.weatherapp.libre.R.string.alert_severity_red
            "orange" -> com.weatherapp.libre.R.string.alert_severity_orange
            "yellow" -> com.weatherapp.libre.R.string.alert_severity_yellow
            "info" -> com.weatherapp.libre.R.string.alert_severity_info
            "unknown" -> com.weatherapp.libre.R.string.alert_severity_unknown
            "extreme" -> com.weatherapp.libre.R.string.alert_severity_extreme
            "severe" -> com.weatherapp.libre.R.string.alert_severity_severe
            "moderate" -> com.weatherapp.libre.R.string.rating_moderate
            "minor" -> com.weatherapp.libre.R.string.alert_severity_minor
            else -> return ""
        }
        return activity.getString(textRes)
    }

    fun showSortMenu(view: View, btnSort: android.widget.Button) {
        val popup = android.widget.PopupMenu(activity, view)
        popup.menu.add(0, 1, 0, activity.getString(com.weatherapp.libre.R.string.alert_log_sort_newest))
        popup.menu.add(0, 2, 0, activity.getString(com.weatherapp.libre.R.string.alert_log_sort_oldest))
        popup.menu.add(0, 3, 0, activity.getString(com.weatherapp.libre.R.string.alert_log_sort_severity))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    sortMode = "newest"
                    btnSort.text = activity.getString(com.weatherapp.libre.R.string.alert_log_sort_newest)
                }
                2 -> {
                    sortMode = "oldest"
                    btnSort.text = activity.getString(com.weatherapp.libre.R.string.alert_log_sort_oldest)
                }
                3 -> {
                    sortMode = "severity"
                    btnSort.text = activity.getString(com.weatherapp.libre.R.string.alert_log_sort_severity)
                }
            }
            renderEntries()
            true
        }
        popup.show()
    }

    fun showFilterMenu(view: View, btnFilter: android.widget.Button) {
        val popup = android.widget.PopupMenu(activity, view)
        popup.menu.add(0, 1, 0, activity.getString(com.weatherapp.libre.R.string.alert_log_filter_show_all))
        popup.menu.add(0, 2, 0, activity.getString(com.weatherapp.libre.R.string.alert_log_filter_hide_tests))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    filterMode = "show_all"
                    btnFilter.text = activity.getString(com.weatherapp.libre.R.string.alert_log_filter_show_all)
                }
                2 -> {
                    filterMode = "hide_tests"
                    btnFilter.text = activity.getString(com.weatherapp.libre.R.string.alert_log_filter_hide_tests)
                }
            }
            renderEntries()
            true
        }
        popup.show()
    }

    fun confirmClear() {
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(com.weatherapp.libre.R.string.alert_log_clear))
            .setMessage(activity.getString(com.weatherapp.libre.R.string.alert_log_clear_confirm))
            .setPositiveButton(com.weatherapp.libre.R.string.btn_ok) { _, _ ->
                activity.lifecycleScope.launch {
                    com.weatherapp.libre.alerts.AlertLogRepository.clearAll(activity)
                    entries = emptyList()
                    Toast.makeText(activity, activity.getString(com.weatherapp.libre.R.string.alert_log_cleared), Toast.LENGTH_SHORT).show()
                    renderEntries()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.showInColours(palette)
    }
}
