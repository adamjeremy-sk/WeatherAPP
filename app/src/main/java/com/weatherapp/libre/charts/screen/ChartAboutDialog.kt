// The panel "About this data": how a chart is read, where its values are from and who has them, in short paragraphs.
package com.weatherapp.libre.charts.screen

import android.content.Context
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.weatherapp.libre.R
import com.weatherapp.libre.WholeWordsTextView
import com.weatherapp.libre.showInColours
import com.weatherapp.theme.ColorPalette

/** It closes by its button, by Back and by a touch beside it. What it says follows the chart while it is open. */
class ChartAboutDialog(private val context: Context, private val palette: ColorPalette) {

    private var dialog: AlertDialog? = null
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val density = context.resources.displayMetrics.density

    val isOpen: Boolean get() = dialog?.isShowing == true

    fun open(sections: List<AboutSection>) {
        if (isOpen) return
        write(sections)
        val scroll = NestedScrollView(context).apply {
            (list.parent as? ViewGroup)?.removeView(list)
            addView(list)
            val side = (SIDE_DP * density).toInt()
            setPadding(side, 0, side, 0)
        }
        dialog = MaterialAlertDialogBuilder(context).setTitle(R.string.chart_info).setView(scroll).setPositiveButton(R.string.btn_close, null).create()
            .also { it.showInColours(palette) }
    }

    fun update(sections: List<AboutSection>) {
        if (isOpen) write(sections)
    }

    fun close() {
        dialog?.dismiss()
    }

    private fun write(sections: List<AboutSection>) {
        list.removeAllViews()
        for (section in sections) {
            add(section.title, isHeading = true)
            for (paragraph in section.paragraphs) add(paragraph, isHeading = false)
        }
    }

    private fun add(text: String, isHeading: Boolean) {
        val view: TextView = WholeWordsTextView(context)
        view.text = text
        view.textSize = TEXT_SP
        view.setTextColor(if (isHeading) palette.textPrimary else palette.textSecondary)
        if (isHeading) view.typeface = Typeface.DEFAULT_BOLD
        ViewCompat.setAccessibilityHeading(view, isHeading)
        view.setPadding(0, ((if (isHeading) ABOVE_A_HEADING_DP else ABOVE_A_PARAGRAPH_DP) * density).toInt(), 0, 0)
        list.addView(view)
    }

    private companion object {
        const val TEXT_SP = 14f
        const val SIDE_DP = 24
        const val ABOVE_A_HEADING_DP = 14
        const val ABOVE_A_PARAGRAPH_DP = 4
    }
}
