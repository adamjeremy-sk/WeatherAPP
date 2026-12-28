// Tests how the name of a place is divided into lines: evenly, at spaces rather than hyphens, and never in a word.
package com.weatherapp.libre.globe

import org.junit.Assert.assertEquals
import org.junit.Test

class NameLinesTest {

    /** Every letter is one wide. */
    private fun divided(name: String, room: Int) = nameInLines(name, room.toFloat()) { it.length.toFloat() }

    @Test
    fun aNameThatFitsStaysOnOneLine() {
        assertEquals("Regina", divided("Regina", 6))
        assertEquals("Saint-Louis-du-Ha! Ha!", divided("Saint-Louis-du-Ha! Ha!", 22))
    }

    @Test
    fun aLongOneIsDividedEvenly() {
        assertEquals("Saint-Louis-\ndu-Ha! Ha!", divided("Saint-Louis-du-Ha! Ha!", 18))
        assertEquals("Amundsen–Scott\nSouth Pole", divided("Amundsen–Scott South Pole", 18))
        assertEquals("Saint-Jean-\nsur-Richelieu", divided("Saint-Jean-sur-Richelieu", 18))
        assertEquals("San Miguel\nde Tucumán", divided("San Miguel de Tucumán", 14))
    }

    @Test
    fun moreLinesOnlyWhereTwoAreNotEnough() = assertEquals("San\nMiguel de\nTucumán", divided("San Miguel de Tucumán", 9))

    @Test
    fun aWordStaysWhole() {
        assertEquals("Llanfairpwllgwyngyll", divided("Llanfairpwllgwyngyll", 10))
        assertEquals("Bad\nLangensalzahausen", divided("Bad Langensalzahausen", 10))
    }
}
