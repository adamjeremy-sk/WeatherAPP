// Turns the markdown subset of the bundled info pages into styled text: a parser without Android, and the part that styles its blocks.
package com.weatherapp.libre.pages

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TabStopSpan
import android.text.style.URLSpan
import android.view.View
import com.weatherapp.theme.ColorPalette

enum class TextStyle { BOLD, ITALIC, LINK }

/** Styles the characters from [start] up to [end] of a block's text; [url] is set for a link only. */
data class TextSpan(val start: Int, val end: Int, val style: TextStyle, val url: String? = null)

data class StyledText(val text: String, val spans: List<TextSpan> = emptyList())

sealed interface MarkdownBlock {
    val content: StyledText

    data class Heading(val level: Int, override val content: StyledText) : MarkdownBlock
    data class Paragraph(override val content: StyledText) : MarkdownBlock

    /** [depth] is 0 for an item of the outermost list; [marker] is as written: "-" or "1.". */
    data class ListItem(val depth: Int, val marker: String, override val content: StyledText) : MarkdownBlock
}

/** [unmatchedMarkup] holds, once per piece of markup that is shown as plain text, the text it stands in. */
data class MarkdownDocument(val blocks: List<MarkdownBlock>, val unmatchedMarkup: List<String>)

/**
 * Knows `#` to `####` headings, paragraphs, `-` and `1.` items (two spaces per level), `**bold**`, `*italic*` and
 * `[text](https://...)`. Anything else is plain text; no input makes it throw. The only input is the app's own pages.
 */
object MarkdownParser {
    private val HEADING = Regex("(#{1,4}) +(\\S.*)")
    private val LIST_ITEM = Regex("( *)(-|\\d{1,9}\\.) +(\\S.*)")

    fun parse(markdown: String): MarkdownDocument {
        val blocks = mutableListOf<MarkdownBlock>()
        val unmatched = mutableListOf<String>()
        val paragraph = mutableListOf<String>()
        fun endParagraph() {
            if (paragraph.isEmpty()) return
            blocks += MarkdownBlock.Paragraph(InlineParser(paragraph.joinToString(" "), unmatched).parse())
            paragraph.clear()
        }
        for (line in markdown.lineSequence().map { it.trimEnd() }) {
            val heading = HEADING.matchEntire(line)
            val item = LIST_ITEM.matchEntire(line)
            if (heading != null || item != null || line.isEmpty()) endParagraph()
            if (heading != null) {
                val (hashes, text) = heading.destructured
                blocks += MarkdownBlock.Heading(hashes.length, InlineParser(text, unmatched).parse())
            } else if (item != null) {
                val (indent, marker, text) = item.destructured
                blocks += MarkdownBlock.ListItem(indent.length / 2, marker, InlineParser(text, unmatched).parse())
            } else if (line.isNotEmpty()) {
                if (line.startsWith("#")) unmatched += line
                paragraph += line.trimStart()
            }
        }
        endParagraph()
        return MarkdownDocument(blocks, unmatched)
    }
}

/**
 * Reads the bold, italic and link markup of one block. An opening mark is written out as text at first and taken away
 * again when its closing mark is found, so a mark without a partner simply stays.
 */
private class InlineParser(private val source: String, private val unmatched: MutableList<String>) {

    /** An opening [mark] that stands at [at] in [out]. */
    private class Opening(val mark: String, val at: Int)

    private val out = StringBuilder()
    private val spans = mutableListOf<TextSpan>()
    private val openings = mutableListOf<Opening>()
    private var position = 0

    fun parse(): StyledText {
        while (position < source.length) {
            when (source[position]) {
                '*' -> readStars()
                '[' -> { open(LINK); position++ }
                ']' -> readLinkEnd()
                else -> out.append(source[position++])
            }
        }
        abandonFrom(0)
        return StyledText(out.toString(), spans.sortedWith(compareBy({ it.start }, { -it.end }, { it.style })))
    }

    private fun readStars() {
        var end = position
        while (end < source.length && source[end] == '*') end++
        val canOpen = end < source.length && !source[end].isWhitespace()
        val canClose = position > 0 && !source[position - 1].isWhitespace()
        while (position < end) {
            val left = end - position
            val closesItalicFirst = canClose && left != 2 && openings.lastOrNull { it.mark != LINK }?.mark == ITALIC
            val mark = if (left == 1 || closesItalicFirst) ITALIC else BOLD
            position += mark.length
            val opening = openings.indexOfLast { it.mark == mark }
            if (canClose && opening >= 0) {
                close(opening, if (mark == BOLD) TextStyle.BOLD else TextStyle.ITALIC)
            } else if (canOpen) {
                open(mark)
            } else {
                out.append(mark)
                unmatched += source
            }
        }
    }

