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
    val value: Int
)
