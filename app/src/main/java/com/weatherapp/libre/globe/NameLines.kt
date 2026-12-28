// Divides the name of a place into lines that are about equally long, at its spaces and hyphens.
package com.weatherapp.libre.globe

/** A line that ends at a hyphen counts as this much wider: a space is the better place. */
private const val HYPHEN = 1.15f

/** A piece of a name ends after a space or a hyphen; a word stays whole. */
private val PIECES = Regex("""[^ \-–—]*(?:[ \-–—]+|$)""")

/**
 * [name] on as few lines as it needs for [mostWidth] with a line break between them; of all ways to divide it that with the
 * narrowest widest line. What [widthOf] says of a single word may be more than [mostWidth]: that word then has a line of its own.
 */
internal fun nameInLines(name: String, mostWidth: Float, widthOf: (String) -> Float): String {
    val pieces = PIECES.findAll(name).map { it.value }.filter { it.isNotEmpty() }.toList()
    if (pieces.size < 2 || widthOf(name) <= mostWidth) return name
    for (lines in 2..minOf(pieces.size, MOST_LINES)) {
        val best = divisions(pieces, lines).minBy { division ->
            division.withIndex().maxOf { (i, line) -> widthOf(line.trimEnd()) * if (i < division.lastIndex && !line.endsWith(' ')) HYPHEN else 1f }
        }
        val fits = best.all { widthOf(it.trimEnd()) <= mostWidth }
        if (fits || lines == minOf(pieces.size, MOST_LINES)) return best.joinToString("\n") { it.trimEnd() }
    }
    return name
}

private const val MOST_LINES = 4

/** All ways to put [pieces], in their order, on [lines] lines. */
private fun divisions(pieces: List<String>, lines: Int): List<List<String>> {
    if (lines == 1) return listOf(listOf(pieces.joinToString("")))
    return (1..pieces.size - lines + 1).flatMap { first ->
        divisions(pieces.drop(first), lines - 1).map { listOf(pieces.take(first).joinToString("")) + it }
    }
}
