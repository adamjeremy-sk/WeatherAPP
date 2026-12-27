// Test helper: names every text of a view tree that a user cannot read whole, and lays the app out in a language, a letter size and a width.
package com.weatherapp.libre

import android.graphics.Rect
import android.os.Looper
import android.text.Layout
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.Locale
import java.util.WeakHashMap

/** What is wrong with [text], in the view [name]. */
data class CutText(val name: String, val text: String, val fault: String) {
    override fun toString() = "$name: '${text.replace("\n", "⏎")}' $fault"
}

/** How the app is laid out: [language] as in a resource folder, [letters] times the usual size, on a screen of [width] dp. */
data class Look(val language: String, val letters: Float, val width: Int = 360) {
    /** For the activities that are opened after this. The names of days and the signs in numbers come with the locale. Undone by [endOfLook]. */
    fun set() {
        RuntimeEnvironment.setQualifiers("$language-w${width}dp-h1400dp-xhdpi")
        Locale.setDefault(Locale.forLanguageTag(if (language == "in") "id" else language))
        RuntimeEnvironment.setFontScale(letters)
    }

    override fun toString() = "$language, ${(letters * 100).toInt()} %, $width dp"
}

fun endOfLook(localeBefore: Locale) {
    RuntimeEnvironment.setFontScale(1f)
    Locale.setDefault(localeBefore)
}

/**
 * The cut texts under this view, which is laid out. What a scroll view has outside its window can be reached, and is not cut.
 * [leastLetters]: the size in dp to which a text may shrink, for a widget, which cannot grow.
 */
fun View.cutTexts(leastLetters: Float? = null): List<CutText> = shownTexts().mapNotNull { view -> view.fault(leastLetters)?.let { CutText(view.nameInItsLayout(), view.text.toString(), it) } }

fun View.shownTexts(): List<TextView> = when {
    visibility != View.VISIBLE -> emptyList()
    this is TextView -> listOf(this).filter { it.text.isNotBlank() }
    this is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).shownTexts() }
    else -> emptyList()
}

private fun TextView.nameInItsLayout(): String {
    val named = generateSequence<View>(this) { it.parent as? View }.first { it.id > 0 || it.parent !is View }
    val name = if (named.id > 0) runCatching { resources.getResourceEntryName(named.id) }.getOrDefault("?") else "?"
    return if (named === this) name else "a text in $name"
}

private fun TextView.fault(leastLetters: Float?): String? {
    val layout = layout
    if (layout == null || width == 0 || height == 0) return "has no room"
    val lines = 0 until layout.lineCount
    val roomWide = width - compoundPaddingLeft - compoundPaddingRight
    val roomHigh = height - extendedPaddingTop - extendedPaddingBottom
    return when {
        lines.any { layout.getEllipsisCount(it) > 0 } -> "ends in an ellipsis"
        layout.lineCount > maxLines && maxLines > 0 -> "has ${layout.lineCount} lines, and $maxLines are shown"
        lines.any { layout.getLineMax(it) > roomWide + 1 } -> "is wider than its view"
        layout.height > roomHigh + 1 -> "is higher than its view: ${layout.height} in $roomHigh"
        else -> brokenWord(layout) ?: hiddenPart(layout) ?: shrunk(leastLetters)
    }
}

/** A text may shrink to fit, but not under 12 sp with the usual letters, and not under its usual size with larger ones. */
private fun TextView.shrunk(leastLetters: Float?): String? {
    if (TextViewCompat.getAutoSizeTextType(this) == TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE) return null
    val letters = resources.configuration.fontScale
    val usual = TextViewCompat.getAutoSizeMaxTextSize(this) / letters
    val least = if (leastLetters != null) minOf(usual * letters, leastLetters * resources.displayMetrics.density) else if (letters > 1f) usual else minOf(usual, 12 * resources.displayMetrics.density)
    return if (textSize < least - 0.5f) "is shrunk to $textSize px, under $least" else null
}

/** A line may end after a space or a mark at which one breaks: a hyphen, a dash or a slash. */
private fun TextView.brokenWord(layout: Layout): String? {
    for (line in 0 until layout.lineCount - 1) {
        val end = layout.getLineEnd(line)
        val before = layout.text[end - 1]
        val isBetweenWords = before.isWhitespace() || before in "-–—/\u200b" || layout.text[end].isWhitespace()
        if (!isBetweenWords && (before.isLetterOrDigit() && layout.text[end].isLetterOrDigit())) {
            val word = layout.text.substring(0, end).takeLastWhile { !it.isWhitespace() } + "|" + layout.text.substring(end).takeWhile { !it.isWhitespace() }
            return "has a broken word: $word, ${paint.measureText(word).toInt()} px in ${layout.width}"
        }
    }
    return null
}

/** Whether a view around the text ends before the text does. */
private fun TextView.hiddenPart(layout: Layout): String? {
    val left = (0 until layout.lineCount).minOf { layout.getLineLeft(it) }.toInt()
    val right = (0 until layout.lineCount).maxOf { layout.getLineRight(it) }.toInt()
    val letters = Rect(left, 0, right, layout.height)
    letters.offset(compoundPaddingLeft - scrollX, totalPaddingTop - scrollY)
    var view: View = this
    while (true) {
        val around = view.parent as? ViewGroup ?: return null
        letters.offset(view.left, view.top)
        val scrollsDown = around is RecyclerView
        val scrolls = around is ScrollView || around is NestedScrollView || around is HorizontalScrollView
        if (scrolls || (around is RecyclerView && around.layoutManager?.canScrollHorizontally() == true)) return null
        val isOutside = letters.left < -1 || letters.right > around.width + 1 || (!scrollsDown && (letters.top < -1 || letters.bottom > around.height + 1))
        if (isOutside && around.id != android.R.id.content) return "is cut by the view around it, ${around.javaClass.simpleName}"
        view = around
    }
}

/**
 * Makes every word of four letters or more about 35 % longer, as German and Russian are, and lays the tree out again at the
 * same size. Names of places and what a user types stay as they are.
 */
fun View.withLongerTexts(): View = apply {
    for (view in shownTexts()) {
        val isMadeLonger = MADE_LONGER[view] == view.text.toString()
        if (!isMadeLonger && view !is EditText && !view.isNameOfAPlace()) view.text = longer(view.text.toString()).also { MADE_LONGER[view] = it }
    }
    fun relayout(view: View) {
        view.forceLayout()
        if (view is ViewGroup) (0 until view.childCount).forEach { relayout(view.getChildAt(it)) }
    }
    val isAsHighAsItsContent = layoutParams?.height == ViewGroup.LayoutParams.WRAP_CONTENT // a dialog
    val heightSpec =
        if (isAsHighAsItsContent) View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.heightPixels, View.MeasureSpec.AT_MOST)
        else View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
    val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
    repeat(2) {
        // the second time with what the first one led to
        relayout(this)
        measure(widthSpec, heightSpec)
        layout(left, top, right, top + measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
    }
}

/** Letters are repeated, so that a word stays about as wide for its length as it is. */
fun longer(text: String): String = Regex("""\p{L}{4,}""").replace(text) { word ->
    word.value + word.value.lowercase().take((word.value.length * 0.35).toInt().coerceAtLeast(1))
}

private val MADE_LONGER = WeakHashMap<TextView, String>()

private fun TextView.isNameOfAPlace(): Boolean = id == R.id.tvLocationName || generateSequence(parent) { it.parent }.any { it is TabLayout }
