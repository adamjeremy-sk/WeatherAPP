// The whole picture: where the Sun stands, what the globe hides, the phase of the Moon, and a name that is whole and free.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.weatherapp.libre.golden.UsnoRiseSet
import com.weatherapp.libre.lunar.LunarCalculator
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobePainterTest {

    private val palette: ColorPalette = BoutiqueThemeEngine.DARK_PALETTE
    private val colours = palette.globe
    private lateinit var map: GlobeMap

    @Before
    fun setUp() {
        map = GlobeMap.read(RuntimeEnvironment.getApplication().assets)
    }

    private inner class Picture(place: EarthPoint, name: String, moment: Instant, letters: Float = 42f) {
        val painter = GlobePainter(map, colours, SIDE, SIDE)
        val bitmap: Bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val view = GlobeOrientation().apply { centerOn(place) }
        val radius = kotlin.math.floor(SIDE / 2 / GlobeFrame.EXTENT)
        private val tracks = SkyTracks.around(moment.toEpochMilli())

        init {
            painter.setPlace(place, name, letters)
            painter.draw(Canvas(bitmap).apply { drawColor(palette.background) }, view, tracks, moment.toEpochMilli())
        }

        /** x to the right and y down from the middle, and z towards the eye, all in radii of the globe. */
        fun sky(point: EarthPoint): Triple<Float, Float, Float> {
            val direction = FloatArray(3).also { writeDirection(point.latitudeDegrees, point.longitudeDegrees, it, 0) }
            return Triple(view.right(direction, 0) * GlobeFrame.HEIGHT, -view.up(direction, 0) * GlobeFrame.HEIGHT, view.towardsEye(direction, 0))
        }

        fun colourAt(x: Float, y: Float): Int = bitmap.getPixel((SIDE / 2 + x * radius).toInt(), (SIDE / 2 + y * radius).toInt())
    }

    private fun closeTo(colour: Int, other: Int, most: Int = 40): Boolean =
        abs(Color.red(colour) - Color.red(other)) + abs(Color.green(colour) - Color.green(other)) + abs(Color.blue(colour) - Color.blue(other)) <= most

    /** North is up, so the Sun rises on the right and sets on the left; and it is drawn there. */
    @Test
    fun theSunSetsOnTheLeftAndRisesOnTheRight() {
        for (page in UsnoRiseSet.loadAll().filter { it.city.name in setOf("ottawa", "sydney", "reykjavik", "quito") }) {
            val place = EarthPoint(page.city.latitudeDegrees, page.city.longitudeDegrees)
            for (event in page.sunEvents.filter { it.phenomenon == UsnoRiseSet.RISE || it.phenomenon == UsnoRiseSet.SET }) {
                val picture = Picture(place, "", event.instantUtc)
                val (x, y, z) = picture.sky(pointUnderSun(event.instantUtc))
                assertTrue("${page.city.name} $event: $x", if (event.phenomenon == UsnoRiseSet.SET) x < 0 else x > 0)
                assertEquals(0f, z, 0.03f)
                assertTrue("${page.city.name} $event", closeTo(picture.colourAt(x, y), colours.sunCore, 120))
            }
        }
    }

    /** On the afternoon of 2026-12-28 in Jakarta the Moon is behind the globe. Where it would be, there is the ground. */
    @Test
    fun whatTheGlobeHidesIsNotSeen() {
        val moment = Instant.parse("2026-12-28T08:00:00Z")
        val place = EarthPoint(-6.21, 106.85)
        val picture = Picture(place, "", moment)
        val (x, y, z) = picture.sky(pointUnderMoon(moment))
        assertTrue("The Moon is at $x, $y, $z", z < 0 && hypot(x, y) < 0.95f)
        assertTrue(!closeTo(picture.colourAt(x, y), colours.moonLit) && !closeTo(picture.colourAt(x, y), colours.moonDark, 12))
    }

    /**
     * Both stand at one height in the drawing, though the Moon is far nearer; there it would hide the Sun on every day around a new
     * moon. On 2026-11-09, 7:02 UTC (golden/usno_moon_phases_2026.json), the new moon passes north or south of the Sun: no eclipse.
     */
    @Test
    fun atANewMoonTheSunIsOverTheMoon() {
        val moment = Instant.parse("2026-11-09T07:02:00Z")
        val under = pointUnderSun(moment)
        val picture = Picture(EarthPoint(30.0, under.longitudeDegrees + 40), "", moment)
        val (x, y, z) = picture.sky(under)
        val (moonX, moonY, _) = picture.sky(pointUnderMoon(moment))
        assertTrue("Sanity: they touch in the drawing", z > 0 && hypot(x - moonX, y - moonY) < GlobeFrame.SUN)
        assertTrue(closeTo(picture.colourAt(x, y), colours.sunCore, 60))
        assertTrue("The Sun is whole", closeTo(picture.colourAt(moonX, moonY), colours.sunCore, 200))
    }

    /**
     * The total eclipse of 2026-08-12 (NASA, Espenak: greatest at 17:46 UT; the shadow leaves Spain at about 18:32). In A Coruña it is
     * total at about 18:28 and the Moon touches the Sun first at about 17:31. In Rio de Janeiro there is none.
     */
    @Test
    fun atAnEclipseTheMoonLiesOnTheSun() {
        val coruna = EarthPoint(43.37, -8.40)
        fun colourOfTheMoonsPlace(place: EarthPoint, time: String): Int = Instant.parse("2026-08-12T$time:00Z").let { moment ->
            val (x, y, _) = Picture(place, "", moment).run { sky(pointUnderMoon(moment)).also { shown = this } }
            shown!!.colourAt(x, y)
        }
        for (time in listOf("17:40", "18:28", "19:10")) assertTrue(time, closeTo(colourOfTheMoonsPlace(coruna, time), colours.moonDark, 20))
        assertTrue("Before it", !closeTo(colourOfTheMoonsPlace(coruna, "17:15"), colours.moonDark, 60))
        assertTrue("Rio", !closeTo(colourOfTheMoonsPlace(EarthPoint(-22.9, -43.2), "17:46"), colours.moonDark, 60))
    }

    private var shown: Picture? = null

    /** Lit pixels of the drawn Moon against the app's phase, for a month of days; and the light comes from the side of the Sun. */
    @Test
    fun theMoonHasItsPhaseAndIsLitFromTheSun() {
        val radius = 100f
        for (day in 0..29) {
            val moment = Instant.parse("2026-12-01T12:00:00Z").plusSeconds(day * 86_400L)
            val sun = FloatArray(3)
            val moon = FloatArray(3)
            SkyTracks.around(moment.toEpochMilli()).apply {
                this.sun.directionAt(moment.toEpochMilli(), sun)
                this.moon.directionAt(moment.toEpochMilli(), moon)
            }
            val share = (1 - (sun[0] * moon[0] + sun[1] * moon[1] + sun[2] * moon[2])) / 2
            assertEquals("day $day", LunarCalculator.phaseAt(moment).illuminationFraction, share.toDouble(), 0.005)

            val bitmap = Bitmap.createBitmap(220, 220, Bitmap.Config.ARGB_8888)
            val sunX = if (day % 2 == 0) 1000f else -300f
            MoonPicture(colours).draw(Canvas(bitmap), 110f, 110f, radius, share, sunX, 700f)
            var lit = 0
            var disc = 0
            var towardsSun = 0.0
            for (py in 0 until 220) for (px in 0 until 220) {
                val colour = bitmap.getPixel(px, py)
                if (hypot(px - 109.5f, py - 109.5f) > 89.5f) continue
                disc++
                if (closeTo(colour, colours.moonLit)) {
                    lit++
                    towardsSun += (px - 109.5) * (sunX - 110) + (py - 109.5) * (700 - 110)
                }
            }
            assertEquals("day $day", share, lit / disc.toFloat(), 0.01f)
            if (share in 0.03f..0.97f) assertTrue("day $day", towardsSun > 0)
        }
    }

    /** All the way through a day, in places where the Sun or the Moon comes near the pin: the name is clear of both. */
    @Test
    fun theNameIsNotOnTheSunOrTheMoon() {
        val start = Instant.parse("2026-12-27T00:00:00Z")
        for ((name, place) in listOf("Sydney" to EarthPoint(-33.87, 151.21), "Jakarta" to EarthPoint(-6.21, 106.85), "Miami" to EarthPoint(25.76, -80.19))) {
            for (step in 0 until 48) {
                val moment = start.plusSeconds(step * 1800L)
                val picture = Picture(place, name, moment)
                val box = picture.painter.mark.nameBox
                for ((point, size) in listOf(pointUnderSun(moment) to GlobeFrame.SUN, pointUnderMoon(moment) to GlobeFrame.MOON)) {
                    val (x, y, z) = picture.sky(point)
                    if (z <= 0) continue
                    val middleX = SIDE / 2 + x * picture.radius
                    val middleY = SIDE / 2 + y * picture.radius
                    val away = hypot(middleX - middleX.coerceIn(box.left, box.right), middleY - middleY.coerceIn(box.top, box.bottom))
                    assertTrue("$name $moment: $away", away >= size * GlobeFrame.nearness(z) * picture.radius - 1)
                }
            }
        }
    }

    /** Whole, inside of the globe, in letters of 14 sp and of twice that. */
    @Test
    fun theNameIsNeverCut() {
        val names = listOf(
            "Regina", "Saint-Louis-du-Ha! Ha!", "Amundsen–Scott South Pole", "Llanfairpwllgwyngyllgogerychwyrndrobwllllantysiliogogogoch",
            "Taumatawhakatangihangakoauauotamateaturipukakapikimaungahoronukupokaiwhenuakitanatahu", "Sint-Michielsgestel-Noord bij de Oude Molen"
        )
        for (name in names) for (letters in listOf(42f, 84f)) {
            val picture = Picture(EarthPoint(0.0, 0.0), name, Instant.parse("2026-12-27T00:00:00Z"), letters)
            val layout = picture.painter.mark.layout!!
            assertEquals(name, layout.text.toString().replace(Regex("(?<=[-–])\n"), "").replace("\n", " "))
            for (line in 0 until layout.lineCount) {
                assertEquals(0, layout.getEllipsisCount(line))
                val end = layout.getLineEnd(line)
                assertTrue("$name is broken in a word", end == layout.text.length || layout.text[end - 1] == '\n')
            }
            val box = picture.painter.mark.nameBox
            assertTrue("$name: $box", box.width() <= 1.5f * picture.radius && box.top > SIDE / 2 - picture.radius && box.bottom < SIDE / 2 + picture.radius)
        }
    }

    private companion object {
        const val SIDE = 1080
    }
}
