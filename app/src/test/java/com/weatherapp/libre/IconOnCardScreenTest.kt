// Tests that the condition icons of the app are seen on every theme: current weather, hours and days.
package com.weatherapp.libre

import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.theme.ColorPalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.util.Locale

/**
 * Null when [color] is the right one for a condition icon: the primary colour where that has 3:1 against both kinds of
 * card, else the colour of the secondary text, and in either case 3:1 against both.
 */
fun conditionIconFailure(palette: ColorPalette, color: Int): String? {
    val cards = listOf(palette.surfaceCard, palette.surfaceCardSecondary)
    fun weakest(of: Int) = cards.minOf { ColorUtils.calculateContrast(of, it) }
    val expected = if (weakest(palette.brandPrimary) >= 3.0) palette.brandPrimary else palette.textSecondary
    return when {
        weakest(color) < 3.0 -> "contrast %.2f".format(Locale.US, weakest(color))
        color != expected -> "not the colour of the rule"
        else -> null
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IconOnCardScreenTest {

    private var screen: MainScreenHarness? = null

    @After
    fun close() {
        screen?.close()
    }

    @Test
    fun theConditionIconsOfTheAppAreSeenOnEveryTheme() {
        val failures = mutableListOf<String>()
        for (theme in LocationPreferences.THEME_LIGHT..LocationPreferences.THEME_HARDY_HERON) {
            screen?.close()
            val screen = MainScreenHarness().also { screen = it }
            screen.preferences.saveThemeMode(theme)
            val fetched = minutesAgo(0)
            screen.preferences.storeForecast(edmonton, edmontonZone, fetched, 5.0)
            val main = screen.open()
            val palette = ColorPalette.forMode(screen.preferences.getThemeMode(), main)
            fun check(what: String, icon: ImageView) {
                val filter = icon.colorFilter
                val failure = if (filter == null) "no colour given" else {
                    conditionIconFailure(palette, ReflectionHelpers.getField(filter, "mColor"))
                }
                failure?.let { failures.add("theme $theme, $what: $it") }
            }

            // The card is coloured twice: when the forecast is shown, and when the theme is applied.
            val current = main.findViewById<ImageView>(R.id.ivMainConditionIcon)
            screen.await("the card") { current.drawable != null }
            check("current weather, forecast shown", current)
            current.clearColorFilter()
            main.themeManager.applyTheme(theme)
            check("current weather, theme applied", current)

            screen.tap(InlineSubTab.HOURLY)
            check("hours", screen.firstIcon(R.id.rvInlineHourly, R.id.ivHourlyConditionIcon))
            screen.tap(InlineSubTab.SEVEN_DAY)
            check("days", screen.firstIcon(R.id.rvForecast, R.id.ivWeatherIcon))
        }
        assertEquals(emptyList<String>(), failures)
    }

    private fun MainScreenHarness.firstIcon(listId: Int, iconId: Int): ImageView {
        val list = main.findViewById<RecyclerView>(listId)
        await("the list") { (list.adapter?.itemCount ?: 0) > 1 }
        val adapter = list.adapter!!

        @Suppress("UNCHECKED_CAST")
        val typed = adapter as RecyclerView.Adapter<RecyclerView.ViewHolder>
        val position = (0 until adapter.itemCount).first { adapter.getItemViewType(it) == 0 }
        val holder = typed.createViewHolder(FrameLayout(main), 0)
        typed.bindViewHolder(holder, position)
        return holder.itemView.findViewById(iconId)
    }
}
