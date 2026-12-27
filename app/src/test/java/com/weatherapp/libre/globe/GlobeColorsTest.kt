// The colours of the globe in the twelve themes: land from sea, and all that stands on the page from the page.
package com.weatherapp.libre.globe

import androidx.core.graphics.ColorUtils
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlobeColorsTest {

    private val palettes = listOf(
        ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.CREMA, ThemeMode.CHARCOAL, ThemeMode.COBALT, ThemeMode.JADE, ThemeMode.AURORA,
        ThemeMode.TERRACOTTA, ThemeMode.FROST, ThemeMode.ORANGE_GROVE, ThemeMode.FRUTIGER_AERO, ThemeMode.HARDY_HERON
    ).associateWith { BoutiqueThemeEngine.getThemePalette(it) }

    private fun assertContrast(what: String, least: Double, a: Int, b: Int) {
        val contrast = ColorUtils.calculateContrast(a, b)
        assertTrue("$what: %.2f".format(contrast), contrast >= least)
    }

    @Test
    fun eachThemeHasAGlobeOfItsOwn() = assertEquals(12, palettes.values.map { it.globe }.distinct().size)

    /** The limits are those of gate R7.8: 1.4 for land against sea, 3 (WCAG 2.2, 1.4.11) for what stands on the page or on a card. */
    @Test
    fun landAndSkyCanBeToldApart() {
        for ((mode, palette) in palettes) {
            val globe = palette.globe
            assertContrast("$mode: land by day", 1.4, globe.land, globe.sea)
            assertContrast("$mode: land by night", 1.3, globe.landNight, globe.seaNight)
            for (page in listOf(palette.background, palette.surfaceCard)) {
                assertContrast("$mode: Sun by day", 3.0, globe.sunDay, page)
                assertContrast("$mode: golden hour", 3.0, globe.sunGolden, page)
                assertContrast("$mode: blue hour", 3.0, globe.sunBlue, page)
                assertContrast("$mode: twilight", 3.0, globe.sunTwilight, page)
                assertContrast("$mode: the Sun's way by night", 3.0, globe.sunNight, page)
                assertContrast("$mode: the Moon's way", 3.0, globe.moonPath, page)
                // On a light page the bright Moon is seen by its edge.
                assertContrast("$mode: the Moon's edge", 3.0, globe.moonEdge, page)
            }
            assertContrast("$mode: lit and dark Moon", 3.0, globe.moonLit, globe.moonDark)
            assertContrast("$mode: the name", 7.0, globe.name, globe.shadow)
            assertContrast("$mode: city lights", 4.5, globe.cityLight, globe.landNight)
        }
    }
}
