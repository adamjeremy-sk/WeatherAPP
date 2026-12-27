// Test helper: a context for a language with other letters, in which every text of the string files has a "ж" for each Latin letter, so that a Latin letter on the screen is one from the code.
package com.weatherapp.libre

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.view.ContextThemeWrapper

/** Use it with @Config(qualifiers = "ru"), so that Android gives the names of days and months in Russian. */
class OtherLettersContext(base: Context) : ContextWrapper(base) {

    @Suppress("DEPRECATION")
    private val resources = object : Resources(base.assets, base.resources.displayMetrics, base.resources.configuration) {

        override fun getText(id: Int): CharSequence = otherLetters(id, super.getText(id))

        override fun getQuantityText(id: Int, quantity: Int): CharSequence = otherLetters(id, super.getQuantityText(id, quantity))

        override fun getStringArray(id: Int): Array<String> = super.getStringArray(id).map { otherLetters(id, it).toString() }.toTypedArray()

        /** The letters of a date pattern stand for the parts of a date, and those of a %1$s for an argument. */
        private fun otherLetters(id: Int, text: CharSequence): CharSequence =
            if (getResourceEntryName(id).startsWith("date_pattern_")) text else LETTER_OR_ARGUMENT.replace(text) { if (it.value.length == 1) "ж" else it.value }
    }

    override fun getResources(): Resources = resources

    override fun getApplicationContext(): Context = this

    companion object {
        private val LETTER_OR_ARGUMENT = Regex("""%\d+\$[^a-zA-Z]*[a-zA-Z]|[a-zA-Z]""")

        /** For the rows of a list. */
        fun themed(base: Context): Context = ContextThemeWrapper(OtherLettersContext(base), R.style.Theme_WeatherAPP)

        fun hasLatinLetter(text: String): Boolean = text.any { it in 'a'..'z' || it in 'A'..'Z' }
    }
}
