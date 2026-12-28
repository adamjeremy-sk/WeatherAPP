// Writes the station names of the bundled list as people write them: whole words for the short forms, normal letters for names in capitals.
package com.weatherapp.libre.charts

import android.content.Context
import com.weatherapp.libre.R
import java.util.Locale

/** [wholeWords]: what stands for a short form, by the short form in capitals. */
class StationNames(private val wholeWords: Map<String, String> = emptyMap()) {

    fun written(name: String): String {
        val isInCapitals = name == name.uppercase(Locale.ROOT)
        var previous = ""
        return WORD.replace(name) { match ->
            val word = match.value
            val isFirst = match.range.first == 0 || name[match.range.first - 1] == '('
            val written = wholeWords[word.uppercase(Locale.ROOT)] ?: if (isInCapitals) inNormalLetters(word, previous, isFirst) else word
            previous = word
            written
        }
    }

    private fun inNormalLetters(word: String, previous: String, isFirst: Boolean): String {
        val small = word.lowercase(Locale.ROOT)
        return when {
            word in CODES -> word
            !isFirst && (word in SMALL_WORDS || (word == "LA" && previous in BEFORE_SMALL_ARTICLE)) -> small
            word.startsWith("D'") || word.startsWith("L'") -> (if (isFirst) word.take(2) else small.take(2)) + capitalised(small.drop(2))
            word.startsWith("MC") -> "Mc" + capitalised(small.drop(2))
            else -> capitalised(small)
        }
    }

    /** The first letter, also behind a mark: "'A'". */
    private fun capitalised(small: String): String {
        val first = small.indexOfFirst { it.isLetter() }
        return if (first < 0) small else small.take(first) + small[first].uppercase(Locale.ROOT) + small.drop(first + 1)
    }

    companion object {
        /** Short forms of the Canadian lists that are no words: networks, authorities, provinces, a number. */
        private val CODES = setOf(
            "AAFC", "AUT", "CAPMON", "CCG", "CDA", "CFB", "CFIA", "CS", "GSN", "INRS", "IV", "MRC", "NL", "ON", "PFRA", "RBG", "RCS", "SAR",
            "SPC", "UBCO", "VC"
        )

        private val SMALL_WORDS = setOf("OF", "AND", "AT", "DE", "DU", "DES", "SUR", "AU", "AUX", "À", "LE")

        /** After these the French article is small too: "Îles-de-la-Madeleine", but "La Ronge". */
        private val BEFORE_SMALL_ARTICLE = setOf("DE", "À", "SUR")

        private val WORD = Regex("[\\p{L}']+")

        fun of(context: Context) = StationNames(
            mapOf(
                "INTL" to R.string.station_word_international, "INT'L" to R.string.station_word_international,
                "ARPT" to R.string.station_word_airport, "APRT" to R.string.station_word_airport,
                "MUNI" to R.string.station_word_municipal, "RGNL" to R.string.station_word_regional,
                "CNTY" to R.string.station_word_county, "FLD" to R.string.station_word_field, "MEM" to R.string.station_word_memorial,
                "ISL" to R.string.station_word_island, "EXEC" to R.string.station_word_executive
            ).mapValues { (_, word) -> context.getString(word) }
        )
    }
}
