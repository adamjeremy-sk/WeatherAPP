// Tests that the "Data Information" box names what was filled from best match, in English and French.
package com.weatherapp.libre

import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UvVisibilityNoteTest {

    private var screen: MainScreenHarness? = null

    @After
    fun close() {
        screen?.close()
    }

    /** The lines of the box of a stored forecast that says [filled] was filled. */
    private fun boxLines(filled: String?): List<String> {
        val harness = MainScreenHarness().also { screen = it }
        val fetched = minutesAgo(0)
        var json = forecastJson(edmontonZone, fetched, 5.0)
        if (filled != null) json = json.trimEnd().removeSuffix("}") + ",\"filled_from_best_match\":\"$filled\"}"
        harness.preferences.storeForecastFile(edmonton, json, fetched.toEpochMilli())
        harness.open()
        harness.await("the forecast") { harness.text(R.id.tvUvIndex).startsWith("1") }
        harness.main.findViewById<android.view.View>(R.id.layoutHeroSection).performClick()
        harness.idle()
        return ShadowDialog.getLatestDialog().findViewById<TextView>(android.R.id.message).text.toString().lines()
    }

    @Test
    fun noLineWhenNothingWasFilled() {
        val lines = boxLines(null)

        assertEquals(lines.toString(), 2, lines.size)
        assertEquals("Source: GEM", lines[1])
    }

    @Test
    fun theUvIndexIsNamed() {
        assertEquals("UV index from Open-Meteo's best match", boxLines("uv_index").drop(2).single())
    }

    @Test
    fun theVisibilityIsNamed() {
        assertEquals("Visibility from Open-Meteo's best match", boxLines("visibility").drop(2).single())
    }

    @Test
    fun bothAreNamed() {
        assertEquals("UV index and visibility from Open-Meteo's best match", boxLines("both").drop(2).single())
    }

    @Test
    @Config(qualifiers = "fr")
    fun bothAreNamedInFrench() {
        val line = boxLines("both").drop(2).single()

        assertEquals("Indice UV et visibilité\u00a0: «\u00a0best match\u00a0» d’Open-Meteo", line)
    }
}
