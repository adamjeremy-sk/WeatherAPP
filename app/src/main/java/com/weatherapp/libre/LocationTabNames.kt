// Gives the names of the location tabs their room: equal tabs while the names fit, and tabs that scroll when a name would be cut.
package com.weatherapp.libre

import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.google.android.material.tabs.TabLayout

/**
 * Call it after the tabs have their names. A tab that scrolls is as wide as its name, up to the library's limit; only a
 * longer name ends in "…", and a screen reader reads it whole.
 */
fun TabLayout.giveNamesRoom() {
    val density = resources.displayMetrics.density
    val share = (resources.displayMetrics.widthPixels - 2 * MARGIN_DP * density) / tabCount
    val names = (0 until tabCount).mapNotNull { getTabAt(it)?.view }.map { tab -> tab to tab.nameView() }
    val fit = names.all { (tab, name) ->
        val padding = tab.paddingLeft + tab.paddingRight
        val room = share - padding
        val onOneLine = name.paint.measureText(name.text.toString())
        // Two lines have room only with the usual letters
        onOneLine <= room || (!context.hasLargeLetters && name.narrowestWidth() <= room && onOneLine <= LINES_THAT_FIT * room)
    }
    tabMode = if (fit) TabLayout.MODE_FIXED else TabLayout.MODE_SCROLLABLE
    for ((_, name) in names) {
        if (fit) {
            if (name.isSingleLine) { // there was no room for it before the phone was turned
                name.isSingleLine = false
                name.maxLines = LINES
            }
            continue
        }
        name.isSingleLine = true
        name.ellipsize = TextUtils.TruncateAt.END
    }
}

private fun View.nameView(): TextView = (this as ViewGroup).let { tab -> (0 until tab.childCount).map(tab::getChildAt).filterIsInstance<TextView>().first() }

private const val MARGIN_DP = 16

/** As the library has it. */
private const val LINES = 2

/** Less than two, because a line ends where a word does. */
private const val LINES_THAT_FIT = 1.7f
