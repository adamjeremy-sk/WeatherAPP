// Turns closed lines on the sphere into closed lines on the picture, right up to the edge of the globe: the cut of land at the horizon.
package com.weatherapp.libre.globe

import android.graphics.Path
import kotlin.math.sqrt

/**
 * The near half of the globe is drawn as it is seen. The far half is folded out around it: a point there keeps its direction from
 * the middle and lies on a circle of [OUTSIDE] radii. So a shape that goes over the edge leaves the disc exactly where its line
 * crosses the edge, runs around outside, and comes back where it crosses again; who draws the disc alone never sees the rest.
 *
 * A line around the far side may pass the antipode on the one side or on the other, which decides what is inside of it. Instead of
 * asking that for each shape, one point is checked at the end that must be sea ([OPEN_SEA]): if it came out as inside, inside and
 * outside are changed for the whole picture.
 */
internal class ShapeProjector(private val shapes: SphereShapes) {

    /** The lines, x to the right and y up in radii of the globe, two numbers a point. */
    private var points = FloatArray(4 * shapes.starts.last() + 64)
    private var used = 0
    private val lineEnds = IntArray(shapes.ringCount)
    private var lines = 0

    /** Whether the area outside of all lines is the filled one. */
    var isInsideOut = false
        private set

    fun project(view: GlobeOrientation) {
        used = 0
        lines = 0
        for (ring in 0 until shapes.ringCount) {
            if (view.towardsEye(shapes.caps, 4 * ring) < -shapes.caps[4 * ring + 3]) continue // wholly on the far side
            val before = used
            projectRing(view, shapes.starts[ring], shapes.starts[ring + 1])
            if (used > before) lineEnds[lines++] = used
        }
        val sea = nearestOpenSea(view)
        isInsideOut = isInsideLines(view.right(OPEN_SEA, sea), view.up(OPEN_SEA, sea))
    }

    private fun projectRing(view: GlobeOrientation, first: Int, end: Int) {
        val points = shapes.points
        var last = end - 1
        while (last > first && isOpposite(view, last)) last--
        var x0 = view.right(points, 3 * last)
        var y0 = view.up(points, 3 * last)
        var z0 = view.towardsEye(points, 3 * last)
        for (i in first until end) {
            if (isOpposite(view, i)) continue
            val x1 = view.right(points, 3 * i)
            val y1 = view.up(points, 3 * i)
            val z1 = view.towardsEye(points, 3 * i)
            if (z0 >= 0 && z1 >= 0) {
                add(x1, y1)
            } else if (z0 < 0 && z1 < 0) {
                goOutside(x0, y0, x1, y1, 0)
            } else {
                val part = z0 / (z0 - z1)
                val x = x0 + (x1 - x0) * part
                val y = y0 + (y1 - y0) * part
                val toEdge = 1 / sqrt(x * x + y * y)
                if (z0 >= 0) {
                    add(x * toEdge, y * toEdge)
                    add(x * toEdge * OUTSIDE, y * toEdge * OUTSIDE)
                    goOutside(x, y, x1, y1, 0)
                } else {
                    goOutside(x0, y0, x, y, 0)
                    add(x * toEdge, y * toEdge)
                    add(x1, y1)
                }
            }
            x0 = x1
            y0 = y1
            z0 = z1
        }
    }

    /**
     * Whether point [i] is so near to the antipode of the middle that it has no direction from there, only rounding errors. Such a
     * point is left out, which moves a line on the far side by some metres: the way goes on in the direction of the point before.
     */
    private fun isOpposite(view: GlobeOrientation, i: Int): Boolean {
        val x = view.right(shapes.points, 3 * i)
        val y = view.up(shapes.points, 3 * i)
        return x * x + y * y < NO_DIRECTION * NO_DIRECTION && view.towardsEye(shapes.points, 3 * i) < 0
    }

