// Shows an info page that is bundled with the app full screen.
package com.weatherapp.libre.pages

import com.weatherapp.libre.WholeWordsTextView
import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.net.Uri
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.URLSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.R
import com.weatherapp.theme.ColorPalette

class InfoPageScreen(private val activity: Activity, private val palette: ColorPalette) {

    /**
     * Builds the dialog for `assets/pages/`[assetName] with [title] in its header. The caller shows it after
     * `SettingsDialogManager.trackDialog`, which adds the edge-to-edge insets and the Back key.
     */
    fun createDialog(title: String, assetName: String): Dialog {
        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(palette.backgroundLight)
            addView(createHeader(title) { dialog.dismiss() })
            addView(createPage(assetName))
        }
        dialog.setContentView(root)
        return dialog
    }

    private fun createHeader(title: String, onBack: () -> Unit): View {
        val btnBack = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_back)
            contentDescription = activity.getString(R.string.cd_back)
            val typedValue = TypedValue()
            activity.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, typedValue, true)
            setBackgroundResource(typedValue.resourceId)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setColorFilter(palette.textPrimary)
            setOnClickListener { onBack() }
        }
        val tvTitle = WholeWordsTextView(activity).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(16) }
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(btnBack)
            addView(tvTitle)
        }
        return MaterialCardView(activity).apply {
            radius = 0f
            strokeWidth = 0
            setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
            cardElevation = dp(2).toFloat()
            addView(row)
        }
    }

    private fun createPage(assetName: String): View {
        val markdown = activity.assets.open("pages/$assetName").bufferedReader().use { it.readText() }
        val listIndent = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 20f, activity.resources.displayMetrics).toInt()
        val renderer = MarkdownRenderer(palette, listIndent, ::openInBrowser)
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        for (part in splitAtHeadings(MarkdownParser.parse(markdown).blocks)) {
            val isHeading = part.first() is MarkdownBlock.Heading
            val tvPart = createText(renderer.render(part), isHeading)
            val gap = if (isHeading) GAP_ABOVE_HEADING else GAP_BELOW_HEADING
            if (column.childCount > 0) tvPart.setPadding(0, (tvPart.lineHeight * gap).toInt(), 0, 0)
            column.addView(tvPart)
        }
        return ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(column)
        }
    }

    /** One part per heading and one for all that stands between two headings, so that a screen reader can go from heading to heading. */
    private fun splitAtHeadings(blocks: List<MarkdownBlock>): List<List<MarkdownBlock>> {
        val parts = mutableListOf<MutableList<MarkdownBlock>>()
        for (block in blocks) {
            val last = parts.lastOrNull()
            if (last == null || block is MarkdownBlock.Heading || last.first() is MarkdownBlock.Heading) {
                parts += mutableListOf(block)
            } else {
                last += block
            }
        }
        return parts
    }

    private fun createText(content: Spanned, isHeading: Boolean): TextView = WholeWordsTextView(activity).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setLineSpacing(0f, 1.2f)
        includeFontPadding = false
        setTextColor(palette.textSecondary)
        // Not brandPrimary: on five themes its contrast on the background is below 4.5. The underline marks a link.
        setLinkTextColor(palette.textPrimary)
        text = content
        if (content.getSpans(0, content.length, URLSpan::class.java).isNotEmpty()) movementMethod = LinkMovementMethod.getInstance()
        ViewCompat.setAccessibilityHeading(this, isHeading)
    }

    private fun openInBrowser(url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, activity.getString(R.string.toast_could_not_open_browser), Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    private companion object {
        /** The empty space above and below a heading, in lines of body text. */
        const val GAP_ABOVE_HEADING = 1.2f
        const val GAP_BELOW_HEADING = 0.8f
    }
}