    private fun readLinkEnd() {
        val opening = openings.indexOfLast { it.mark == LINK }
        val target = LINK_TARGET.matchAt(source, position)
        if (opening >= 0 && target != null && out.substring(openings[opening].at + LINK.length).isNotBlank()) {
            close(opening, TextStyle.LINK, target.groupValues[1])
            openings.removeAll { it.mark == LINK } // a link does not contain another one
            position += target.value.length
        } else {
            if (source.startsWith("](", position)) unmatched += source
            if (opening >= 0) openings.removeAt(opening)
            out.append(source[position++])
        }
    }

    private fun open(mark: String) {
        openings += Opening(mark, out.length)
        out.append(mark)
    }

    /** Turns the text since the opening mark at [index] into a span; opening marks after it stay plain text. */
    private fun close(index: Int, style: TextStyle, url: String? = null) {
        abandonFrom(index + 1)
        val opening = openings.removeAt(index)
        val length = opening.mark.length
        out.delete(opening.at, opening.at + length)
        spans.replaceAll { if (it.start > opening.at) it.copy(start = it.start - length, end = it.end - length) else it }
        spans += TextSpan(opening.at, out.length, style, url)
    }

    /** A lone "[" is ordinary text, so only a star left over is reported. */
    private fun abandonFrom(index: Int) {
        val abandoned = openings.subList(index, openings.size)
        abandoned.filter { it.mark != LINK }.forEach { _ -> unmatched += source }
        abandoned.clear()
    }

    private companion object {
        const val BOLD = "**"
        const val ITALIC = "*"
        const val LINK = "["
        val LINK_TARGET = Regex("\\]\\((https://[^\\s()]+)\\)")
    }
}

/** Styles parsed blocks with the colours of [palette]. [listIndent] is the width in pixels of one list level. */
class MarkdownRenderer(
    private val palette: ColorPalette,
    private val listIndent: Int,
    private val onLinkClick: (String) -> Unit
) {

    fun render(blocks: List<MarkdownBlock>): Spanned {
        val out = SpannableStringBuilder()
        var previous: MarkdownBlock? = null
        for (block in blocks) {
            previous?.let { appendGap(out, it, block) }
            appendBlock(out, block)
            previous = block
        }
        return out
    }

    /** Ends the line of [previous] and adds an empty line, lower between list items. */
    private fun appendGap(out: SpannableStringBuilder, previous: MarkdownBlock, next: MarkdownBlock) {
        out.append("\n")
        val height = if (next is MarkdownBlock.ListItem && previous is MarkdownBlock.ListItem) 0.3f else 0.6f
        out.append("\n", RelativeSizeSpan(height), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun appendBlock(out: SpannableStringBuilder, block: MarkdownBlock) {
        val blockStart = out.length
        if (block is MarkdownBlock.ListItem) out.append(if (block.marker == "-") "•" else block.marker).append("\t")
        val textStart = out.length
        out.append(block.content.text)
        fun style(what: Any, start: Int = blockStart, end: Int = out.length) =
            out.setSpan(what, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        when (block) {
            is MarkdownBlock.Heading -> {
                style(StyleSpan(Typeface.BOLD))
                style(RelativeSizeSpan(HEADING_SIZES[block.level - 1]))
                style(ForegroundColorSpan(palette.textPrimary))
            }
            is MarkdownBlock.ListItem -> {
                val margin = listIndent * block.depth.coerceAtMost(MAX_SHOWN_DEPTH)
                style(LeadingMarginSpan.Standard(margin, margin + listIndent))
                style(TabStopSpan.Standard(listIndent))
            }
            is MarkdownBlock.Paragraph -> Unit
        }
        for (span in block.content.spans) {
            val what: Any = when (span.style) {
                TextStyle.BOLD -> StyleSpan(Typeface.BOLD)
                TextStyle.ITALIC -> StyleSpan(Typeface.ITALIC)
                TextStyle.LINK -> LinkSpan(span.url.orEmpty(), onLinkClick)
            }
            style(what, textStart + span.start, textStart + span.end)
        }
    }

    private class LinkSpan(url: String, private val onLinkClick: (String) -> Unit) : URLSpan(url) {
        override fun onClick(widget: View) = onLinkClick(url)
    }

    private companion object {
        /** Text size of heading levels 1 to 4 relative to the body text. */
        val HEADING_SIZES = floatArrayOf(1.6f, 1.35f, 1.15f, 1f)
        const val MAX_SHOWN_DEPTH = 4
    }
}
