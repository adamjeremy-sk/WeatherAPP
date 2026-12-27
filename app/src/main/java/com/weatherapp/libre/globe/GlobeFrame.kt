// Where the globe is in the picture, and the sizes of all that belongs to it, in radii of the globe.
package com.weatherapp.libre.globe

import kotlin.math.floor

/** The middle and the radius of the globe in pixels, and how it is turned. */
class GlobeFrame {
    var centerX = 0f
        private set
    var centerY = 0f
        private set
    var radius = 0f
        private set
    val view = GlobeOrientation()

    /** Whole pixels, so that the ground, which is painted pixel by pixel, is drawn as it is and stays sharp. */
    fun place(width: Int, height: Int) {
        centerX = (width / 2).toFloat()
        centerY = (height / 2).toFloat()
        radius = floor(minOf(width, height) / 2 / EXTENT).coerceAtLeast(1f)
    }

    /** Where the Sun's or the Moon's place at the height [HEIGHT] above the ground is drawn, for a [x] or [y] of the view. */
    fun skyX(x: Float): Float = centerX + x * HEIGHT * radius
    fun skyY(y: Float): Float = centerY - y * HEIGHT * radius

    companion object {
        /** The Sun and the Moon go round at this many radii from the middle: not to scale, so that they are in the picture. */
        const val HEIGHT = 1.36f

        const val SUN = 0.095f
        const val MOON = 0.084f

        /** What is in front is drawn larger by this part, what is behind smaller, as if it were nearer and farther. */
        const val DEPTH = 0.32f

        /** The Sun beside the globe with its glow, and a little air. */
        const val EXTENT = 1.52f

        /** The size of a thing that is [z] towards the eye. */
        fun nearness(z: Float): Float = 1 + DEPTH * z
    }
}
