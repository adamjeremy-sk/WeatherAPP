// Test helper: the texts of the app in its language that need the most room, of those that depend on the weather, the place or the date.
package com.weatherapp.libre

import android.content.Context
import com.weatherapp.libre.lunar.LunarPhaseCategory
import com.weatherapp.libre.lunar.getNameRes

class LongestTexts(private val context: Context) {

    /** The longest of [texts], and the one with the longest word. */
    private fun longest(texts: List<String>): List<String> =
        listOf(texts.maxBy { it.length }, texts.maxBy { text -> text.split(' ').maxOf { it.length } }).distinct()

    private fun of(vararg ids: Int): List<String> = longest(ids.map(context::getString))

    /** The codes of the weather, those with the longest words first; one for each text. */
    val weatherCodes: List<Int> = listOf(0, 1, 2, 3, 45, 51, 56, 61, 63, 65, 66, 71, 73, 75, 77, 80, 85, 95, 96)
        .sortedByDescending { words(it).length }

    private fun words(code: Int) = WeatherCodeUtils.getWeatherDescription(context, code)

    val weather: List<String> = longest(weatherCodes.map(::words))
    val airQuality: List<String> = longest(listOf(45, 95, 145, 195, 295, 495).map { UnitUtils.formatAqi(context, it) })
    val uv: List<String> = longest(listOf(2.0, 5.0, 7.0, 10.5, 12.5).map { UnitUtils.formatUvIndex(context, it) })
    val sunrise: List<String> = of(R.string.label_no_sunrise)
    val sunset: List<String> = of(R.string.label_no_sunset)
    val moon: List<String> = longest(LunarPhaseCategory.entries.map { context.getString(it.getNameRes()) })
    val phasesOfLight: List<String> = SolarPhaseKind.entries.map { SolarPhaseDetail(1, "", it, "", "", "").getDisplayName(context) }.distinct()
    val phasesOnWidget: List<String> = longest(
        phasesOfLight.filterNot { it in twilights } + twilightsOnWidget.map(context::getString)
    )
    private val twilights get() = listOf(R.string.phase_civil_twilight, R.string.phase_nautical_twilight, R.string.phase_astronomical_twilight).map(context::getString)
    private val twilightsOnWidget
        get() = listOf(R.string.widget_phase_civil_twilight, R.string.widget_phase_nautical_twilight, R.string.widget_phase_astronomical_twilight)
    val quality: List<String> = of(R.string.rating_excellent, R.string.rating_good, R.string.rating_moderate, R.string.rating_poor)
    val solunar: List<String> = of(R.string.rating_excellent, R.string.rating_good, R.string.rating_fair, R.string.rating_poor).map { "100 • $it" }
    val night: List<String> = of(
        R.string.vis_bright_night, R.string.vis_moderate_light, R.string.vis_low_light, R.string.vis_minimal_light, R.string.vis_no_natural_light
    )
    val duration: String = shortDuration(context, 23 * 60 + 59)
}
