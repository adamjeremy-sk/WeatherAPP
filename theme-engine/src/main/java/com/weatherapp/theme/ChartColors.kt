// The colours of the charts under one theme: the light of the place behind them, the lines and bars, and what is written on them.
package com.weatherapp.theme

data class ChartColors(
    /** The grounds, by the light at the place. What stands on them can be told from each of the four. */
    val night: Int,
    val twilight: Int,
    val golden: Int,
    val day: Int,
    /** What happened, and the forecast that goes on from it. */
    val happened: Int,
    /** What was forecast the day before. */
    val before: Int,
    val rain: Int,
    /** Words and numbers beside the chart and on it. */
    val label: Int,
    val value: Int,
    /** The highest and the lowest temperature of the days. */
    val high: Int,
    val low: Int,
    /** The band of the normal values behind them. */
    val normal: Int,
    /** A day of the calendar: as normal, and as far warmer or colder than normal as the colours go. */
    val even: Int,
    val warm: Int,
    val cold: Int
)
