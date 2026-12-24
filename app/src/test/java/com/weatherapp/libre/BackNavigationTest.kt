package com.weatherapp.libre

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackNavigationTest {

    @Test
    fun testShouldInterceptBack_matrix() {
        // Menu depth > 0 must intercept regardless of drawer or subtab
        assertTrue(
            "Menu depth > 0 on CURRENT with drawer closed must intercept",
            MainActivity.shouldInterceptBack(menuDepth = 1, drawerOpen = false, subTab = InlineSubTab.CURRENT, startSection = InlineSubTab.CURRENT)
        )
        assertTrue(
            "Menu depth > 0 on HOURLY with drawer open must intercept",
            MainActivity.shouldInterceptBack(menuDepth = 2, drawerOpen = true, subTab = InlineSubTab.HOURLY, startSection = InlineSubTab.CURRENT)
        )

        // Zero depth with drawer open must intercept
        assertTrue(
            "Zero depth with drawer open on CURRENT must intercept",
            MainActivity.shouldInterceptBack(menuDepth = 0, drawerOpen = true, subTab = InlineSubTab.CURRENT, startSection = InlineSubTab.CURRENT)
        )
        assertTrue(
            "Zero depth with drawer open on HOURLY must intercept",
            MainActivity.shouldInterceptBack(menuDepth = 0, drawerOpen = true, subTab = InlineSubTab.HOURLY, startSection = InlineSubTab.CURRENT)
        )

        // Zero depth with drawer closed
        assertFalse(
            "Zero depth, drawer closed on CURRENT must NOT intercept (system default exit)",
            MainActivity.shouldInterceptBack(menuDepth = 0, drawerOpen = false, subTab = InlineSubTab.CURRENT, startSection = InlineSubTab.CURRENT)
        )
        assertTrue(
            "Zero depth, drawer closed on HOURLY must intercept",
            MainActivity.shouldInterceptBack(menuDepth = 0, drawerOpen = false, subTab = InlineSubTab.HOURLY, startSection = InlineSubTab.CURRENT)
        )
        assertTrue(
            "Zero depth, drawer closed on NATURAL_LIGHT must intercept",
            MainActivity.shouldInterceptBack(menuDepth = 0, drawerOpen = false, subTab = InlineSubTab.NATURAL_LIGHT, startSection = InlineSubTab.CURRENT)
        )
    }

    @Test
    fun theSectionOfTheStartDoesNotHoldBackTheEnd() {
        fun intercepts(open: InlineSubTab) =
            MainActivity.shouldInterceptBack(menuDepth = 0, drawerOpen = false, subTab = open, startSection = InlineSubTab.SEVEN_DAY)
        assertFalse("It is open, as at the start", intercepts(InlineSubTab.SEVEN_DAY))
        assertFalse("Nothing is open", intercepts(InlineSubTab.CURRENT))
        assertTrue("Another one is open", intercepts(InlineSubTab.HOURLY))
        assertTrue(MainActivity.shouldInterceptBack(menuDepth = 1, drawerOpen = false, subTab = InlineSubTab.SEVEN_DAY, startSection = InlineSubTab.SEVEN_DAY))
        assertTrue(MainActivity.shouldInterceptBack(menuDepth = 0, drawerOpen = true, subTab = InlineSubTab.SEVEN_DAY, startSection = InlineSubTab.SEVEN_DAY))
    }
}
