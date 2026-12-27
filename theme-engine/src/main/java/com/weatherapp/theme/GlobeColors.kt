// The colours of the globe under one theme: the ground, the light, the Sun, the Moon and the name of the place.
package com.weatherapp.theme

data class GlobeColors(
    /** The ground by day and by night, and the tone that lies over both in the twilight. */
    val sea: Int,
    val land: Int,
    val seaNight: Int,
    val landNight: Int,
    val dusk: Int,
    val cityLight: Int,
    /** The thin light around the globe, and its edge, which is seen by night too. */
    val air: Int,
    val edge: Int,
    /** The way of the Sun by the light at the place: day, golden hour, blue hour, twilight, night. The Sun has the first two. */
    val sunDay: Int,
    val sunGolden: Int,
    val sunBlue: Int,
    val sunTwilight: Int,
    val sunNight: Int,
    /** The bright middle of the Sun. */
    val sunCore: Int,
    val moonLit: Int,
    val moonDark: Int,
    val moonEdge: Int,
    val moonPath: Int,
    val pin: Int,
    /** The name on the globe, and the darkest tone: around the name, so that it is readable over any ground, and towards the edge of the globe. */
    val name: Int,
    val shadow: Int
)
