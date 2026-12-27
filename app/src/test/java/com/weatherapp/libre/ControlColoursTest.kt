// Tests that every control of every screen and dialog has the colours of the theme, on every theme, and that it can be told from its ground.
package com.weatherapp.libre

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputLayout
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CHECKED = android.R.attr.state_checked
private const val ENABLED = android.R.attr.state_enabled
private const val FOCUSED = android.R.attr.state_focused

/** What a theme is made of. */
internal fun ColorPalette.own(): Set<Int> = setOf(
    primary, surfaceCard, surfaceCardSecondary, backgroundLight, textPrimary, textSecondary, tempHigh, tempHighBg, tempLow, tempLowBg,
    goldenHourPrimary, blueHourPrimary, dividerColor, alertExtreme, alertSevere, alertModerate, alertMinor, precipitation, precipitationBg
)

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi",
    shadows = [ShadowUpdateFactory::class], instrumentedPackages = ["com.google.android.play.core.appupdate"]
)
class ControlColoursTest {

    private lateinit var screen: MainScreenHarness

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        screen.setAnimations(false)
        EveryScreen(screen).store()
    }

    @After
    fun tearDown() = screen.close()

    /** The colours of [palette] and what [ControlColours] makes of them on each ground on which controls stand. */
    private fun allowed(palette: ColorPalette): Set<Int> {
        val grounds = listOf(palette.surfaceCard, palette.surfaceCardSecondary, palette.background)
        val made = grounds.flatMap { ground ->
            val colours = ControlColours(palette, ground).run { listOf(accent, accentText, quiet, quietText, knob) }
            val filled = listOf(palette.brandPrimary, palette.tempHigh).map(ControlColours(palette, ground)::filled)
            val plain = palette.own() + colours + filled
            plain + plain.map(ControlColours(palette, ground)::faded)
        }
        return made.toSet()
    }

    /** What a control shows in each of its states: enabled or not, checked or not, with the focus. */
    private fun ColorStateList?.inEveryState(): List<Int> {
        val list = this ?: return listOf(Color.MAGENTA) // the library's own colour
        val states = listOf(intArrayOf(ENABLED), intArrayOf(ENABLED, CHECKED), intArrayOf(ENABLED, FOCUSED), intArrayOf(), intArrayOf(CHECKED))
        return states.map { list.getColorForState(it, Color.MAGENTA) }
    }

    /** The colours of [view], if it is a control, by the name of its part. A veil over the ground counts as the colour that it has. */
    private fun coloursOf(view: View): Map<String, List<Int>> = when (view) {
        is SwitchCompat -> mapOf("thumb" to view.thumbTintList.inEveryState(), "track" to view.trackTintList.inEveryState())
        is CompoundButton -> mapOf("mark" to view.buttonTintList.inEveryState())
        is MaterialButton -> mapOf(
            "text" to view.textColors.inEveryState(), "ripple" to (view.rippleColor?.inEveryState().orEmpty()), // none on a ground of its own
            "ground" to view.backgroundTintList.inEveryState(), "icon" to if (view.icon != null) view.iconTint.inEveryState() else emptyList(),
            "frame" to if (view.strokeWidth > 0) view.strokeColor.inEveryState() else emptyList()
        )
        is Button -> mapOf("text" to view.textColors.inEveryState())
        is Slider -> mapOf(
            "thumb" to view.thumbTintList.inEveryState(), "track" to view.trackActiveTintList.inEveryState(),
            "rest" to view.trackInactiveTintList.inEveryState(), "halo" to view.haloTintList.inEveryState(),
            "ticks" to view.tickActiveTintList.inEveryState() + view.tickInactiveTintList.inEveryState()
        )
        is ProgressBar -> mapOf(
            "bar" to view.progressTintList.inEveryState(), "circle" to view.indeterminateTintList.inEveryState(),
            "rest" to view.progressBackgroundTintList.inEveryState(), "thumb" to if (view is SeekBar) view.thumbTintList.inEveryState() else emptyList()
        )
        is EditText -> mapOf("text" to view.textColors.inEveryState(), "hint" to view.hintTextColors.inEveryState(), "selection" to listOf(view.highlightColor))
        is TextInputLayout -> mapOf(
            "hint" to view.defaultHintTextColor.inEveryState() + view.hintTextColor.inEveryState(), "cursor" to view.cursorColor.inEveryState(),
            "frame" to listOf(view.boxStrokeColor)
        )
        else -> emptyMap()
    }

    private fun controlsOf(root: View): List<View> = root.withDescendants().filter { coloursOf(it).isNotEmpty() }

    private fun nameOf(view: View): String =
        view.javaClass.simpleName + (if (view.id > 0) " " + view.resources.getResourceEntryName(view.id) else "") + ((view as? TextView)?.text?.let { " '$it'" } ?: "")

    /** The lists of the other sections have no controls, and take their time. The date pickers have a test of their own. */
    private fun hasControls(place: String): Boolean =
        !place.startsWith("date-") && (!place.startsWith("main-") || place in listOf("main-lunar_calendar", "main-warning", "main-error"))

    @Test
    fun everyControlHasTheColoursOfTheTheme() {
        val wrong = mutableSetOf<String>()
        val found = mutableMapOf<String, Int>()
        for (mode in CurrentWeatherLookTest.THEMES) {
            screen.close()
            screen.preferences.saveThemeMode(mode)
            screen.open()
            val palette = BoutiqueThemeEngine.getThemePalette(mode)
            val ofTheTheme = allowed(palette)
            // The slider of the opacity stands on a picture of the widget, in the widget's own colours
            val ofTheWidget = widgetPalettes(screen.main, WidgetPreferences(screen.main), screen.preferences).forPhone().own()
            EveryScreen(screen).visit(::hasControls) { place, root ->
                for (control in controlsOf(root)) {
                    found.merge(control.javaClass.simpleName, 1, Int::plus)
                    val expected = if (control is Slider) ofTheWidget else ofTheTheme
                    for ((part, colours) in coloursOf(control)) for (colour in colours) {
                        val isClear = Color.alpha(colour) == 0
                        if (!isClear && ColorUtils.setAlphaComponent(colour, 255) !in expected) {
                            wrong += "theme $mode, $place: the $part of ${nameOf(control)} is ${"#%08X".format(colour)}"
                        }
                    }
                }
            }
        }
        assertEquals("", wrong.joinToString("\n"))
        for (kind in listOf("SwitchMaterial", "MaterialButton", "MaterialRadioButton", "AppCompatSeekBar", "Slider", "ProgressBar", "TextInputLayout")) {
            assertTrue("$kind in $found", kind in found)
        }
    }

    /** A switch, a mark and a frame can be told from the card at 3:1, and the text of a button read at 4.5:1. */
    @Test
    fun aControlCanBeToldFromItsGroundOnEveryTheme() {
        screen.open()
        val views = ViewGroupOfControls(screen.main)
        for (mode in CurrentWeatherLookTest.THEMES) {
            val palette = BoutiqueThemeEngine.getThemePalette(mode)
            for (ground in listOf(palette.surfaceCard, palette.surfaceCardSecondary, palette.background)) {
                ControlColours(palette, ground).colourAll(views.root)
                ControlColours(palette, ground).fill(views.filled)
                fun check(what: String, colour: Int, on: Int, least: Double) {
                    val contrast = ColorUtils.calculateContrast(colour, on)
                    assertTrue("theme $mode, $what: $contrast", contrast >= least)
                }
                for (state in listOf(intArrayOf(ENABLED), intArrayOf(ENABLED, CHECKED))) {
                    check("track", views.switch.trackTintList!!.getColorForState(state, 0), ground, 3.0)
                    check("thumb", views.switch.thumbTintList!!.getColorForState(state, 0), ground, 3.0)
                    check("mark", views.radio.buttonTintList!!.getColorForState(state, 0), ground, 3.0)
                }
                check("slider", views.seekBar.thumbTintList!!.defaultColor, ground, 3.0)
                check("text button", views.text.currentTextColor, ground, 4.5)
                check("quiet button", views.tonal.currentTextColor, views.tonal.backgroundTintList!!.defaultColor, 4.5)
                check("filled button", views.filled.currentTextColor, views.filled.backgroundTintList!!.defaultColor, 4.5)
            }
        }
    }

    private class ViewGroupOfControls(activity: MainActivity) {
        val switch = com.google.android.material.switchmaterial.SwitchMaterial(activity)
        val radio = androidx.appcompat.widget.AppCompatRadioButton(activity)
        val seekBar = SeekBar(activity)
        val text = MaterialButton(activity, null, androidx.appcompat.R.attr.borderlessButtonStyle)
        val tonal = MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonTonalStyle)
        val filled = MaterialButton(activity)
        val root: ViewGroup = android.widget.LinearLayout(activity).also { for (view in listOf(switch, radio, seekBar, text, tonal, filled)) it.addView(view) }
    }

    /** The themes of the date pickers are written by hand: each has the colours that the palette gives. */
    @Test
    fun theDatePickersHaveTheColoursOfTheirPalette() {
        screen.open()
        for (mode in CurrentWeatherLookTest.THEMES) {
            val palette = BoutiqueThemeEngine.getThemePalette(mode)
            val colours = ControlColours(palette)
            val expected = mapOf(
                androidx.appcompat.R.attr.colorPrimary to colours.accentText,
                com.google.android.material.R.attr.colorOnPrimary to palette.surfaceCard,
                com.google.android.material.R.attr.colorSurfaceContainerHigh to palette.surfaceCard,
                com.google.android.material.R.attr.colorOnSurface to palette.textPrimary,
                com.google.android.material.R.attr.colorOnSurfaceVariant to colours.quietText,
                com.google.android.material.R.attr.colorOutline to colours.quiet
            )
            val themed = android.view.ContextThemeWrapper(screen.main, palette.datePickerTheme())
            for ((attribute, colour) in expected) {
                val actual = com.google.android.material.color.MaterialColors.getColor(themed, attribute, "")
                assertEquals("theme $mode, ${themed.resources.getResourceEntryName(attribute)}", "#%08X".format(colour), "#%08X".format(actual))
            }
        }
    }
}
