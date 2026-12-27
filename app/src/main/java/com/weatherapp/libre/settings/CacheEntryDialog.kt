// The detail of one cached entry: its whole content as selectable text.
package com.weatherapp.libre.settings

import com.weatherapp.libre.WholeWordsTextView
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatTextView
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.InspectedCacheEntry
import com.weatherapp.libre.CacheInspector
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class CacheEntryDialog(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show(entry: InspectedCacheEntry) {
        if (activity.isFinishing || activity.isDestroyed) return

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        val density = activity.resources.displayMetrics.density

        val detailDialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        detailDialog.window?.let { window ->
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        }

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.backgroundLight)
        }

        root.addView(createHeader(entry, detailDialog, palette, density))

        val contentTv = CacheEntryTextView(activity, CacheInspector.readFullContent(activity, entry)).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(palette.textPrimary)
            setTextIsSelectable(true)
            // An entry can be one very long line of JSON: the simple strategy lays it out fastest.
            breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
            setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
        }
        val scrollView = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f)
            addView(contentTv)
        }
        root.addView(scrollView)

        detailDialog.setContentView(root)
        trackDialog(detailDialog)
        if (!activity.isFinishing && !activity.isDestroyed) {
            detailDialog.show()
        }
    }

    private fun createHeader(entry: InspectedCacheEntry, detailDialog: Dialog, palette: ColorPalette, density: Float): View {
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
        btnBack.setOnClickListener { detailDialog.dismiss() }

        val tvTitle = WholeWordsTextView(activity).apply {
            text = entry.key
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(palette.textPrimary)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            lp.setMargins((12 * density).toInt(), 0, (12 * density).toInt(), 0)
            layoutParams = lp
        }

        val tvSize = WholeWordsTextView(activity).apply {
            text = activity.getString(R.string.cache_bytes_format, entry.sizeBytes)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.textSecondary)
        }

        headerRow.addView(btnBack)
        headerRow.addView(tvTitle)
        headerRow.addView(tvSize)
        cardHeader.addView(headerRow)
        return cardHeader
    }
}

/**
 * Shows [original], the content of a cache entry. A very long line takes seconds to lay out, so a large entry is shown
 * with added line breaks; what the user copies or shares does not have them.
 */
@SuppressLint("ViewConstructor") // built in code only
private class CacheEntryTextView(context: Context, private val original: String) : AppCompatTextView(context) {

    /** The positions of the added breaks in the shown text. */
    private val addedBreaks = mutableSetOf<Int>()

    init {
        text = if (original.length > LARGE_ENTRY) withAddedBreaks() else original
    }

    private fun withAddedBreaks(): String {
        val shown = StringBuilder(original.length + original.length / LONGEST_LINE)
        var lineLength = 0
        for (char in original) {
            if (lineLength >= LONGEST_LINE && char != '\n' && !char.isLowSurrogate()) {
                addedBreaks += shown.length
                shown.append('\n')
                lineLength = 0
            }
            shown.append(char)
            if (char == '\n') lineLength = 0 else lineLength++
        }
        return shown.toString()
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        if (addedBreaks.isEmpty() || (id != android.R.id.copy && id != android.R.id.shareText)) return super.onTextContextMenuItem(id)
        val selection = minOf(selectionStart, selectionEnd).coerceAtLeast(0) until maxOf(selectionStart, selectionEnd)
        val selected = selection.filter { it !in addedBreaks }.map { text[it] }.joinToString("")
        if (id == android.R.id.copy) {
            val handled = super.onTextContextMenuItem(id) // closes the toolbar, and copies the shown text
            try {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, selected))
            } catch (e: Exception) {
                Log.w("CacheInspector", "Selection not copied (${e.javaClass.simpleName})")
            }
            return handled
        }
        val sendIntent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, selected.take(LARGEST_SHARE))
        context.startActivity(Intent.createChooser(sendIntent, null))
        return true
    }

    private companion object {
        const val LARGE_ENTRY = 100_000
        const val LONGEST_LINE = 1_000

        /** Android shares at most this many characters of a selection, because a larger intent can fail. */
        const val LARGEST_SHARE = 100_000
    }
}
