// Knows in which folders of the ECCC Datamart the alerts for a Canadian location are filed.
package com.weatherapp.libre.alerts.providers

import com.weatherapp.libre.LocationItem
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure functions: no network, no Android classes.
 *
 * Sources of the folder layout, the office table and the file names:
 * - DOC: ECCC, "Alerts on MSC Datamart",
 *   https://eccc-msc.github.io/open-data/msc-data/alerts/readme_alerts-datamart_en/ , read 2026-12-14.
 * - RET: ECCC, "MSC Datamart", https://eccc-msc.github.io/open-data/msc-datamart/readme_en/ , read
 *   2026-12-14: each of the last 30 days is kept under `YYYYMMDD/WXO-DD/`.
 * - LIVE: survey of dd.weather.gc.ca on 2026-12-15 UTC: all 2,471 CAP files listed for 20261115 to
 *   20261215, and the location codes in them, of any length.
 */
object EcccDatamart {

    /** Tornado warnings, severe thunderstorm warnings and tsunami alerts of every province (DOC). */
    private const val LAND = "LAND"

    /**
     * One province or territory and the offices that file its alerts, first choice first.
     * [province] is null for a Canadian location whose province is not recognized.
     */
    data class Region(val province: String?, val offices: List<String>) {
        /** The office part of the memo key. */
        val memoOffice: String get() = if (province == null) "CA" else offices.first()
    }

    private val NAMES_BY_REGION: Map<Region, List<String>> = mapOf(
        Region("ON", listOf("CWTO")) to listOf("Ontario"), // LIVE
        // LIVE for all three: CWTO files every alert for Gatineau, CWHX every one for Îles-de-la-Madeleine.
        Region("QC", listOf("CWUL", "CWTO", "CWHX")) to listOf("Quebec"),
        Region("MB", listOf("CWWG")) to listOf("Manitoba"), // LIVE
        Region("SK", listOf("CWWG")) to listOf("Saskatchewan"), // LIVE
        // CWWG: LIVE. CWEG (Edmonton): listed in DOC, no file in 31 days of LIVE, kept as a second look.
        Region("AB", listOf("CWWG", "CWEG")) to listOf("Alberta"),
        Region("BC", listOf("CWVR")) to listOf("British Columbia", "Colombie-Britannique"), // LIVE
        Region("YT", listOf("CWVR")) to listOf("Yukon"), // LIVE
        Region("NT", listOf("CWNT")) to listOf("Northwest Territories", "Territoires du Nord-Ouest"), // LIVE
        Region("NU", listOf("CWNT")) to listOf("Nunavut"), // LIVE
        Region("NS", listOf("CWHX")) to listOf("Nova Scotia", "Nouvelle-Écosse"), // LIVE
        Region("NB", listOf("CWHX")) to listOf("New Brunswick", "Nouveau-Brunswick"), // LIVE
        Region("PE", listOf("CWHX")) to listOf("Prince Edward Island", "PEI", "Île-du-Prince-Édouard"), // LIVE
        Region("NL", listOf("CWHX", "CYQX")) to // LIVE for both
            listOf("Newfoundland and Labrador", "Newfoundland", "Terre-Neuve-et-Labrador")
    )

    /** Every region under its 2-letter code and its names, all normalized. */
    private val REGION_BY_NAME: Map<String, Region> = NAMES_BY_REGION.flatMap { (region, names) ->
        (names + region.province.orEmpty()).map { normalize(it) to region }
    }.toMap()

    private val UNRECOGNIZED_PROVINCE = Region(null, NAMES_BY_REGION.keys.flatMap { it.offices }.distinct())

    private val CANADA = setOf("ca", "can", "canada")

    private val LAND_FILE_NAME = Regex("""^T_([A-Z]{2})CN00_C_LAND_""")

    private val PROVINCE_CODES: Set<String> = NAMES_BY_REGION.keys.mapNotNull { it.province }.toSet()

    /** The provinces and territories next to each one, by land or across water (map of Canada). */
    private val NEIGHBOURS: Map<String, Set<String>> = listOf(
        "BC" to "AB", "BC" to "YT", "BC" to "NT", "AB" to "SK", "AB" to "NT",
        "SK" to "MB", "SK" to "NT", "MB" to "ON", "MB" to "NU", "ON" to "QC",
        "QC" to "NB", "QC" to "NL", "QC" to "NS", "QC" to "PE", "NB" to "NS",
        "NB" to "PE", "NS" to "PE", "NS" to "NL", "YT" to "NT", "NT" to "NU"
    ).flatMap { (one, other) -> listOf(one to other, other to one) }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.toSet() }

    /**
     * The region whose folders hold the alerts for [location], or null when it is not in Canada.
     * A location in Canada whose province is not recognized gets every office, so that it is never
     * silently without coverage; the polygon match then keeps only the alerts that concern it.
     */
    fun regionOf(location: LocationItem): Region? {
        val countryNames = listOfNotNull(location.countryCode, location.country).filter { it.isNotBlank() }
        val isInCanada = countryNames.any { normalize(it) in CANADA }
        if (!isInCanada && countryNames.isNotEmpty()) return null

        // Whole names only: "ON" is also inside "Yukon" and "Edmonton".
        val candidates = listOfNotNull(location.admin1) + location.displayName.split(",")
        return candidates.firstNotNullOfOrNull { REGION_BY_NAME[normalize(it)] }
            ?: UNRECOGNIZED_PROVINCE.takeIf { isInCanada }
    }

    /** The folders to list for [region] on the UTC day [date]; the same pattern holds for today and earlier days. */
    fun folderUrls(region: Region, date: LocalDate): List<String> {
        val day = date.format(DateTimeFormatter.BASIC_ISO_DATE)
        return (region.offices + LAND).map { "https://dd.weather.gc.ca/$day/WXO-DD/alerts/cap/$day/$it/" }
    }

    /**
     * False only for a file in LAND whose name carries the code of a province or territory that is neither
     * the region's own nor one of its neighbours: some ECCC areas lie in two provinces (Lloydminster).
     * Files in the office folders, and LAND files with any other name or code (tsunami alerts may carry
     * another header; water body codes are described only for WATR), are always kept. When the province is
     * not recognized, no code rules a file out.
     */
    fun mayConcern(region: Region, fileUrl: String): Boolean {
        if ("/$LAND/" !in fileUrl || region.province == null) return true
        val code = LAND_FILE_NAME.find(fileUrl.substringAfterLast("/"))?.groupValues?.get(1)
        return code == null || code == region.province || code !in PROVINCE_CODES ||
                code in NEIGHBOURS[region.province].orEmpty()
    }

    private fun normalize(name: String): String =
        Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .lowercase(Locale.ROOT)
}
