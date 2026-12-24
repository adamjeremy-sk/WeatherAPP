// Tests of the moon in a lunar calendar row: it is visible on every theme and shows the lit part.
package com.weatherapp.libre.almanac

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.R
import com.weatherapp.libre.lunar.LunarPhaseCategory
import com.weatherapp.libre.lunar.MoonPhaseCalculator
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LunarMoonPictureTest {

    private val context: Context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_WeatherAPP)

    private val themes = ThemeMode::class.java.declaredFields
        .filter { it.type == Int::class.javaPrimitiveType }
        .associate { it.name to it.getInt(null) }

    /** A row of [phase]; a [special] one lies on the second card surface. The date is never today. */
    private fun day(phase: LunarPhaseCategory, special: Boolean = false) = MoonAlmanacDay(
        date = LocalDate.of(2020, 1, 1),
        primaryPhase = MoonPhaseCalculator.phaseAt(Instant.parse("2020-01-01T12:00:00Z")).copy(phaseCategory = phase),
        distanceKm = 400000.0,
        eclipseInfo = null,
        moonrise = null,
        moonset = null,
        isSupermoon = special,
    )

    private fun row(adapter: LunarDayAdapter, position: Int = 0): LunarDayAdapter.DayViewHolder {
        val holder = adapter.createViewHolder(FrameLayout(context), 0)
        adapter.bindViewHolder(holder, position)
        return holder
    }

    private fun row(day: MoonAlmanacDay, theme: Int): LunarDayAdapter.DayViewHolder {
        val adapter = LunarDayAdapter()
        adapter.submitData(listOf(day), theme, ZoneOffset.UTC)
        return row(adapter)
    }

    private fun LunarDayAdapter.DayViewHolder.moon(): ImageView = itemView.findViewById(R.id.ivMoonPhaseIcon)

    private fun LunarDayAdapter.DayViewHolder.cardColour(): Int =
        itemView.findViewById<MaterialCardView>(R.id.cardLunarDay).cardBackgroundColor.defaultColor

    private fun picture(view: ImageView): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val drawable = view.drawable
        drawable.setBounds(0, 0, SIZE, SIZE)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    private fun Bitmap.pixels(): IntArray = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    /** The solid colours of a picture, the edges left out. */
    private fun Bitmap.colours(): Set<Int> =
        pixels().filter { it ushr 24 == 0xFF }.groupBy { it }.filterValues { it.size >= SOLID }.keys

    /** The colours on the circle just around the disc (radius 10.25 of the drawings' 24), every 10 degrees. */
    private fun Bitmap.rim(): List<Int> = (0 until 360 step 10).map { degrees ->
        val angle = Math.toRadians(degrees.toDouble())
        val radius = SIZE * 10.25 / 24
        getPixel((SIZE / 2 + radius * cos(angle)).toInt(), (SIZE / 2 + radius * sin(angle)).toInt())
    }

    @Test
    fun everyMoonHasAnOutlineThatStandsOutFromItsCardOnEveryTheme() {
        val faint = mutableListOf<String>()
        for ((name, theme) in themes) {
            for (phase in LunarPhaseCategory.entries) {
                for (special in listOf(false, true)) {
                    val row = row(day(phase, special), theme)
                    val card = row.cardColour()
                    val rim = picture(row.moon()).rim()
                    val worst = rim.minOf { if (it ushr 24 == 0xFF) ColorUtils.calculateContrast(it, card) else 1.0 }
                    if (worst < MINIMUM) faint += "$name $phase ${if (special) "second card" else "card"}: %.2f".format(worst)
                }
            }
        }
        assertEquals("Outlines below 3:1", "", faint.joinToString("\n"))
    }

    @Test
    fun theLitPartIsGoldOnEveryTheme() {
        val others = mutableListOf<String>()
        for ((name, theme) in themes) {
            val centre = picture(row(day(LunarPhaseCategory.FULL), theme).moon()).getPixel(SIZE / 2, SIZE / 2)
            val hsv = FloatArray(3).also { Color.colorToHSV(centre, it) }
            if (hsv[0] !in 35f..60f) others += "$name: hue %.1f".format(hsv[0])
        }
        assertEquals("Lit parts that are not gold", "", others.joinToString("\n"))
    }

    @Test
    fun eachPhaseHasItsShapeOfTheLitPart() {
        assertEquals(
            listOf(
                null,
                R.drawable.ic_moon_waxing_crescent,
                R.drawable.ic_moon_first_quarter,
                R.drawable.ic_moon_waxing_gibbous,
                R.drawable.ic_moon_new, // the whole disc; ic_moon_full is a ring
                R.drawable.ic_moon_waning_gibbous,
                R.drawable.ic_moon_last_quarter,
                R.drawable.ic_moon_waning_crescent,
            ),
            LunarPhaseCategory.entries.map { litPartOfMoon(it) },
        )
    }

    @Test
    fun theLitPartIsRightWhileWaxingAndLeftWhileWaning() {
        val colours = moonColours(BoutiqueThemeEngine.getThemePalette(ThemeMode.DARK))
        for (phase in LunarPhaseCategory.entries) {
            val bitmap = picture(row(day(phase), ThemeMode.DARK).moon())
            fun count(colour: Int, columns: IntRange) = columns.sumOf { x -> (0 until SIZE).count { y -> bitmap.getPixel(x, y) == colour } }
            val left = count(colours.lit, 0 until SIZE / 2)
            val right = count(colours.lit, SIZE / 2 until SIZE)
            val dark = count(colours.dark, 0 until SIZE)
            val seen = "$phase: lit $left left, $right right, dark $dark"
            when (phase) {
                LunarPhaseCategory.NEW -> assertTrue(seen, left == 0 && right == 0 && dark > 0)
                LunarPhaseCategory.FULL -> assertTrue(seen, left > 0 && abs(left - right) <= left / 100 && dark == 0) // the arcs rasterise a pixel or two apart
                LunarPhaseCategory.WAXING_CRESCENT, LunarPhaseCategory.FIRST_QUARTER -> assertTrue(seen, left == 0 && right > 0 && dark > right / 2)
                LunarPhaseCategory.WANING_CRESCENT, LunarPhaseCategory.LAST_QUARTER -> assertTrue(seen, right == 0 && left > 0 && dark > left / 2)
                LunarPhaseCategory.WAXING_GIBBOUS -> assertTrue(seen, left > 0 && right > left && dark > 0)
                LunarPhaseCategory.WANING_GIBBOUS -> assertTrue(seen, right > 0 && left > right && dark > 0)
            }
        }
    }

    @Test
    fun onEveryThemeTheLitPartStandsOutFromTheDarkAndTheOutlineFromTheCards() {
        for ((name, theme) in themes) {
            val palette = BoutiqueThemeEngine.getThemePalette(theme)
            val (lit, dark, outline) = moonColours(palette)
            fun ratio(first: Int, second: Int) = ColorUtils.calculateContrast(first, second)
            val required = listOf(ratio(lit, dark), ratio(outline, palette.surfaceCard), ratio(outline, palette.surfaceCardSecondary))
            println("$name #%06X #%06X #%06X".format(lit and RGB, dark and RGB, outline and RGB) + required.joinToString("") { " %.2f".format(it) })
            assertTrue("$name: $required", required.all { it >= MINIMUM })
            assertTrue(name, ColorUtils.calculateLuminance(lit) > ColorUtils.calculateLuminance(dark))
        }
    }

    @Test
    fun aThemeChangeRecoloursTheRows() {
        val adapter = LunarDayAdapter()
        adapter.submitData(listOf(day(LunarPhaseCategory.FIRST_QUARTER)), ThemeMode.LIGHT, ZoneOffset.UTC)
        val holder = row(adapter)
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.FRUTIGER_AERO)) {
            adapter.refreshTheme(theme)
            adapter.bindViewHolder(holder, 0)
            val (lit, dark, outline) = moonColours(BoutiqueThemeEngine.getThemePalette(theme))
            assertEquals("theme $theme", setOf(lit, dark, outline), picture(holder.moon()).colours())
        }
    }

    /** The picture of the rows, for eyes: written only when MOON_SHEET names a file. */
    @Test
    @Config(sdk = [34], qualifiers = "xhdpi")
    fun sheetOfAllPhases() {
        val file = System.getenv("MOON_SHEET")?.let(::File)
        assumeTrue(file != null)
        // Hardy Heron has the least contrast to spare (outline on its second card).
        val columns = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.HARDY_HERON).map { theme ->
            theme to LunarPhaseCategory.entries.map { phase ->
                row(day(phase), theme).itemView.apply {
                    measure(exactly(ROW_WIDTH), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                    layout(0, 0, measuredWidth, measuredHeight)
                }
            }
        }
        val height = columns.first().second.sumOf { it.measuredHeight + GAP } + GAP
        val sheet = Bitmap.createBitmap(columns.size * (ROW_WIDTH + 2 * GAP), height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        columns.forEachIndexed { index, (theme, rows) ->
            canvas.save()
            canvas.translate(index * (ROW_WIDTH + 2f * GAP), 0f)
            canvas.clipRect(0, 0, ROW_WIDTH + 2 * GAP, height)
            canvas.drawColor(BoutiqueThemeEngine.getThemePalette(theme).background)
            canvas.translate(GAP.toFloat(), GAP.toFloat())
            for (view in rows) {
                view.draw(canvas)
                canvas.translate(0f, (view.measuredHeight + GAP).toFloat())
            }
            canvas.restore()
        }
        file!!.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)

    private companion object {
        const val ROW_WIDTH = 720
        const val GAP = 16
        const val RGB = 0xFFFFFF
        const val SIZE = 96
        const val SOLID = 40
        const val MINIMUM = 3.0 // WCAG 2.2, 1.4.11 Non-text contrast
    }
}
