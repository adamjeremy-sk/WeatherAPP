// Inside and outside of the land are never exchanged, whichever way the globe is turned, and the cut rings of the map are joined.
package com.weatherapp.libre.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.asin
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShapeProjectorTest {

    private val assets get() = RuntimeEnvironment.getApplication().assets

    @Test
    fun thePointsOfTheOpenSeaAreFarFromLandAndOneIsAlwaysInView() {
        val coast = RawMap().coast(0.5)
        for (point in ShapeProjector.OPEN_SEA_POINTS) {
            val nearest = coast.minOf { distanceDegrees(it, point) }
            assertTrue("$point: land at $nearest°", nearest > 4)
        }
        val random = Random(1)
        repeat(20_000) {
            val eye = EarthPoint(Math.toDegrees(asin(random.nextDouble(-1.0, 1.0))), random.nextDouble(-180.0, 180.0))
            val nearest = ShapeProjector.OPEN_SEA_POINTS.minOf { distanceDegrees(eye, it) }
            assertTrue("$eye: $nearest°", nearest < 65)
        }
    }

    /** A small island: in the middle of its own view it is inside, and from its antipode nothing is. */
    @Test
    fun aShapeIsSeenFromItsSideAlone() {
        val island = SphereShapes.of(listOf(MapRing(intArrayOf(3600, 0, 5400, 0, 5400, 1800, 3600, 1800))))
        val projector = ShapeProjector(island)
        val path = android.graphics.Path()
        fun draws(place: EarthPoint): Boolean {
            projector.project(GlobeOrientation().apply { centerOn(place) })
            projector.writeTo(path, 0f, 0f, 1f)
            assertTrue(!projector.isInsideOut)
            return !path.isEmpty
        }
        assertTrue(draws(EarthPoint(5.0, 25.0)))
        assertTrue(draws(EarthPoint(5.0, 110.0))) // over the edge
        assertTrue(!draws(EarthPoint(-5.0, -155.0)))
    }

    @Test
    fun theRingsThatWereCutAreJoined() {
        val raw = readRings(assets.open("globe/land.bin"))
        val joined = joinAtAntimeridian(raw)
        // Chukotka goes with Eurasia and the two halves of Wrangel Island together; Antarctica loses its way to the pole.
        assertEquals(raw.size - 2, joined.size)
        for (ring in joined) for (i in 0 until ring.size) {
            val next = (i + 1) % ring.size
            assertTrue(!(abs(ring.longitude(i)) == 32400 && abs(ring.longitude(next)) == 32400))
            assertTrue(ring.latitude(i) > -16200)
        }
    }

    @Test
    fun aPieceWithoutAPartnerStaysClosed() {
        val alone = MapRing(intArrayOf(32400, 900, 30600, 900, 30600, 1800, 32400, 1800))
        val joined = joinAtAntimeridian(listOf(alone)).single()
        assertEquals(4, joined.size)
        assertEquals(setOf(32400 to 900, 30600 to 900, 30600 to 1800, 32400 to 1800), (0 until 4).map { joined.longitude(it) to joined.latitude(it) }.toSet())
    }

    /** Lake Volta stands in the file twice. */
    @Test
    fun aRingThatComesTwiceIsReadOnce() {
        assertEquals(RawMap().lakes.size - 1, readRings(assets.open("globe/lakes.bin")).size)
    }
}
