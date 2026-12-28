// The painted ground against the raw map and the real altitude of the Sun, pixel by pixel.
package com.weatherapp.libre.globe

import android.graphics.Color
import com.weatherapp.theme.BoutiqueThemeEngine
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
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EarthSurfaceTest {

    private val colours = BoutiqueThemeEngine.DARK_PALETTE.globe
    private val raw = RawMap()
    private lateinit var map: GlobeMap
    private lateinit var surface: EarthSurface

    private val views: List<EarthPoint> = Random(30).let { random ->
        listOf(
            EarthPoint(90.0, 0.0), EarthPoint(-90.0, 0.0), EarthPoint(-90.0, 135.0), EarthPoint(67.0, 180.0), EarthPoint(67.0, -178.0),
            EarthPoint(-18.14, 178.44), EarthPoint(-75.0, 180.0), EarthPoint(0.0, 0.0), EarthPoint(0.0, 180.0), EarthPoint(42.0, 51.0),
            EarthPoint(50.45, -104.62), EarthPoint(78.22, 15.63), EarthPoint(-6.21, 106.85), EarthPoint(-45.0, -75.0), EarthPoint(30.0, 90.0)
        ) + List(15) { EarthPoint(Math.toDegrees(asin(random.nextDouble(-1.0, 1.0))), random.nextDouble(-180.0, 180.0)) }
    }

    @Before
    fun setUp() {
        map = GlobeMap.read(RuntimeEnvironment.getApplication().assets)
        surface = EarthSurface(map, RADIUS, colours)
    }

    /** The colour at x to the right and y up, in radii. */
    private fun colourAt(x: Double, y: Double): Int =
        surface.bitmap.getPixel(floor(surface.bitmap.width / 2 + x * RADIUS).toInt(), floor(surface.bitmap.height / 2 - y * RADIUS).toInt())

    /** The middle of the pixel at x, y, as a direction in the view; null when it is not well on the globe. */
    private fun pixelMiddle(x: Double, y: Double): DoubleArray? {
        val px = (floor(x * RADIUS) + 0.5) / RADIUS
        val py = (floor(y * RADIUS) + 0.5) / RADIUS
        val r2 = px * px + py * py
        return if (sqrt(r2) > 1 - 1.0 / RADIUS) null else doubleArrayOf(px, py, sqrt(1 - r2))
    }

    /** The inverse orthographic projection, by Snyder, "Map Projections: A Working Manual" (USGS PP 1395), equations 20-14 and 20-15. */
    private fun groundAt(view: EarthPoint, direction: DoubleArray): EarthPoint {
        val (x, y, cosC) = direction
        val latitude = Math.toRadians(view.latitudeDegrees)
        val rho = hypot(x, y)
        if (rho == 0.0) return view
        val phi = asin((cosC * sin(latitude) + y * cos(latitude)).coerceIn(-1.0, 1.0))
        val turn = atan2(x, cosC * cos(latitude) - y * sin(latitude))
        val longitude = Math.IEEEremainder(view.longitudeDegrees + Math.toDegrees(turn), 360.0)
        return EarthPoint(Math.toDegrees(phi), longitude)
    }

    private fun project(view: EarthPoint, point: EarthPoint): DoubleArray {
        val a = Math.toRadians(view.latitudeDegrees)
        val b = Math.toRadians(point.latitudeDegrees)
        val turn = Math.toRadians(point.longitudeDegrees - view.longitudeDegrees)
        return doubleArrayOf(cos(b) * sin(turn), cos(a) * sin(b) - sin(a) * cos(b) * cos(turn), sin(a) * sin(b) + cos(a) * cos(b) * cos(turn))
    }

    /** The ground of [view] with the Sun over its middle, so that all of the near side has day. */
    private fun paintByDay(view: EarthPoint) {
        surface.turnTo(GlobeOrientation().apply { centerOn(view) })
        surface.light(0f, 0f, 1f)
    }

    /**
     * 5,000 points in each of 30 views. A pixel on a coast is a mixture, so there and only there a point may have another colour than
     * the raw map says: within [COAST_PIXELS] pixels, that is 0.24° of the ground in the middle of the picture.
     */
    @Test
    fun landAndSeaAreWhereTheRawMapHasThem() {
        val random = Random(5000)
        val coast = raw.coast(0.05)
        var points = 0
        var onCoast = 0
        var farthest = 0.0
        for (view in views) {
            paintByDay(view)
            val doubtful = ArrayList<DoubleArray>()
            var tried = 0
            while (tried < 5000) {
                val pixel = pixelMiddle(random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0)) ?: continue
                tried++
                val expected = if (raw.isLand(groundAt(view, pixel))) colours.land else colours.sea
                if (colourAt(pixel[0], pixel[1]) != expected) doubtful += pixel
            }
            points += tried
            onCoast += doubtful.size
            val nearCoast = coast.map { project(view, it) }.filter { it[2] > -0.02 }
            for (pixel in doubtful) {
                val away = nearCoast.minOf { hypot(it[0] - pixel[0], it[1] - pixel[1]) } * RADIUS
                assertTrue("$view, ${groundAt(view, pixel)}: $away pixels from a coast", away <= COAST_PIXELS)
                farthest = maxOf(farthest, away)
            }
        }
        println("GLOBE | $points points, $onCoast on a coast, the farthest $farthest pixels from it")
        assertTrue("$onCoast of $points on a coast", onCoast < points / 20)
    }

    /**
     * Seen from the exact opposite of a point of the map, that point has no direction. Within some metres of it land and sea were
     * exchanged. The first is at the mouth of the Amazon, opposite Halmahera; the others are points of the longest coasts, because a
     * small island on the far side is left out as a whole.
     */
    @Test
    fun landAndSeaAreRightOppositeAPointOfTheMap() {
        val random = Random(81)
        val others = raw.land.sortedByDescending { it.size }.take(3).flatMap { ring -> List(20) { i -> (ring.size / 2 * i / 20 * 2).let { EarthPoint(ring[it + 1], ring[it]) } } }
            .filter { abs(it.latitudeDegrees) < 89 }
        val wrongViews = ArrayList<String>()
        for ((point, count) in listOf(EarthPoint(-1.366667, -51.983333) to 100) + others.map { it to 12 }) repeat(count) {
            val metres = random.nextDouble(8.0)
            val angle = random.nextDouble(2 * Math.PI)
            val east = metres / METRES_PER_DEGREE * cos(angle) / cos(Math.toRadians(point.latitudeDegrees))
            val view = EarthPoint(-point.latitudeDegrees + metres / METRES_PER_DEGREE * sin(angle), Math.IEEEremainder(point.longitudeDegrees + 180 + east, 360.0))
            paintByDay(view)
            val pixels = generateSequence { pixelMiddle(random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0)) ?: doubleArrayOf() }.filter { it.isNotEmpty() }.take(60)
            val wrong = pixels.count { colourAt(it[0], it[1]) != if (raw.isLand(groundAt(view, it))) colours.land else colours.sea }
            if (wrong > 15) wrongViews += "%.1f m from the opposite of $point: $wrong of 60".format(metres) // a few are on a coast
        }
        assertEquals("", wrongViews.joinToString("\n"))
    }

    /** Along the cut of the map no pixel has another colour than its neighbours of the same ground: Chukotka, Wrangel Island, Antarctica. */
    @Test
    fun noSeamAlongThe180thMeridian() {
        val coast = raw.coast(0.02)
        val inland = listOf(65.1 to 68.9, 71.0 to 71.5, -89.9 to -84.4)
        for ((from, to) in inland) {
            val view = EarthPoint((from + to) / 2, 175.0)
            paintByDay(view)
            val nearCoast = coast.map { project(view, it) }.filter { it[2] > 0 }
            var looked = 0
            for (step in 0..200) for (beside in listOf(-0.1, 0.0, 0.1)) {
                val point = EarthPoint(from + (to - from) * step / 200, 180 + beside)
                val at = project(view, point)
                if (nearCoast.any { hypot(it[0] - at[0], it[1] - at[1]) * RADIUS < COAST_PIXELS }) continue
                val expected = if (raw.isLand(EarthPoint(point.latitudeDegrees, if (beside < 0) 179.9 else -179.9))) colours.land else colours.sea
                assertEquals("$from to $to, step $step", expected, colourAt(at[0], at[1]))
                if (expected == colours.land) looked++
            }
            assertTrue("$from to $to: only $looked points", looked > 20)
        }
    }

    /** The colour of the sea by the altitude of the Sun there: day above -0.833°, night below -18°, ever darker in between. */
    @Test
    fun theEdgeOfTheLightIsTheRealOne() {
        val coast = raw.coast(0.5) + raw.cities // Okinawa is not on the map, but the lights of Naha are
        val random = Random(18)
        val moments = listOf("2026-12-27T22:25:00Z", "2026-06-21T06:00:00Z", "2026-03-20T14:46:00Z", "2026-09-23T18:00:00Z")
        for ((i, view) in views.take(12).withIndex()) {
            val sun = pointUnderSun(Instant.parse(moments[i % moments.size]))
            surface.turnTo(GlobeOrientation().apply { centerOn(view) })
            project(view, sun).let { surface.light(it[0].toFloat(), it[1].toFloat(), it[2].toFloat()) }
            val twilight = ArrayList<Pair<Double, Int>>()
            val nearCoast = coast.map { project(view, it) }.filter { it[2] > -0.05 }
            repeat(20_000) {
                val pixel = pixelMiddle(random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0)) ?: return@repeat
                val ground = groundAt(view, pixel)
                val altitude = 90 - distanceDegrees(ground, sun)
                val colour = colourAt(pixel[0], pixel[1])
                if (altitude > HORIZON + EDGE_DEGREES) {
                    assertTrue("$view $ground $altitude", isBetween(colour, colours.sea, colours.land))
                } else if (!raw.isLand(ground) && isFarFrom(nearCoast, pixel)) {
                    if (altitude < HORIZON - EDGE_DEGREES) assertTrue("$view $ground $altitude is still day", colour != colours.sea)
                    if (altitude < NIGHT - EDGE_DEGREES) assertEquals("$view $ground $altitude", colours.seaNight, colour)
                    if (altitude > NIGHT) twilight += altitude to colour
                }
            }
            val byAltitude = twilight.sortedByDescending { it.first }.map { Color.green(it.second) }
            byAltitude.zipWithNext { higher, lower -> assertTrue("$view: $higher then $lower", lower <= higher + 1) }
        }
    }

    private fun isBetween(colour: Int, a: Int, b: Int): Boolean = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).all {
        it(colour) in minOf(it(a), it(b)) - 1..maxOf(it(a), it(b)) + 1
    }

    /** No coast or city within 0.045 radii on the picture, which is as far as the widest city light reaches, and so no mixed pixel either. */
    private fun isFarFrom(coast: List<DoubleArray>, pixel: DoubleArray) = coast.none { hypot(it[0] - pixel[0], it[1] - pixel[1]) < 0.045 }

    /** Tokyo: dark at 3.5° below the horizon as the land around it, lit at 11° below. */
    @Test
    fun theLightsOfACityComeOnInTheTwilight() {
        val tokyo = EarthPoint(35.69, 139.75)
        surface.turnTo(GlobeOrientation().apply { centerOn(tokyo) })
        fun brightness(altitude: Double): Int {
            val sine = sin(Math.toRadians(altitude)).toFloat()
            surface.light(-sqrt(1 - sine * sine), 0f, sine)
            return Color.red(colourAt(0.0, 0.0))
        }
        val land = ground(altitude = -3.5)
        assertTrue("${brightness(-3.5)} beside $land", brightness(-3.5) <= land + 1)
        assertTrue(brightness(-11.0) > brightness(-7.0) && brightness(-7.0) > 1.2 * ground(altitude = -7.0))
        assertTrue(brightness(-30.0) > 150)
    }

    private fun ground(altitude: Double): Int {
        val pixel = GroundColours(colours).at(255.toByte(), LightTables.darkness[LightTables.step(sin(Math.toRadians(altitude)).toFloat())])
        val asBitmap = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        asBitmap.copyPixelsFromBuffer(java.nio.IntBuffer.wrap(intArrayOf(pixel)))
        return Color.red(asBitmap.getPixel(0, 0))
    }

    @Test
    fun outsideOfTheAirNothingIsPainted() {
        paintByDay(views[0])
        assertEquals(0, surface.bitmap.getPixel(0, 0))
        assertEquals(0, surface.bitmap.getPixel(surface.bitmap.width - 1, surface.bitmap.height - 1))
    }

    private companion object {
        const val RADIUS = 360
        const val COAST_PIXELS = 1.5
        const val HORIZON = -0.8333
        const val NIGHT = -18.0
        const val METRES_PER_DEGREE = 111_195.0

        /** A pixel is 0.16° wide in the middle; the first steps of the darkness are less than one step of a colour. */
        const val EDGE_DEGREES = 0.15
    }
}
