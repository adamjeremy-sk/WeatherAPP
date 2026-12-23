// Chooses the info block of a warning message that counts at a place, in the language of the phone.
package com.weatherapp.libre.alerts.providers.meteoalarm

import com.weatherapp.libre.alerts.models.AlertSeverity
import java.util.Locale

/**
 * A message has one block per language, and more when its areas differ in level. Only the blocks listed for the areas
 * that hold the place count, and of those the most severe one in force; the language is chosen last.
 */
object MeteoGateInfoChoice {

    class Choice(val info: MeteoGateCapInfo, val area: MeteoGateArea)

    /** Null when the message has no block. [areas] are the areas of the warning that hold the place, at least one. */
    fun choose(message: MeteoGateDetailedCap, areas: List<MeteoGateArea>, phoneLanguage: String, nowMillis: Long): Choice? {
        val infos = message.info.orEmpty()
        val candidates = LinkedHashMap<Int, MeteoGateArea>()
        for (area in areas) {
            // An area whose blocks are not known can belong to any of them.
            val indices = area.indexInfos.filter { it in infos.indices }.ifEmpty { infos.indices.toList() }
            for (index in indices) candidates.putIfAbsent(index, area)
        }
        fun rank(index: Int): Int = (if (hasExpired(infos[index], nowMillis)) 0 else 100) + (severityOf(infos[index])?.ordinal ?: -1)

        val best = candidates.keys.maxOfOrNull { rank(it) } ?: return null
        val choices = LinkedHashMap<Int, MeteoGateArea>()
        for ((index, area) in candidates) if (rank(index) == best) choices[index] = area
        for ((index, area) in choices.toMap()) {
            for (same in translationsOf(infos, index)) if (rank(same) == best) choices.putIfAbsent(same, area)
        }
        val wanted = baseLanguage(phoneLanguage)
        val index = choices.keys.firstOrNull { baseLanguage(infos[it].language) == wanted }
            ?: choices.keys.firstOrNull { baseLanguage(infos[it].language) == "en" }
            ?: choices.keys.first()
        return Choice(infos[index], choices.getValue(index))
    }

    /**
     * The blocks that say the same as the block [index] in other languages, which may not have been listed: when two
     * languages have as many blocks, the first of one belongs to the first of the other, and so on.
     */
    private fun translationsOf(infos: List<MeteoGateCapInfo>, index: Int): List<Int> {
        val byLanguage = infos.indices.groupBy { baseLanguage(infos[it].language) }
        val own = byLanguage.getValue(baseLanguage(infos[index].language))
        return byLanguage.values.filter { it !== own && it.size == own.size }.map { it[own.indexOf(index)] }
    }

    /** False when there is no expiry or it cannot be read, as in GlobalAlertCache. */
    fun hasExpired(info: MeteoGateCapInfo, nowMillis: Long): Boolean =
        MeteoGateReplacements.instantOf(info.expires)?.let { it.toEpochMilli() <= nowMillis } ?: false

    /** "fr" for "fr-FR". Norwegian is one language here: messages say "no", phones say "nb" or "nn". */
    private fun baseLanguage(tag: String?): String? =
        when (val language = tag?.trim()?.substringBefore('-')?.substringBefore('_')?.lowercase(Locale.US)) {
            "nb", "nn" -> "no"
            else -> language
        }

    /** Null for green and for a level that is not known. */
    fun severityOf(info: MeteoGateCapInfo): AlertSeverity? = parseSeverity(info.parameter, info.severity)

    private fun parseSeverity(
        parameters: List<MeteoGateCapParameter>?,
        fallbackSeverityStr: String?
    ): AlertSeverity? {
        val levelParam = parameters?.firstOrNull {
            it.valueName.equals("awareness_level", ignoreCase = true)
        }?.value?.trim()

        if (!levelParam.isNullOrBlank()) {
            val lowerParam = levelParam.lowercase(Locale.US)
            when {
                lowerParam.startsWith("4") || lowerParam.contains("level 4") || lowerParam.contains("red") || lowerParam.contains("extreme") -> {
                    return AlertSeverity.RED
                }
                lowerParam.startsWith("3") || lowerParam.contains("level 3") || lowerParam.contains("orange") || lowerParam.contains("severe") -> {
                    return AlertSeverity.ORANGE
                }
                lowerParam.startsWith("2") || lowerParam.contains("level 2") || lowerParam.contains("yellow") || lowerParam.contains("moderate") -> {
                    return AlertSeverity.YELLOW
                }
                lowerParam.startsWith("1") || lowerParam.contains("level 1") || lowerParam.contains("green") || lowerParam.contains("minor") -> {
                    return null
                }
            }
        }

        val sev = fallbackSeverityStr?.trim()?.lowercase(Locale.US) ?: return null
        return when {
            sev.contains("extreme") || sev.contains("red") -> AlertSeverity.RED
            sev.contains("severe") || sev.contains("orange") -> AlertSeverity.ORANGE
            sev.contains("moderate") || sev.contains("yellow") -> AlertSeverity.YELLOW
            else -> null
        }
    }
}
