// Tests which sections the main page shows for a saved menu order, in which order and groups, and which rows Organize Menu has.
package com.weatherapp.libre

import org.junit.Assert.assertEquals
import org.junit.Test

class SectionOrderTest {

    private fun groups(vararg order: String, hidden: Set<InlineSubTab> = emptySet()) = sectionGroups(order.toList()) { it !in hidden }

    @Test
    fun theOrderOfTodayGivesThreeGroups() {
        assertEquals(
            listOf(
                listOf(InlineSubTab.HOURLY, InlineSubTab.SEVEN_DAY),
                listOf(InlineSubTab.NATURAL_LIGHT, InlineSubTab.LUNAR_CALENDAR, InlineSubTab.NIGHT_VISIBILITY, InlineSubTab.DARK_SKY),
                listOf(InlineSubTab.SOLUNAR)
            ),
            sectionGroups(MenuPreferences.DEFAULT_MENU_ORDER) { true }
        )
    }

    @Test
    fun theCurrentWeatherIsNoSectionWhereverItStands() {
        assertEquals(listOf(listOf(InlineSubTab.SOLUNAR, InlineSubTab.HOURLY)), groups("SOLUNAR", "CURRENT", "HOURLY"))
    }

    @Test
    fun hiddenSectionsAndGroupsWithoutASectionAreLeftOut() {
        assertEquals(
            listOf(listOf(InlineSubTab.HOURLY), listOf(InlineSubTab.SOLUNAR)),
            groups("SEPARATOR", "HOURLY", "SEPARATOR", "SEPARATOR", "DARK_SKY", "SEPARATOR", "SOLUNAR", "SEPARATOR", hidden = setOf(InlineSubTab.DARK_SKY))
        )
        assertEquals(emptyList<Any>(), groups("CURRENT", "SEPARATOR", "DARK_SKY", hidden = setOf(InlineSubTab.DARK_SKY)))
    }

    @Test
    fun aNameThatIsNoSectionOrComesTwiceIsSkipped() {
        assertEquals(listOf(listOf(InlineSubTab.HOURLY, InlineSubTab.SOLUNAR)), groups("HOURLY", "TIDES", "hourly", "SOLUNAR", "HOURLY"))
    }

    @Test
    fun organizeMenuHasTheSectionsOnceAndEverySeparator() {
        assertEquals(
            listOf("SOLUNAR", "SEPARATOR", "SEPARATOR", "HOURLY", "SEPARATOR"),
            organizableItems(listOf("SOLUNAR", "TIDES", "SEPARATOR", "CURRENT", "SEPARATOR", "HOURLY", "SOLUNAR", "SEPARATOR"))
        )
    }
}
