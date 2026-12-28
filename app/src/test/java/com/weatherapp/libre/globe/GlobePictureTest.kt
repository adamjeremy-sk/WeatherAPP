// Draws the globe for many places, moments and themes to look at. Runs only when GLOBE_PICTURES names a folder.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import org.robolectric.RuntimeEnvironment
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import com.weatherapp.theme.ThemeMode
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobePictureTest {

    private val folder = System.getenv("GLOBE_PICTURES")?.let(::File)
    private lateinit var map: GlobeMap

    private class Scene(val file: String, val place: EarthPoint, val name: String, val moment: String, val letters: Float = 14f)

    private val regina = EarthPoint(50.45, -104.62)

    private val scenes = listOf(
        Scene("regina-13h00", regina, "Regina", "2026-12-27T19:00:00Z"),
        Scene("regina-16h25", regina, "Regina", "2026-12-27T22:25:00Z"),
        Scene("regina-22h10", regina, "Regina", "2026-12-28T04:10:00Z"),
        Scene("regina-01h00", regina, "Regina", "2026-12-27T07:00:00Z"),
        Scene("regina-june-15h00", regina, "Regina", "2026-06-21T21:00:00Z"),
        Scene("regina-june-midnight", regina, "Regina", "2026-06-21T06:00:00Z"),
        Scene("large-letters", EarthPoint(47.67, -68.77), "Saint-Louis-du-Ha! Ha!", "2026-12-27T21:00:00Z", letters = 28f),
        Scene("sydney-noon", EarthPoint(-33.87, 151.21), "Sydney", "2026-12-27T01:00:00Z"),
        Scene("reykjavik-noon", EarthPoint(64.15, -21.94), "Reykjavik", "2026-12-27T12:00:00Z"),
        Scene("jakarta-noon", EarthPoint(-6.21, 106.85), "Jakarta", "2026-12-27T05:00:00Z"),
        Scene("longyearbyen-june", EarthPoint(78.22, 15.63), "Longyearbyen", "2026-06-21T10:00:00Z"),
        Scene("longyearbyen-december", EarthPoint(78.22, 15.63), "Longyearbyen", "2026-12-21T11:00:00Z"),
        Scene("suva", EarthPoint(-18.14, 178.44), "Suva", "2026-12-27T05:30:00Z"),
        Scene("delhi-evening", EarthPoint(28.61, 77.21), "Delhi", "2026-12-27T13:30:00Z"),
        Scene("quito-equinox-noon", EarthPoint(-0.18, -78.47), "Quito", "2026-03-20T17:25:00Z"),
        Scene("eclipse-a-coruna", EarthPoint(43.37, -8.40), "A Coruña", "2026-08-12T18:28:00Z"),
        Scene("new-moon-without-eclipse", EarthPoint(43.37, -8.40), "A Coruña", "2026-08-12T17:00:00Z"),
        Scene("south-pole", EarthPoint(-90.0, 0.0), "Amundsen–Scott South Pole", "2026-12-27T12:00:00Z")
    )

    @Before
    fun setUp() {
        assumeTrue("GLOBE_PICTURES is not set", folder != null)
        map = GlobeMap.read(RuntimeEnvironment.getApplication().assets)
    }

    private fun draw(canvas: Canvas, scene: Scene, palette: ColorPalette, side: Int) {
        val moment = Instant.parse(scene.moment).toEpochMilli()
        val painter = GlobePainter(map, palette.globe, side, side)
        painter.setPlace(scene.place, scene.name, side / 360f * scene.letters)
        canvas.drawColor(palette.background)
        painter.draw(canvas, GlobeOrientation().apply { centerOn(scene.place) }, SkyTracks.around(moment), moment)
    }

    private fun save(name: String, picture: Bitmap) =
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test
    fun placesAndMoments() {
        for (scene in scenes) {
            val picture = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
            draw(Canvas(picture), scene, BoutiqueThemeEngine.DARK_PALETTE, 1080)
            save(scene.file, picture)
        }
        sheet("all-places", scenes.map { it to BoutiqueThemeEngine.DARK_PALETTE })
        sheet("all-places-light", scenes.map { it to BoutiqueThemeEngine.LIGHT_PALETTE })
    }

    @Test
    fun allThemes() {
        val themes = listOf(
            "light" to ThemeMode.LIGHT, "dark" to ThemeMode.DARK, "crema" to ThemeMode.CREMA, "charcoal" to ThemeMode.CHARCOAL,
            "cobalt" to ThemeMode.COBALT, "jade" to ThemeMode.JADE, "aurora" to ThemeMode.AURORA, "terracotta" to ThemeMode.TERRACOTTA,
            "frost" to ThemeMode.FROST, "orange-grove" to ThemeMode.ORANGE_GROVE, "frutiger-aero" to ThemeMode.FRUTIGER_AERO,
            "hardy-heron" to ThemeMode.HARDY_HERON
        ).map { (name, mode) -> name to BoutiqueThemeEngine.getThemePalette(mode) }
        for ((name, palette) in themes) {
            val picture = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
            draw(Canvas(picture), scenes[0], palette, 1080)
            save("theme-$name", picture)
        }
        for (scene in scenes.take(5)) sheet("all-themes-${scene.file}", themes.map { (_, palette) -> scene to palette })
    }

    /** The turn from Regina to Sydney in twelve steps, and the day of Regina in twelve steps of two hours. */
    @Test
    fun turningAndPlaying() {
        val sydney = scenes.first { it.name == "Sydney" }
        val turn = GlobeTurn().apply { set(GlobeOrientation().apply { centerOn(regina) }, GlobeOrientation().apply { centerOn(sydney.place) }) }
        val now = Instant.parse("2026-12-27T22:25:00Z").toEpochMilli()
        val turning = GlobePainter(map, BoutiqueThemeEngine.DARK_PALETTE.globe, SMALL, SMALL).apply { setPlace(sydney.place, "Sydney", SMALL / 360f * 14) }
        sheet("turning-regina-sydney", 12) { canvas, i ->
            canvas.drawColor(BoutiqueThemeEngine.DARK_PALETTE.background)
            turning.draw(canvas, GlobeOrientation().apply { turn.at(i / 11.0, this) }, SkyTracks.around(now), now, isMoving = i in 1..10)
        }
        sheet("playing-regina", 12) { canvas, i ->
            draw(canvas, Scene("", regina, "Regina", Instant.ofEpochMilli(now + i * 7_200_000L).toString()), BoutiqueThemeEngine.CREMA_PALETTE, SMALL)
        }
    }

    private fun sheet(name: String, pictures: List<Pair<Scene, ColorPalette>>) =
        sheet(name, pictures.size) { canvas, i -> draw(canvas, pictures[i].first, pictures[i].second, SMALL) }

    /** All in one picture, four in a row, to compare them. */
    private fun sheet(name: String, count: Int, drawOne: (Canvas, Int) -> Unit) {
        val sheet = Bitmap.createBitmap(4 * SMALL, (count + 3) / 4 * SMALL, Bitmap.Config.ARGB_8888)
        for (i in 0 until count) {
            val one = Bitmap.createBitmap(SMALL, SMALL, Bitmap.Config.ARGB_8888)
            drawOne(Canvas(one), i)
            Canvas(sheet).drawBitmap(one, (i % 4 * SMALL).toFloat(), (i / 4 * SMALL).toFloat(), null)
        }
        save(name, sheet)
    }

    private companion object {
        const val SMALL = 480
    }
}
