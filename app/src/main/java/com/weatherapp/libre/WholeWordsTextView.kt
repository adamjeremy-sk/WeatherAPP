// A text view that keeps every word whole: where one is wider than the view, the larger letters of the user become smaller.
package com.weatherapp.libre

import android.content.Context
import android.os.Build
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.Keep
import com.google.android.material.textview.MaterialTextView
import com.google.android.material.theme.MaterialComponentsViewInflater
import kotlin.math.ceil

private const val LEAST_LETTERS_DP = 12f

/** Makes every `TextView` of the layouts a [WholeWordsTextView]; the theme names it as its `viewInflaterClass`. */
@Keep
class WholeWordsInflater : MaterialComponentsViewInflater() {
    override fun createTextView(context: Context, attrs: AttributeSet?) = WholeWordsTextView(context, attrs)
}

class WholeWordsTextView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : MaterialTextView(context, attrs) {

    /** The size of the letters where there is room. */
    private var usualSize = textSize

    override fun setTextSize(unit: Int, size: Float) {
        super.setTextSize(unit, size)
        usualSize = textSize
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (autoSizeTextType == AUTO_SIZE_TEXT_TYPE_NONE) {
            val hasLimit = MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED
            val room = minOf(if (hasLimit) MeasureSpec.getSize(widthMeasureSpec) else Int.MAX_VALUE, maxWidth) - compoundPaddingLeft - compoundPaddingRight
            val size = sizeForWholeWords(room, usualSize)
            if (size != textSize) super.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** As wide as it is with the letters of [usualSize]. */
    fun widestWord(): Int = widestWord(usualSize)
}

/** Where Android may end a line: at a space, but not between a quotation mark and a bracket: "«Crepúsculo astronómico» (00:58)"; and at [MAY_END]. */
private val BREAKS = Regex("""\n|\u200b| (?!\()|(?<![»”"’]) """)

/** Has no width, and a line may end there. */
private const val MAY_END = "\u200b"

/** [text] in which a line may end after a hyphen between two words; without it Android breaks "Garmisch-Partenkirchen" anywhere. */
fun breakableAtHyphens(text: CharSequence): String = text.replace(Regex("""(?<=\p{L})-(?=\p{L})"""), "-$MAY_END")

fun TextView.widestWord(size: Float = textSize): Int {
    val paint = TextPaint(paint).apply { textSize = size }
    return text.split(BREAKS).maxOf { ceil(paint.measureText(it)).toInt() }
}

/** The largest size up to [usualSize] at which no word is wider than [room]; not under the size without the user's larger letters. */
fun TextView.sizeForWholeWords(room: Int, usualSize: Float): Float {
    val widest = widestWord(usualSize)
    if (widest <= room) return usualSize
    val metrics = resources.displayMetrics
    val least = if (resources.configuration.fontScale > 1f) {
        val sp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            TypedValue.convertPixelsToDimension(TypedValue.COMPLEX_UNIT_SP, usualSize, metrics)
        } else {
            usualSize / metrics.density / resources.configuration.fontScale
        }
        sp * metrics.density
    } else {
        minOf(usualSize, LEAST_LETTERS_DP * metrics.density)
    }
    return (usualSize * room / widest - 0.5f).coerceIn(least, usualSize)
}

/** For a text of a library's own class: the same, each time that its place in the window changes. */
fun TextView.keepWordsWhole() {
    val usualSize = textSize
    addOnLayoutChangeListener { _: View, _, _, _, _, _, _, _, _ ->
        // Its own width follows its text, and that of the view around it does not
        val around = parent as? ViewGroup ?: return@addOnLayoutChangeListener
        val room = around.width - around.paddingLeft - around.paddingRight - sideMargins() - compoundPaddingLeft - compoundPaddingRight
        val size = sizeForWholeWords(room, usualSize)
        if (size != textSize) post { setTextSize(TypedValue.COMPLEX_UNIT_PX, size) }
    }
}
