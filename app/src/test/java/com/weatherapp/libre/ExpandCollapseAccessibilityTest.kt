// Tests what a screen reader gets from an expandable forecast card: its label and its state, in English and French.
package com.weatherapp.libre

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExpandCollapseAccessibilityTest {

    @Test
    fun cardReadsItsLabelAndStateInEnglish() {
        assertEquals("Monday, expanded", describedAs(isExpanded = true))
        assertEquals("Monday, collapsed", describedAs(isExpanded = false))
    }

    @Test
    @Config(qualifiers = "fr")
    fun cardReadsItsLabelAndStateInFrench() {
        assertEquals("Monday, développé", describedAs(isExpanded = true))
        assertEquals("Monday, réduit", describedAs(isExpanded = false))
    }

    private fun describedAs(isExpanded: Boolean): String {
        val card = View(RuntimeEnvironment.getApplication())
        ExpandCollapseHelper.setupExpandableAccessibility(card, "Monday", isExpanded)
        return card.contentDescription.toString()
    }
}
