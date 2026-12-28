// Works out the normal range of each day of the year from 30 years of days, and keeps it as a small file.
package com.weatherapp.libre.charts

import com.google.gson.JsonObject
import com.weatherapp.libre.charts.OpenMeteoCharts.numberAt
import java.time.LocalDate
import java.time.MonthDay

internal object NormalRanges {

    const val FIRST_YEAR = 1996
    const val LAST_YEAR = 2025

    /** The years of each request. */
    val PIECES = listOf(1996..2005, 2006..2015, 2016..2025)

    /** The days on each side of a day whose values count for its means. */
    private const val AROUND = 7

    class PastDay(val date: LocalDate, val max: Double?, val min: Double?, val precipitation: Double?)

    /** The days of [years] in an answer of the archive; null unless all of them are there and nine in ten have values. */
    fun piece(answer: JsonObject, years: IntRange): List<PastDay>? {
        val daily = answer.getAsJsonObject("daily")
        val days = daily.getAsJsonArray("time").mapIndexed { i, time ->
            fun number(name: String) = daily.getAsJsonArray(name).numberAt(i)
            PastDay(
                LocalDate.parse(time.asString),
                number("temperature_2m_max"), number("temperature_2m_min"),
                daily.getAsJsonArray("precipitation_sum")?.numberAt(i)
            )
        }
        val expected = years.sumOf { LocalDate.of(it, 1, 1).lengthOfYear() }
        val complete = days.size == expected && days.first().date.year == years.first && days.last().date.year == years.last
        return days.takeIf { complete && days.count { it.max != null && it.min != null } * 10 >= expected * 9 }
    }

    /** The days of a leap year, so that February 29 has its place among the days around. */
    val calendar: List<MonthDay> = generateSequence(LocalDate.of(2000, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2000 }
        .map { MonthDay.from(it) }.toList()

    /** The 15 days around the one at [index] of the calendar. */
    fun around(index: Int): List<MonthDay> = (-AROUND..AROUND).map { calendar[(index + it).mod(calendar.size)] }

    fun range(days: List<PastDay>): Map<MonthDay, NormalDay> {
        val byDay = days.groupBy { MonthDay.from(it.date) }
        return calendar.indices.mapNotNull { index ->
            val around = around(index).flatMap { byDay[it].orEmpty() }
            val day = byDay[calendar[index]].orEmpty()
            val warmest = day.filter { it.max != null }.maxByOrNull { it.max!! } ?: return@mapNotNull null
            val coldest = day.filter { it.min != null }.minByOrNull { it.min!! } ?: return@mapNotNull null
            val precipitation = around.mapNotNull { it.precipitation }
            calendar[index] to NormalDay(
                meanMax = around.mapNotNull { it.max }.average(),
                meanMin = around.mapNotNull { it.min }.average(),
                meanPrecipitationMm = if (precipitation.isEmpty()) null else precipitation.average(),
                warmest = warmest.max!!,
                warmestYear = warmest.date.year,
                coldest = coldest.min!!,
                coldestYear = coldest.date.year
            )
        }.toMap()
    }

    fun encodePiece(days: List<PastDay>): String =
        days.joinToString("\n") { "${it.date}\t${it.max ?: ""}\t${it.min ?: ""}\t${it.precipitation ?: ""}" }

    fun decodePiece(text: String?): List<PastDay>? = decode(text) { c ->
        PastDay(LocalDate.parse(c[0]), c[1].toDoubleOrNull(), c[2].toDoubleOrNull(), c[3].toDoubleOrNull())
    }

    /** The first line says the basis, then one line a day. */
    fun encode(range: NormalRange): String {
        val basis = when (val b = range.basis) {
            is RangeBasis.Adjusted -> "adjusted\t${b.stationName}\t${b.distanceKm}"
            is RangeBasis.Official -> "official\t${b.stationName}\t${b.distanceKm}"
            RangeBasis.NotAdjusted -> "not-adjusted"
            RangeBasis.Estimate -> "estimate"
        }
        return basis + "\n" + range.days.entries.joinToString("\n") { (day, n) ->
            "$day\t${n.meanMax}\t${n.meanMin}\t${n.meanPrecipitationMm ?: ""}\t" +
                "${n.warmest}\t${n.warmestYear}\t${n.coldest}\t${n.coldestYear}"
        }
    }

    fun decodeRange(text: String?): NormalRange? {
        val lines = decode(text) { it } ?: return null
        return try {
            val head = lines.first()
            val basis = when (head[0]) {
                "adjusted" -> RangeBasis.Adjusted(head[1], head[2].toDouble())
                "official" -> RangeBasis.Official(head[1], head[2].toDouble())
                "not-adjusted" -> RangeBasis.NotAdjusted
                "estimate" -> RangeBasis.Estimate
                else -> return null
            }
            val days = lines.drop(1).associate { c ->
                MonthDay.parse(c[0]) to NormalDay(
                    c[1].toDouble(), c[2].toDouble(), c[3].toDoubleOrNull(), c[4].toDouble(), c[5].toInt(), c[6].toDouble(), c[7].toInt()
                )
            }
            NormalRange(days, basis)
        } catch (e: RuntimeException) {
            null
        }
    }

    /** A damaged file reads as no file. */
    private fun <T> decode(text: String?, read: (List<String>) -> T): List<T>? = try {
        text?.lineSequence()?.filter { it.isNotEmpty() }?.map { read(it.split('\t')) }?.toList()
    } catch (e: RuntimeException) {
        null
    }
}
