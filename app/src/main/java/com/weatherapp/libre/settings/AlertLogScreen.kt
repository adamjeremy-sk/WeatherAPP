// The alert log screen: its header and toolbar, shown on its own or inside the cache settings.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.theme.BoutiqueThemeEngine

class AlertLogScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        dialog.window?.let { window ->
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        val view = createView(dialog) { dialog.dismiss() }
        dialog.setContentView(view)
        trackDialog(dialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
        }
    }

    fun createView(dialog: Dialog, onBack: () -> Unit): View {
        val view = activity.layoutInflater.inflate(com.weatherapp.libre.R.layout.dialog_alert_log, null)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        view.setBackgroundColor(palette.backgroundLight)
        val cardHeader = view.findViewById<com.google.android.material.card.MaterialCardView>(com.weatherapp.libre.R.id.cardHeader)
        cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        
        val btnBack = view.findViewById<ImageButton>(com.weatherapp.libre.R.id.btnBack)
        btnBack.setColorFilter(headerTitleColor)
        
        val tvHeaderTitle = view.findViewById<TextView>(com.weatherapp.libre.R.id.tvHeaderTitle)
        tvHeaderTitle.setTextColor(headerTitleColor)
        
        cardHeader.strokeColor = palette.dividerColor

        btnBack.setOnClickListener { onBack() }

        val btnSort = view.findViewById<android.widget.Button>(com.weatherapp.libre.R.id.btnSort)
        val btnFilter = view.findViewById<android.widget.Button>(com.weatherapp.libre.R.id.btnFilter)
        val btnClear = view.findViewById<android.widget.Button>(com.weatherapp.libre.R.id.btnClear)
        val layoutEntries = view.findViewById<LinearLayout>(com.weatherapp.libre.R.id.layoutAlertLogEntries)

        // Palette wiring
        btnSort.setTextColor(palette.textPrimary)
        btnFilter.setTextColor(palette.textPrimary)
        btnClear.setTextColor(palette.textPrimary)
        
        btnSort.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        btnFilter.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)
        btnClear.backgroundTintList = ColorStateList.valueOf(palette.surfaceCardSecondary)

        val list = AlertLogList(activity, palette, layoutEntries)

        btnSort.setOnClickListener { view -> list.showSortMenu(view, btnSort) }

        btnFilter.setOnClickListener { view -> list.showFilterMenu(view, btnFilter) }

        btnClear.setOnClickListener { list.confirmClear() }

        list.renderEntries()
        return view
    }
}
