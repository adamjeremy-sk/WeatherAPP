// The turn of the globe from one place to another: exact at both ends, even, the shortest, and never bent.
package com.weatherapp.libre.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.sqrt
import kotlin.random.Random

class GlobeTurnTest {

    private val axes = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    /** The nine numbers of a view: what it makes of the three axes. */
    private fun numbers(view: GlobeOrientation) = (0 until 9 step 3).flatMap { listOf(view.right(axes, it), view.up(axes, it), view.towardsEye(axes, it)) }

    private fun angleDegrees(a: GlobeOrientation, b: GlobeOrientation): Double {
        val trace = numbers(a).zip(numbers(b)) { x, y -> x.toDouble() * y }.sum()
        return Math.toDegrees(acos(((trace - 1) / 2).coerceIn(-1.0, 1.0)))
    }

    private fun view(place: EarthPoint) = GlobeOrientation().apply { centerOn(place) }

    private val pairs = Random(9).let { random ->
        fun any() = EarthPoint(Math.toDegrees(asin(random.nextDouble(-1.0, 1.0))), random.nextDouble(-180.0, 180.0))
        List(300) { any() to any() } + listOf(
            EarthPoint(50.45, -104.62) to EarthPoint(-33.87, 151.21), // Regina, Sydney
            EarthPoint(50.0, 10.0) to EarthPoint(-50.0, -170.0), // antipodes
            EarthPoint(0.0, 0.0) to EarthPoint(0.0, 180.0),
            EarthPoint(-90.0, 0.0) to EarthPoint(90.0, 0.0),
            EarthPoint(60.0, 30.0) to EarthPoint(60.0, 30.0)
        )
    }

    @Test
    fun itGoesFromTheOneViewToTheOtherByEvenSteps() {
        val turn = GlobeTurn()
        for ((from, to) in pairs) {
            turn.set(view(from), view(to))
            val whole = angleDegrees(view(from), view(to))
            val before = GlobeOrientation()
            val now = GlobeOrientation()
            turn.at(0.0, before)
            assertEquals(0.0, angleDegrees(before, view(from)), 0.1)
            for (step in 1..10) {
                turn.at(step / 10.0, now)
                assertEquals("$from to $to, step $step", whole / 10, angleDegrees(before, now), 0.1)
                val lengths = numbers(now).chunked(3).map { sqrt(it.sumOf { x -> (x * x).toDouble() }) }
                for (length in lengths) assertEquals(1.0, length, 1e-5)
                before.copyFrom(now)
            }
            assertEquals(0.0, angleDegrees(now, view(to)), 0.1)
        }
    }

    @Test
    fun thePinnedPlaceIsInTheMiddleNorthUpAndEastRight() {
        for ((place, _) in pairs.filter { (place, _) -> place.latitudeDegrees in -88.0..88.0 }) {
            val point = FloatArray(3)
            val view = view(place)
            writeDirection(place.latitudeDegrees, place.longitudeDegrees, point, 0)
            assertEquals(1f, view.towardsEye(point, 0), 1e-5f)
            writeDirection(place.latitudeDegrees + 1, place.longitudeDegrees, point, 0)
            assertTrue(view.up(point, 0) > 0.017f)
            writeDirection(place.latitudeDegrees, place.longitudeDegrees + 1, point, 0)
            assertTrue(view.right(point, 0) > 0f)
        }
    }
}
