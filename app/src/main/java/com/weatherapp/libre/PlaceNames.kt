// Says in which language places are searched, and under which name the province of a Canadian place is stored, whatever that language is.
package com.weatherapp.libre

import java.util.Locale

/** The app's language as the place search wants it: two letters. English when it has only a code of three. */
internal fun placeSearchLanguage(): String =
    // The tag, because Locale.language may still have Android's old codes, such as "in" for "id".
    Locale.getDefault().toLanguageTag().substringBefore('-').takeIf { it.length == 2 } ?: "en"

/**
 * The provinces and territories by the number that they have as `admin1_id` in every answer of the place search, the same
 * in each language (recorded on 2026-12-27, `CanadianProvinceTest`). The names are ones that `EcccDatamart.regionOf`
 * knows: it chooses by them where the warnings for a place are looked for.
 */
internal enum class CanadianProvince(val admin1Id: Long, val englishName: String, val frenchName: String) {
    ON(6093943, "Ontario", "Ontario"),
    QC(6115047, "Quebec", "Québec"),
    MB(6065171, "Manitoba", "Manitoba"),
    SK(6141242, "Saskatchewan", "Saskatchewan"),
    AB(5883102, "Alberta", "Alberta"),
    BC(5909050, "British Columbia", "Colombie-Britannique"),
    YT(6185811, "Yukon", "Yukon"),
    NT(6091069, "Northwest Territories", "Territoires du Nord-Ouest"),
    NU(6091732, "Nunavut", "Nunavut"),
    NS(6091530, "Nova Scotia", "Nouvelle-Écosse"),
    NB(6087430, "New Brunswick", "Nouveau-Brunswick"),
    PE(6113358, "Prince Edward Island", "Île-du-Prince-Édouard"),
    NL(6354959, "Newfoundland and Labrador", "Terre-Neuve-et-Labrador")
}

/**
 * The region to store with a found place: for a Canadian one the French name of its province on a French phone and else
 * the English one, for any other place the name as it came.
 */
internal fun regionToStore(result: GeocodingResult): String? {
    val province = CanadianProvince.entries.find { it.admin1Id == result.admin1Id }
        ?.takeIf { result.countryCode.equals("CA", ignoreCase = true) } ?: return result.admin1
    return if (placeSearchLanguage() == "fr") province.frenchName else province.englishName
}
