// The colours of the charts under one theme: the ground, the lines and bars, and what is written on them.
package com.weatherapp.theme

data class ChartColors(
    /** The ground of the hours: one quiet colour, a little darker from sunset to sunrise, to be felt more than seen. */
    val night: Int,
    val day: Int,
    /** The column of today among the days, and the ground of a sentence on a chart. */
    val today: Int,
    /** What happened, and the forecast that goes on from it: the accent of the theme. */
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
    /** The band of the 30-year averages behind them. */
    val normal: Int,
    /** A day of the calendar: as the average, and as far warmer or colder than average as the colours go. */
    val even: Int,
    val warm: Int,
    val cold: Int
)
