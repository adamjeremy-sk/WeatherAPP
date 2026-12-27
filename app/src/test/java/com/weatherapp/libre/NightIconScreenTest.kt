// Tests that clear, mainly clear and partly cloudy show the Moon at night at the place: card, hours and widget.
// The hours in Edmonton (53.5° N) that are chosen here are dark or light on every date: 00:00 to 03:00, and 12:00 to 14:00.
package com.weatherapp.libre

import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightIconScreenTest {

    private val screen = MainScreenHarness()

    @After
    fun close() = screen.close()

    private fun at(time: String): Instant = LocalDateTime.parse(time).atZone(edmontonZone).toInstant()

    private fun answer(fetched: Instant, code: Int): String =
        forecastJson(edmontonZone, fetched, 5.0).replace("\"weather_code\":3", "\"weather_code\":$code")
            .replace("\"temperature_2m\":[", "\"weather_code\":[${List(192) { code }.joinToString(",")}],\"temperature_2m\":[")

    private fun iconOf(view: View, id: Int): Int = shadowOf(view.findViewById<ImageView>(id).drawable).createdFromResId

    /** The card of a forecast that is old: it shows the weather of the moment it was fetched. */
    private fun cardIcon(time: String, code: Int): Int {
        val fetched = at(time)
        screen.preferences.storeForecastFile(edmonton, answer(fetched, code), fetched.toEpochMilli())
        screen.open()
        screen.awaitFailedLoad()
        return iconOf(screen.main.binding.root, R.id.ivMainConditionIcon)
    }

    @Test
    fun theCardShowsTheMoonAtNight() =
        assertEquals(R.drawable.ic_condition_clear_night, cardIcon("2026-01-15T02:00", 0))

    @Test
    fun theCardShowsTheSunByDay() =
        assertEquals(R.drawable.ic_condition_clear_sky, cardIcon("2026-01-15T13:00", 0))

    @Test
    fun theHoursShowTheMoonAtNightAndTheSunByDay() {
        val fetched = minutesAgo(0)
        screen.preferences.storeForecastFile(edmonton, answer(fetched, 2), fetched.toEpochMilli())
        screen.open()
        screen.tap(InlineSubTab.HOURLY)
        @Suppress("UNCHECKED_CAST")
        val adapter = screen.main.findViewById<RecyclerView>(R.id.rvInlineHourly).adapter as HourlyForecastAdapter
        screen.await("the hours") { adapter.itemCount > 30 }

        val holder = adapter.createViewHolder(FrameLayout(screen.main), 0) as HourlyForecastAdapter.RowViewHolder
        val icons = (0 until adapter.itemCount).filter { adapter.getItemViewType(it) == 0 }.map {
            adapter.bindViewHolder(holder, it)
            holder.binding.tvHourlyTime.text.toString() to iconOf(holder.binding.root, R.id.ivHourlyConditionIcon)
        }
        fun iconsAt(vararg times: String) = icons.filter { it.first in times }.map { it.second }.toSet()
        assertEquals(setOf(R.drawable.ic_condition_partly_cloudy_night), iconsAt("12:00 AM", "1:00 AM", "2:00 AM", "3:00 AM", "00:00", "01:00", "02:00", "03:00"))
        assertEquals(setOf(R.drawable.ic_condition_partly_cloudy), iconsAt("12:00 PM", "1:00 PM", "2:00 PM", "12:00", "13:00", "14:00"))
        assertTrue(icons.toString(), icons.size > 30)
    }

    private fun widgetIcon(time: String, code: Int): Int {
        val now = at(time)
        screen.preferences.storeForecastFile(edmonton, answer(now, code), now.toEpochMilli())
        return iconOf(drawWidgetAt(screen.app, now), R.id.iv_widget_condition_icon)
    }

    @Test
    fun theWidgetShowsTheMoonAtNight() =
        assertEquals(R.drawable.ic_condition_mainly_clear_night, widgetIcon("2026-01-15T02:00", 1))

    @Test
    fun theWidgetShowsTheSunByDay() =
        assertEquals(R.drawable.ic_condition_mainly_clear, widgetIcon("2026-01-15T13:00", 1))
}
