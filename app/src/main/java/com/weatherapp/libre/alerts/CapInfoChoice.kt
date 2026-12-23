// Chooses which info blocks of a CAP message decide where it applies, how severe it is and whether it has ended, when it says the same in several languages.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.alerts.models.CapArea
import com.weatherapp.libre.alerts.models.CapInfo
import java.util.Locale

internal object CapInfoChoice {

    /**
     * The blocks of [all] in the language of [targetLocale], English or French; in a message without that language, those
     * in English, else those in the language of its first block. After them come the blocks in another language about an
     * area whose codes none of these has: that part was not translated, and it must not be missed. Areas without codes
     * cannot be compared, so then nothing is added; every recorded ECCC file has them.
     */
    fun choose(all: List<CapInfo>, targetLocale: String): List<CapInfo> {
        val wanted = if (targetLocale.lowercase(Locale.ROOT).startsWith("fr")) "fr" else "en"
        val language = listOf(wanted, "en").firstOrNull { candidate -> all.any { languageOf(it) == candidate } }
            ?: languageOf(all.firstOrNull() ?: return emptyList())
        val (chosen, others) = all.partition { languageOf(it) == language }
        val coveredAreas = chosen.flatMap { it.areaList }.map(::codesOf).toSet()
        if (emptySet() in coveredAreas) return chosen
        return chosen + others.filter { info -> info.areaList.map(::codesOf).any { it.isNotEmpty() && it !in coveredAreas } }
    }

    /** The codes of an area's places, which are the same in every language; empty for an area without codes. */
    fun codesOf(area: CapArea): Set<String> = area.geocodes.map { "${it.valueName}=${it.value}" }.toSet()

    private fun languageOf(info: CapInfo): String = info.language.trim().take(2).lowercase(Locale.ROOT)
}
