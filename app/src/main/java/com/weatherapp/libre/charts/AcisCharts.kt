// The requests of the charts to data.rcc-acis.org, the Regional Climate Centers of NOAA: a U.S. station's days, normals and records.
package com.weatherapp.libre.charts

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.time.LocalDate
import java.time.MonthDay

internal object AcisCharts {

    const val URL = "https://data.rcc-acis.org/StnData"

    private const val VALUES = """{"name":"maxt"},{"name":"mint"},{"name":"pcpn"},{"name":"snow"}"""
    private const val NORMALS = """{"name":"maxt","normal":"1"},{"name":"mint","normal":"1"}"""

    private const val MM_PER_INCH = 25.4
    private const val CM_PER_INCH = 2.54

    fun daysRequest(stationId: String, from: LocalDate, to: LocalDate) =
        """{"sid":"$stationId","sdate":"$from","edate":"$to","elems":[$VALUES]}"""

    fun normalsRequest(stationId: String) =
        """{"sid":"$stationId","sdate":"${NormalRanges.FIRST_YEAR}-01-01","edate":"${NormalRanges.LAST_YEAR}-12-31",""" +
            """"elems":[$VALUES,$NORMALS]}"""

    fun recordsRequest(stationId: String): String {
        fun element(name: String, reduce: String) = """{"name":"$name","interval":"dly","duration":1,""" +
            """"smry":{"reduce":"$reduce","add":"date"},"smry_only":1,"groupby":"year"}"""
        return """{"sid":"$stationId","sdate":"por","edate":"por","elems":[${element("maxt", "max")},${element("mint", "min")}]}"""
    }

    /** Fahrenheit and inches in the answer; `T` is a trace, `M` and everything else that is no number is not known. */
    fun days(answer: JsonObject): Map<LocalDate, DayValues> = rows(answer).map { row ->
        DayValues(
            date = LocalDate.parse(row.text(0)),
            temperatureMax = celsius(row.text(1)),
            temperatureMin = celsius(row.text(2)),
            precipitationMm = inches(row.text(3))?.times(MM_PER_INCH),
            snowCm = inches(row.text(4))?.times(CM_PER_INCH)
        )
    }.filter { it != DayValues(it.date) }.associateBy { it.date }

    /**
     * The official normals of each day, with the mean precipitation and the extremes of the answer's years. Null when the
     * service does not know the station or has no normal for every day of the year.
     */
    fun normals(answer: JsonObject): Map<MonthDay, NormalDay>? {
        // Only the years of the range, whatever else an answer holds.
        val days = days(answer).filterKeys { it.year in NormalRanges.FIRST_YEAR..NormalRanges.LAST_YEAR }
        val normals = mutableMapOf<MonthDay, Pair<Double, Double>>()
        for (row in rows(answer)) {
            val max = celsius(row.text(5)) ?: continue
            val min = celsius(row.text(6)) ?: continue
            normals[MonthDay.from(LocalDate.parse(row.text(0)))] = max to min
        }
        val calendar = NormalRanges.calendar
        if (normals.size != calendar.size) return null
        val byDay = days.values.groupBy { MonthDay.from(it.date) }
        return calendar.indices.mapNotNull { index ->
            val day = byDay[calendar[index]].orEmpty()
            val warmest = day.filter { it.temperatureMax != null }.maxByOrNull { it.temperatureMax!! } ?: return@mapNotNull null
            val coldest = day.filter { it.temperatureMin != null }.minByOrNull { it.temperatureMin!! } ?: return@mapNotNull null
            val precipitation = NormalRanges.around(index).flatMap { byDay[it].orEmpty() }.mapNotNull { it.precipitationMm }
            val (max, min) = normals.getValue(calendar[index])
            calendar[index] to NormalDay(
                meanMax = max,
                meanMin = min,
                meanPrecipitationMm = if (precipitation.isEmpty()) null else precipitation.average(),
                warmest = warmest.temperatureMax!!,
                warmestYear = warmest.date.year,
                coldest = coldest.temperatureMin!!,
                coldestYear = coldest.date.year
            )
        }.toMap()
    }

    /** The records of each day of the year, listed from January 1 with February 29. */
    fun records(answer: JsonObject): Map<MonthDay, RecordDay> {
        val summary = answer.getAsJsonArray("smry") ?: return emptyMap()
        val highs = summary[0].asJsonArray
        val lows = summary[1].asJsonArray
        return NormalRanges.calendar.withIndex().mapNotNull { (i, day) ->
            val high = highs[i].asJsonArray
            val low = lows[i].asJsonArray
            val record = RecordDay(celsius(high.text(0)), year(high), celsius(low.text(0)), year(low))
            if (record.high == null && record.low == null) null else day to record
        }.toMap()
    }

    /** Empty for a station that the service does not know: its answer then has an error and no data. */
    private fun rows(answer: JsonObject): List<JsonArray> = answer.getAsJsonArray("data")?.map { it.asJsonArray }.orEmpty()

    private fun JsonArray.text(i: Int): String = get(i).asString

    private fun year(record: JsonArray): Int? = record.text(1).take(4).toIntOrNull()

    private fun celsius(fahrenheit: String): Double? = fahrenheit.toDoubleOrNull()?.let { (it - 32) * 5 / 9 }

    private fun inches(text: String): Double? = if (text == "T") 0.0 else text.toDoubleOrNull()
}