    /**
     * Adds the way outside the disc from the direction of ([ax], [ay]) to that of ([bx], [by]), without the first point. Between two
     * directions more than 60° apart the straight line would come too near to the disc, so the point in between comes first: that
     * where the edge is nearest to the antipode, and after it plain halves.
     */
    private fun goOutside(ax: Float, ay: Float, bx: Float, by: Float, depth: Int) {
        val a = sqrt(ax * ax + ay * ay).coerceAtLeast(TINY)
        val b = sqrt(bx * bx + by * by).coerceAtLeast(TINY)
        if (depth < 4 && ax * bx + ay * by < 0.5f * a * b) {
            var x: Float
            var y: Float
            if (depth == 0) {
                val dx = bx - ax
                val dy = by - ay
                val part = (-(ax * dx + ay * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
                x = ax + dx * part
                y = ay + dy * part
                if (x * x + y * y < TINY * TINY) { // through the antipode itself: either side will do
                    x = -dy
                    y = dx
                }
            } else {
                x = ax / a + bx / b
                y = ay / a + by / b
            }
            goOutside(ax, ay, x, y, depth + 1)
            goOutside(x, y, bx, by, depth + 1)
        } else {
            add(bx / b * OUTSIDE, by / b * OUTSIDE)
        }
    }

    private fun add(x: Float, y: Float) {
        if (used + 2 > points.size) points = points.copyOf(points.size * 2)
        points[used++] = x
        points[used++] = y
    }

    private fun nearestOpenSea(view: GlobeOrientation): Int {
        var best = 0
        for (at in OPEN_SEA.indices step 3) if (view.towardsEye(OPEN_SEA, at) > view.towardsEye(OPEN_SEA, best)) best = at
        return best
    }

    /** Whether a ray from (x, y) to the right crosses the lines an odd number of times. */
    private fun isInsideLines(x: Float, y: Float): Boolean {
        var inside = false
        var start = 0
        for (line in 0 until lines) {
            var before = lineEnds[line] - 2
            for (at in start until lineEnds[line] step 2) {
                val y0 = points[before + 1]
                val y1 = points[at + 1]
                if ((y0 > y) != (y1 > y) && x < points[before] + (points[at] - points[before]) * (y - y0) / (y1 - y0)) inside = !inside
                before = at
            }
            start = lineEnds[line]
        }
        return inside
    }

    /** Writes the shapes into [path], for even-odd filling, with the middle of the globe at ([centerX], [centerY]). */
    fun writeTo(path: Path, centerX: Float, centerY: Float, radius: Float) {
        path.rewind()
        path.fillType = Path.FillType.EVEN_ODD
        var at = 0
        for (line in 0 until lines) {
            path.moveTo(centerX + points[at] * radius, centerY - points[at + 1] * radius)
            at += 2
            while (at < lineEnds[line]) {
                path.lineTo(centerX + points[at] * radius, centerY - points[at + 1] * radius)
                at += 2
            }
            path.close()
        }
        if (isInsideOut) {
            val all = 2 * OUTSIDE * radius
            path.addRect(centerX - all, centerY - all, centerX + all, centerY + all, Path.Direction.CW)
        }
    }

    internal companion object {
        /** A straight line between two points here, up to 73° apart, does not touch the disc. */
        const val OUTSIDE = 1.25f

        private const val TINY = 1e-6f

        /** 64 m on the ground, a hundred times the rounding error. */
        private const val NO_DIRECTION = 1e-5f

        /** Points of the open sea more than 4° from any land of the map; from everywhere, one of them is less than 65° away and so well on the near side. */
        val OPEN_SEA_POINTS = listOf(
            EarthPoint(88.0, -170.0), EarthPoint(30.0, -42.0), EarthPoint(-28.0, -16.0), EarthPoint(-32.0, 85.0),
            EarthPoint(33.0, 165.0), EarthPoint(-20.0, -115.0), EarthPoint(38.0, -145.0), EarthPoint(-55.0, -140.0), EarthPoint(-50.0, 110.0), EarthPoint(12.0, 63.0)
        )

        private val OPEN_SEA = FloatArray(3 * OPEN_SEA_POINTS.size).also {
            OPEN_SEA_POINTS.forEachIndexed { i, point -> writeDirection(point.latitudeDegrees, point.longitudeDegrees, it, 3 * i) }
        }
    }
}
