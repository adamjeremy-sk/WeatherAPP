// Makes the texts of the U.S. National Weather Service readable on a phone: they are wrapped at some 70 characters.
package com.weatherapp.libre.alerts.providers.nws

/** A line break that is no end of a paragraph, does not follow "..." and has no paragraph, list entry or "..." after it. */
private val WRAP = Regex("""(?<!\n|\.\.\.)\n(?!\n|\* |- |\.\.\.)""")

private val SPACE_BEFORE_BREAK = Regex("""[ \t\r]+\n""")

/** [text] with the breaks inside its sentences joined; its paragraphs, such as "* WHAT...", and its lists stay as they are. */
internal fun joinWrappedLines(text: String): String = text.replace(SPACE_BEFORE_BREAK, "\n").replace(WRAP, " ").trim()
