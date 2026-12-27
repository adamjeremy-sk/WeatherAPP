// Tests that every text and icon of every page, screen and dialog has a colour of the theme, on a light and a dark one whose colours the resources do not have.
package com.weatherapp.libre

import android.graphics.Color
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.settings.getAaaTitleColor
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34], qualifiers = "en-w360dp-h1400dp-xhdpi",
    shadows = [ShadowUpdateFactory::class], instrumentedPackages = ["com.google.android.play.core.appupdate"]
)
class TextColoursTest {

    private val screen = MainScreenHarness()

    @After
    fun tearDown() = screen.close()

    /** The colours of [palette], and those that are made of them to be read on its grounds. */
    private fun allowed(palette: ColorPalette): Set<Int> {
        val grounds = listOf(palette.surfaceCard, palette.surfaceCardSecondary, palette.background)
        val made = grounds.flatMap { ground ->
            val colours = ControlColours(palette, ground).run { listOf(accent, accentText, quiet, quietText) }
            colours + palette.own().flatMap { colour -> listOf(TEXT_CONTRAST, CONTROL_CONTRAST).map { readableOn(ground, colour, palette.textPrimary, it) } } + getAaaTitleColor(ground)
        }
        return (palette.own() + made).toSet()
    }

    private fun colourOf(view: View): Int? = when (view) {
        is TextView -> view.currentTextColor.takeIf { view.text.isNotBlank() }
        is ImageView -> when {
            view.drawable == null -> null
            view.colorFilter is PorterDuffColorFilter -> ReflectionHelpers.getField<Int>(view.colorFilter, "mColor")
            else -> view.imageTintList?.defaultColor
        }
        else -> null
    }

    /** Of a control [ControlColoursTest] checks it. */
    private fun groundOf(view: View): Int? {
        val ground = view.background
        return when {
            view is Button || view is EditText || view is CompoundButton -> null
            view is MaterialCardView -> view.cardBackgroundColor.defaultColor
            ground is ColorDrawable -> ground.color
            ground is GradientDrawable -> (view.backgroundTintList ?: ground.color)?.defaultColor
            else -> null
        }
    }

    private fun frameOf(view: View): Int? = (view as? MaterialCardView)?.takeIf { it.strokeWidth > 0 }?.strokeColorStateList?.defaultColor

    private fun check(theme: Int) {
        screen.setAnimations(false)
        EveryScreen(screen).store()
        screen.preferences.saveThemeMode(theme)
        screen.open()
        val palette = BoutiqueThemeEngine.getThemePalette(theme)
        val badges = ControlColours(palette).run { palette.own().map(::filled) }
        val ofTheTheme = allowed(palette) + badges
        val ofTheWidget = allowed(BoutiqueThemeEngine.LIGHT_PALETTE) + allowed(BoutiqueThemeEngine.DARK_PALETTE)
        val wrong = mutableSetOf<String>()
        EveryScreen(screen).visit({ !it.startsWith("date-") }) { place, root ->
            // The window under a screen is covered by it
            for (view in root.withDescendants().filter { it.javaClass.simpleName != "DecorView" }) {
                val name = if (view.id > 0) view.resources.getResourceEntryName(view.id) else view.javaClass.simpleName
                val row = generateSequence(view.parent) { it.parent }.any { it is RecyclerView }
                // The preview of the widget has the colours of the widget
                val expected = if (place == "widgets" && "Opacity" in name) ofTheTheme + ofTheWidget else ofTheTheme
                for ((what, colour) in mapOf("" to colourOf(view), "'s ground" to groundOf(view), "'s frame" to frameOf(view))) {
                    if (colour == null || Color.alpha(colour) == 0 || ColorUtils.setAlphaComponent(colour, 255) in expected) continue
                    wrong += "$place: $name$what${if (row) " in a row" else ""} ${(view as? TextView)?.text?.take(30) ?: ""} is ${"#%08X".format(colour)}"
                }
            }
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun onALightTheme() = check(LocationPreferences.THEME_CREMA)

    @Test
    fun onADarkTheme() = check(LocationPreferences.THEME_JADE)
}
