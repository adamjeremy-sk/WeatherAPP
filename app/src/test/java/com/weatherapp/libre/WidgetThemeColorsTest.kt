// Tests the colours of the three widgets: the system theme source follows the phone's light or dark look and stays readable.
package com.weatherapp.libre

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetThemeColorsTest {

    private lateinit var context: Context
    private lateinit var widgetPrefs: WidgetPreferences

    private val light = BoutiqueThemeEngine.LIGHT_PALETTE
    private val dark = BoutiqueThemeEngine.DARK_PALETTE

    private val layouts = listOf(
        WeatherWidgetProvider4x2::class.java to R.layout.widget_layout_4x2,
        WeatherWidgetProvider4x1::class.java to R.layout.widget_layout_4x1,
        WeatherWidgetProvider2x1::class.java to R.layout.widget_layout_2x1
    )

    private val pillFrames = listOf(R.id.btn_widget_tab_0, R.id.btn_widget_tab_1, R.id.btn_widget_tab_2, R.id.btn_widget_tab_3)
    private val pillBgs = listOf(R.id.iv_pill_bg_0, R.id.iv_pill_bg_1, R.id.iv_pill_bg_2, R.id.iv_pill_bg_3)

    /** The alpha of bg_widget_feature_box, which the colour filter keeps. */
    private val featureBoxAlpha = 0x1A

    private val toronto = LocationItem(
        id = 1L, name = "Toronto", admin1 = "", country = "Canada", countryCode = "CA",
        latitude = 43.6532, longitude = -79.3832, elevationMeters = 76.0
    )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        // Creating a widget enqueues a sync, which does nothing here, so no test touches the network.
        initializeWorkManagerWithoutWidgetSync(context)
        for (name in listOf("weather_location_prefs", "widget_prefs")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
        widgetPrefs = WidgetPreferences(context)
        widgetPrefs.saveWidgetOpacity(100)
        val prefs = LocationPreferences(context)
        context.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)
            .edit().putInt("app_location_tab_count", 2).apply()
        prefs.saveTabLocation(0, toronto)
        prefs.saveTabLocation(1, toronto.copy(id = 2L, name = "Gatineau", latitude = 45.4765, longitude = -75.7013))
        val model = prefs.getActiveModelForLocation(toronto).openMeteoKey
        val key = String.format(Locale.US, "cache_v2_%.4f_%.4f_%s", toronto.latitude, toronto.longitude, model)
        prefs.savePersistentCache(key, FORECAST_JSON, System.currentTimeMillis())
    }

    @Test
    fun byDayTheSystemThemeUsesTheLightPalette() {
        for ((provider, layout) in layouts) {
            assertPalette(view(drawn(provider, layout)), layout, light, light.alertMinor, Color.WHITE)
        }
    }

    @Test
    @Config(qualifiers = "+night")
    fun byNightTheSystemThemeUsesTheDarkPalette() {
        for ((provider, layout) in layouts) {
            assertPalette(view(drawn(provider, layout)), layout, dark, dark.primary, Color.BLACK)
        }
    }

    @Test
    fun theLauncherSwitchesTheColoursWithThePhoneWithoutARedraw() {
        for ((provider, layout) in layouts) {
            RuntimeEnvironment.setQualifiers("+notnight")
            val id = drawn(provider, layout)

            RuntimeEnvironment.setQualifiers("+night")
            assertPalette(applyAgain(id), layout, dark, dark.primary, Color.BLACK)

            RuntimeEnvironment.setQualifiers("+notnight")
            assertPalette(applyAgain(id), layout, light, light.alertMinor, Color.WHITE)
        }
    }

    @Test
    fun everyTextIsReadableByDay() = assertEveryTextReadable()

    @Test
    @Config(qualifiers = "+night")
    fun everyTextIsReadableByNight() = assertEveryTextReadable()

    @Test
    fun theOpacityAppliesToTheBackgroundByDayAndByNight() {
        widgetPrefs.saveWidgetOpacity(40)
        for ((provider, layout) in layouts) {
            RuntimeEnvironment.setQualifiers("+notnight")
            val id = drawn(provider, layout)
            assertEquals(40 * 255 / 100, view(id).findViewById<ImageView>(R.id.iv_widget_bg).imageAlpha)
            RuntimeEnvironment.setQualifiers("+night")
            assertEquals(40 * 255 / 100, applyAgain(id).findViewById<ImageView>(R.id.iv_widget_bg).imageAlpha)
        }
    }

    @Test
    fun aCustomThemeStaysTheSameByDayAndByNight() {
        widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM)
        widgetPrefs.saveWidgetCustomThemeMode(LocationPreferences.THEME_DARK)
        for ((provider, layout) in layouts) {
            RuntimeEnvironment.setQualifiers("+notnight")
            val id = drawn(provider, layout)
            assertPalette(view(id), layout, dark, dark.primary, Color.WHITE)
            RuntimeEnvironment.setQualifiers("+night")
            assertPalette(applyAgain(id), layout, dark, dark.primary, Color.WHITE)
        }
    }

    /**
     * N-77: the condition icon was white without a tint, so on a light widget it could not be seen. 3:1 is what WCAG 2.1
     * (1.4.11) asks of a picture that carries meaning.
     */
    @Test
    fun theConditionIconIsSeenOnEveryTheme() {
        widgetPrefs.saveWidgetThemeSource(WidgetPreferences.WIDGET_THEME_SOURCE_CUSTOM)
        val failures = mutableListOf<String>()
        for (mode in LocationPreferences.THEME_LIGHT..LocationPreferences.THEME_HARDY_HERON) {
            widgetPrefs.saveWidgetCustomThemeMode(mode)
            val palette = BoutiqueThemeEngine.getThemePalette(mode)
            for ((provider, layout) in layouts) {
                val icon = view(drawn(provider, layout)).iconFailure(palette)
                if (icon != null) failures.add("theme $mode ${provider.simpleName}: $icon")
            }
        }
        assertEquals(emptyList<String>(), failures)
    }

    @Test
    fun theConditionIconOfTheSystemThemeFollowsThePhone() {
        for ((provider, layout) in layouts) {
            RuntimeEnvironment.setQualifiers("+notnight")
            val id = drawn(provider, layout)
            assertEquals(null, view(id).iconFailure(light))
            RuntimeEnvironment.setQualifiers("+night")
            assertEquals(null, applyAgain(id).iconFailure(dark))
        }
    }

    /** Null when the icon has the colour of the rule for a condition icon and stands out against the card. */
    private fun View.iconFailure(palette: ColorPalette): String? {
        if (findViewById<ImageView>(R.id.iv_widget_condition_icon).colorFilter == null) return "white, no colour given"
        return conditionIconFailure(palette, filterColor(R.id.iv_widget_condition_icon))
    }

    private fun assertEveryTextReadable() {
        for ((provider, layout) in layouts) {
            val root = view(drawn(provider, layout))
            val background = root.filterColor(R.id.iv_widget_bg)
            val featureBox = if (layout == R.layout.widget_layout_4x2) {
                val tint = ColorUtils.setAlphaComponent(root.filterColor(R.id.iv_feature_bg), featureBoxAlpha)
                ColorUtils.compositeColors(tint, background)
            } else null

            val checked = mutableListOf<String>()
            val failures = mutableListOf<String>()
            fun check(view: View, behind: Int) {
                val pill = pillFrames.indexOf(view.id)
                if (pill >= 0 && view.visibility == View.GONE) return
                val here = when {
                    pill >= 0 -> root.filterColor(pillBgs[pill])
                    view.id == R.id.frame_widget_features -> featureBox!!
                    else -> behind
                }
                if (view is TextView) {
                    val name = context.resources.getResourceEntryName(view.id)
                    val contrast = ColorUtils.calculateContrast(view.currentTextColor, here)
                    checked.add(name)
                    if (contrast < 4.5) failures.add("$name %.2f".format(Locale.US, contrast))
                }
                if (view is ViewGroup) for (i in 0 until view.childCount) check(view.getChildAt(i), here)
            }
            check(root, background)

            val expectedTexts = mapOf(
                R.layout.widget_layout_4x2 to 15, R.layout.widget_layout_4x1 to 11, R.layout.widget_layout_2x1 to 10
            )
            assertEquals("${provider.simpleName} texts $checked", expectedTexts[layout], checked.size)
            assertEquals("${provider.simpleName}: contrast under 4.5", emptyList<String>(), failures)
        }
    }

    private fun assertPalette(root: View, layout: Int, palette: ColorPalette, accent: Int, selectedPillText: Int) {
        assertEquals(palette.surfaceCard, root.filterColor(R.id.iv_widget_bg))
        assertEquals(palette.textPrimary, root.textColor(R.id.tv_widget_temp))
        for (id in listOf(R.id.tv_widget_condition, R.id.tv_widget_high_low, R.id.tv_widget_sunrise,
            R.id.tv_widget_sunset, R.id.tv_widget_moonrise, R.id.tv_widget_moonset)) {
            assertEquals(context.resources.getResourceEntryName(id), palette.textSecondary, root.textColor(id))
        }
        assertEquals(accent, root.textColor(R.id.tv_widget_natural_light_period))
        assertEquals(accent, root.textColor(R.id.tv_widget_moon_phase))
        if (layout == R.layout.widget_layout_2x1) {
            assertEquals(palette.textSecondary, root.textColor(R.id.tv_widget_moon_stage))
            return
        }
        assertEquals(accent, root.filterColor(R.id.iv_pill_bg_0))
        assertEquals(selectedPillText, root.textColor(R.id.tv_pill_text_0))
        assertEquals(palette.surfaceCardSecondary, root.filterColor(R.id.iv_pill_bg_1))
        assertEquals(palette.textSecondary, root.textColor(R.id.tv_pill_text_1))
        if (layout == R.layout.widget_layout_4x2) {
            assertEquals(palette.textSecondary, root.filterColor(R.id.iv_feature_bg))
            for (id in listOf(R.id.tv_widget_lunar_timings, R.id.tv_widget_dark_sky_period,
                R.id.tv_widget_night_vis, R.id.tv_widget_solunar)) {
                assertEquals(context.resources.getResourceEntryName(id), palette.textSecondary, root.textColor(id))
            }
        }
    }

    private fun View.textColor(id: Int): Int = findViewById<TextView>(id).currentTextColor

    private fun View.filterColor(id: Int): Int =
        ReflectionHelpers.getField(findViewById<ImageView>(id).colorFilter, "mColor")

    private fun drawn(provider: Class<out BaseWeatherWidgetProvider>, layout: Int): Int {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(provider, layout)
        // createWidget inflates the layout but registers no provider info, which the redraw needs.
        manager.addBoundWidget(id, AppWidgetProviderInfo().also {
            it.provider = ComponentName(context, provider)
            it.initialLayout = layout
        })
        runBlocking { WidgetSyncWorker.rebuildAndUpdate(context, id) }
        shadowOf(Looper.getMainLooper()).idle()
        return id
    }

    private fun view(id: Int): View = shadowOf(AppWidgetManager.getInstance(context)).getViewFor(id)

    /** What a launcher does when the phone changes its look: inflates again and applies the same RemoteViews. */
    private fun applyAgain(id: Int): View {
        shadowOf(AppWidgetManager.getInstance(context)).reconstructWidgetViewAsIfPhoneWasRotated(id)
        return view(id)
    }

    private companion object {
        val FORECAST_JSON = """
            {"latitude": 43.6532, "longitude": -79.3832, "elevation": 76.0, "timezone": "America/Toronto",
             "current": {"temperature_2m": 20.5, "weather_code": 2, "is_day": 1}}
        """.trimIndent()
    }
}
