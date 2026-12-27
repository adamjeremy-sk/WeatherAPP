// The cached-data inspector: a row for each thing the app has cached, and the button that clears them all.
package com.weatherapp.libre.settings

import com.weatherapp.libre.WholeWordsTextView
import android.app.Dialog
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.InspectedCacheEntry
import com.weatherapp.libre.CacheInspector
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import java.util.Locale

class CacheInspectorScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    private val entryDialog = CacheEntryDialog(activity, locationPreferences, trackDialog)

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        dialog.window?.let { window ->
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        val view = createView(dialog) { dialog.dismiss() }
        dialog.setContentView(view)
        trackDialog(dialog)
        dialog.show()
    }

    fun createView(dialog: Dialog, onBack: () -> Unit): View {
        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val density = activity.resources.displayMetrics.density

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.backgroundLight)
        }

        root.addView(createHeader(palette, density, onBack))

        // Content ScrollView
        val scrollView = ScrollView(activity).apply {
            isFillViewport = true
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f)
            layoutParams = lp
        }

        val entriesLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
        }

        val entries = CacheInspector.inspectAll(activity)

        if (entries.isEmpty()) {
            val tvEmpty = WholeWordsTextView(activity).apply {
                text = activity.getString(R.string.msg_no_cached_files_found)
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            }
            entriesLayout.addView(tvEmpty)
        } else {
            for (entry in entries) {
                entriesLayout.addView(createEntryCard(entry, palette, density))
            }
        }

        scrollView.addView(entriesLayout)
        root.addView(scrollView)

        root.addView(createClearAllButton(dialog, palette, density))

        return root
    }

    private fun createHeader(palette: ColorPalette, density: Float, onBack: () -> Unit): View {
        // Header Card
        val cardHeader = MaterialCardView(activity).apply {
            radius = 0f
            strokeWidth = 0
            setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        }
        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
        }
        val btnBack = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_back)
            setBackgroundResource(android.R.color.transparent)
            setColorFilter(palette.textPrimary)
            contentDescription = activity.getString(R.string.cd_back)
        }
        btnBack.setOnClickListener { onBack() }

        val tvTitle = WholeWordsTextView(activity).apply {
            text = activity.getString(R.string.title_cached_data_inspector)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(palette.textPrimary)
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            lp.setMargins((16 * density).toInt(), 0, 0, 0)
            layoutParams = lp
        }

        headerRow.addView(btnBack)
        headerRow.addView(tvTitle)
        cardHeader.addView(headerRow)
        return cardHeader
    }

    private fun createEntryCard(entry: InspectedCacheEntry, palette: ColorPalette, density: Float): View {
        val card = MaterialCardView(activity).apply {
            radius = 8 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = palette.dividerColor
            setCardBackgroundColor(palette.surfaceCard)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, 0, 0, (12 * density).toInt())
            layoutParams = lp
        }

        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt(), (12 * density).toInt())
        }

        val rowHeader = createEntryHeader(entry, palette, density)

        val snippetTv = WholeWordsTextView(activity).apply {
            text = entry.snippet
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.textSecondary)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (6 * density).toInt(), 0, 0)
            layoutParams = lp
        }

        col.addView(rowHeader)
        col.addView(snippetTv)
        card.addView(col)

        card.isClickable = true
        card.isFocusable = true
        card.setOnClickListener {
            entryDialog.show(entry)
        }

        return card
    }

    private fun createEntryHeader(entry: InspectedCacheEntry, palette: ColorPalette, density: Float): View {
        val rowHeader = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val sourceBadge = WholeWordsTextView(activity).apply {
            text = entry.source.uppercase(Locale.getDefault())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
            val bg = android.graphics.drawable.GradientDrawable()
            bg.cornerRadius = 4 * density
            background = bg
            ControlColours(palette).badge(this, palette.brandPrimary)
        }

        val keyTv = WholeWordsTextView(activity).apply {
            text = entry.key
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(palette.textPrimary)
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            lp.setMargins((8 * density).toInt(), 0, 0, 0)
            layoutParams = lp
        }

        val sizeTv = WholeWordsTextView(activity).apply {
            text = activity.getString(R.string.cache_bytes_format, entry.sizeBytes)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.textSecondary)
        }

        rowHeader.addView(sourceBadge)
        rowHeader.addView(keyTv)
        rowHeader.addView(sizeTv)
        return rowHeader
    }

    private fun createClearAllButton(dialog: Dialog, palette: ColorPalette, density: Float): View {
        // Clear All Cache Button at bottom
        val btnClearAll = com.google.android.material.button.MaterialButton(activity).apply {
            text = activity.getString(R.string.btn_clear_all_cache)
            ControlColours(palette, palette.backgroundLight).fill(this, palette.tempHigh)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
            layoutParams = lp
            setOnClickListener {
                CacheInspector.clearWeatherCache(activity, locationPreferences)
                Toast.makeText(activity, activity.getString(R.string.toast_cache_cleared), Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        return btnClearAll
    }
}
