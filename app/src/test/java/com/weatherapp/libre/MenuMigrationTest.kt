// Tests what the update to version 35 makes of the saved menu settings, and what the real main page then shows at its start.
package com.weatherapp.libre

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/**
 * The settings are written and read here by their keys in the file, as the versions up to 0.11.0 left them, not through the
 * class under test. "Before" in a comment is what version 33 (0.10.1) showed with them, or 34 (0.11.0) where that is named.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class MenuMigrationTest {

    private lateinit var screen: MainScreenHarness
    private lateinit var file: SharedPreferences

    @Before
    fun setUp() {
        screen = MainScreenHarness()
        screen.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
        file = screen.app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        screen.versionCode = NEW
    }

    @After
    fun tearDown() = screen.close()

    /** The menu settings of an old version; null is what the user never touched. */
    private class Saved(val asMenuItem: Boolean? = null, val default: String? = null, val flags: String? = null, val order: String? = null)

    private fun write(saved: Saved, version: Int?) = file.edit().apply {
        listOf(MENU_ITEM, DEFAULT, FLAGS, ORDER, OPEN_PAGE, VERSION).forEach(::remove)
        saved.asMenuItem?.let { putBoolean(MENU_ITEM, it) }
        saved.default?.let { putString(DEFAULT, it) }
        saved.flags?.let { putString(FLAGS, it) }
        saved.order?.let { putString(ORDER, it) }
        version?.let { putInt(VERSION, it) }
    }.commit()

    private fun update(to: Int = NEW, context: Context = screen.app) = LocationPreferences(context).checkAndPerformVersionMigration(to)

    /** The names with "false" in the saved flags. */
    private fun hidden(): Set<String> =
        file.getString(FLAGS, null).orEmpty().split(",").filter { it.endsWith(":false") }.map { it.substringBefore(":") }.toSet()

    private fun menuSettings(): Map<String, Any?> = listOf(MENU_ITEM, DEFAULT, FLAGS, ORDER, OPEN_PAGE).associateWith { file.all[it] }

    /**
     * [before], updated from each of [versions] (0.9.0 and 0.10.1), is saved as [default] and [hidden], with the order
     * untouched, and the main page, which makes the update itself, starts with [open] and [rows]. The update is also run
     * twice, run again as if its end had been lost, and cut off at each of its writes.
     */
    private fun check(
        before: Saved,
        default: String?,
        hidden: Set<String>,
        open: InlineSubTab?,
        rows: List<InlineSubTab>,
        versions: List<Int> = listOf(31, 33)
    ) {
        for (version in versions) {
            fun assertUpdated(how: String) {
                assertEquals("$how from $version: open at the start", default, file.getString(DEFAULT, null))
                assertEquals("$how from $version: hidden", hidden, hidden())
                assertEquals("$how from $version: order", before.order, file.getString(ORDER, null))
                assertEquals(NEW, file.getInt(VERSION, -1))
            }
            write(before, version)
            update()
            assertUpdated("Once")
            update()
            assertUpdated("Twice")
            file.edit().putInt(VERSION, version).commit()
            update()
            assertUpdated("Again")
            checkCutOff(before, version) { assertUpdated("After a cut") }

            if (version != versions.first()) screen.controller.pause().stop().destroy() // the one of the turn before
            write(before, version)
            screen.open()
            assertEquals("Open at the start from $version", listOfNotNull(open), screen.openPages())
            assertEquals("Saved by the main page from $version", default to hidden, file.getString(DEFAULT, null) to hidden())
            assertEquals(rows, screen.shownRows())
            assertEquals("The current weather", View.VISIBLE, screen.main.findViewById<View>(R.id.layoutHeroSection).visibility)
        }
    }

    /** The app dies at the first write of the update, at the second, and so on; the next start does the update again. */
    private fun checkCutOff(before: Saved, version: Int, assertUpdated: () -> Unit) {
        var writes = 0
        while (true) {
            write(before, version)
            val untouched = menuSettings()
            val wasCut = try {
                update(context = dyingAfter(writes))
                false
            } catch (_: Cut) {
                true
            }
            if (wasCut) {
                assertEquals("Cut at write $writes: the version", version, file.getInt(VERSION, -1))
                assertEquals("Cut at write $writes: all or nothing", untouched, menuSettings())
            }
            update()
            assertUpdated()
            if (!wasCut) break
            writes++
        }
        assertTrue("The update writes $writes times", writes > 0)
    }

    private class Cut : RuntimeException()

    /** The app with a settings file that takes [writes] more writes and no other. */
    private fun dyingAfter(writes: Int): Context = object : ContextWrapper(screen.app) {
        private var left = writes

        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
            val real = super.getSharedPreferences(name, mode)
            return if (name != FILE) real else object : SharedPreferences by real {
                override fun edit(): SharedPreferences.Editor = dying(real.edit())
            }
        }

        private fun dying(real: SharedPreferences.Editor): SharedPreferences.Editor {
            val type = SharedPreferences.Editor::class.java
            return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, arguments ->
                if (method.name in setOf("apply", "commit") && left-- <= 0) throw Cut()
                val result = try {
                    method.invoke(real, *arguments.orEmpty())
                } catch (e: InvocationTargetException) {
                    throw e.targetException
                }
                if (result === real) proxy else result
            } as SharedPreferences.Editor
        }
    }

    // The 7-day list under the current weather, as from the start

    /** Before: the current weather with the 7 days under it. */
    @Test
    fun nothingSaved_allIsClosed() = check(Saved(), "CURRENT", emptySet(), null, TODAY)

    /** Before: the same. Whoever turned the switch of the 7-day list on and off again has the flag "hidden", but saw the list. */
    @Test
    fun placedInlineWithTheFlagHidden_allIsClosedAndTheSevenDaysHaveTheirRow() =
        check(Saved(asMenuItem = false, default = "CURRENT", flags = flags("SEVEN_DAY")), "CURRENT", emptySet(), null, TODAY)

    /** Before: Natural Light. */
    @Test
    fun placedInlineWithAnotherDefault_thatOneStays() =
        check(Saved(asMenuItem = false, default = "NATURAL_LIGHT", flags = flags("SEVEN_DAY")), "NATURAL_LIGHT", emptySet(), InlineSubTab.NATURAL_LIGHT, TODAY)

    /** Before: the hours with the 7 days under them. One section is open at a time, so the 7 days are a row now. */
    @Test
    fun placedInlineWithTheHoursAsDefault_theHoursAreOpen() =
        check(Saved(default = "HOURLY"), "HOURLY", emptySet(), InlineSubTab.HOURLY, TODAY)

    /** Before: the 7-day page, chosen while it was a menu item. */
    @Test
    fun placedInlineWithTheSevenDaysAsDefault_theyStay() =
        check(Saved(asMenuItem = false, default = "SEVEN_DAY", flags = flags("SEVEN_DAY")), "SEVEN_DAY", emptySet(), InlineSubTab.SEVEN_DAY, TODAY)

    /** Before: the current weather with the 7 days. The other flags are the user's. */
    @Test
    fun placedInlineWithOthersHidden_onlyTheSevenDaysAppear() =
        check(
            Saved(flags = flags("SEVEN_DAY", "SOLUNAR", "DARK_SKY")), "CURRENT", setOf("SOLUNAR", "DARK_SKY"), null,
            TODAY - InlineSubTab.SOLUNAR - InlineSubTab.DARK_SKY
        )

    // The 7-day list as a menu item

    /** Before: the current weather alone. */
    @Test
    fun aMenuItemWithoutADefault_allIsClosed() = check(Saved(asMenuItem = true, flags = flags()), "CURRENT", emptySet(), null, TODAY)

    /** Before: the current weather alone. */
    @Test
    fun aMenuItemWithTheCurrentWeatherAsDefault_allIsClosed() =
        check(Saved(asMenuItem = true, default = "CURRENT", flags = flags()), "CURRENT", emptySet(), null, TODAY)

    /** Before: the 7-day page. */
    @Test
    fun aMenuItemThatIsTheDefault_itIsOpen() =
        check(Saved(asMenuItem = true, default = "SEVEN_DAY", flags = flags()), "SEVEN_DAY", emptySet(), InlineSubTab.SEVEN_DAY, TODAY)

    /** Before: the current weather alone, and no 7-day list anywhere. */
    @Test
    fun aMenuItemThatIsHidden_staysHidden() =
        check(Saved(asMenuItem = true, flags = flags("SEVEN_DAY")), "CURRENT", setOf("SEVEN_DAY"), null, TODAY - InlineSubTab.SEVEN_DAY)

    // Defaults

    /** Before: the Solunar page, although it was not in the menu. The menu itself did not let anyone hide the default. */
    @Test
    fun aHiddenDefault_allIsClosed() =
        check(Saved(default = "SOLUNAR", flags = flags("SOLUNAR")), "SOLUNAR", setOf("SOLUNAR"), null, TODAY - InlineSubTab.SOLUNAR)

    /** Before: the current weather with the 7 days; a name that no page has counted as none. */
    @Test
    fun anUnknownDefault_countsAsNone() = check(Saved(default = "TIDES"), "CURRENT", emptySet(), null, TODAY)

    /** Before: the lunar calendar; the current weather was not in the menu. */
    @Test
    fun theCurrentWeatherHidden_itIsThereAnyway() =
        check(Saved(default = "LUNAR_CALENDAR", flags = flags("CURRENT")), "LUNAR_CALENDAR", setOf("CURRENT"), InlineSubTab.LUNAR_CALENDAR, TODAY)

    // Orders

    /** Before: the menu in this order with two lines, and the 7 days under the current weather whatever their place in it. */
    @Test
    fun anOrderWithSeparators_isKept() = check(
        Saved(order = "SOLUNAR,SEPARATOR,CURRENT,LUNAR_CALENDAR,SEVEN_DAY,SEPARATOR,SEPARATOR,HOURLY,DARK_SKY,NIGHT_VISIBILITY,NATURAL_LIGHT"),
        "CURRENT", emptySet(), null,
        listOf(
            InlineSubTab.SOLUNAR, InlineSubTab.LUNAR_CALENDAR, InlineSubTab.SEVEN_DAY, InlineSubTab.HOURLY,
            InlineSubTab.DARK_SKY, InlineSubTab.NIGHT_VISIBILITY, InlineSubTab.NATURAL_LIGHT
        )
    )

    /** Before: the pages that the order lacks stood at the end of the menu. */
    @Test
    fun anOrderThatLacksPages_getsThemAtItsEnd() = check(
        Saved(order = "CURRENT,HOURLY,SEPARATOR,SOLUNAR,NATURAL_LIGHT,DARK_SKY"), "CURRENT", emptySet(), null,
        listOf(
            InlineSubTab.HOURLY, InlineSubTab.SOLUNAR, InlineSubTab.NATURAL_LIGHT, InlineSubTab.DARK_SKY,
            InlineSubTab.SEVEN_DAY, InlineSubTab.NIGHT_VISIBILITY, InlineSubTab.LUNAR_CALENDAR
        )
    )

    /**
     * All menu settings at once, as 0.9.0 wrote them (its `saveMenuOrder`, `saveMenuEnabledFlags`, `saveDefaultLaunchSubTab` and
     * `saveSevenDayAsMenuItem`, commit f0f26e7). Before: Dark Sky.
     */
    @Test
    fun theSettingsOfVersion090() = check(
        Saved(
            asMenuItem = false,
            default = "DARK_SKY",
            flags = "CURRENT:true,HOURLY:true,SEVEN_DAY:false,NATURAL_LIGHT:true,DARK_SKY:true,NIGHT_VISIBILITY:false,SOLUNAR:true,LUNAR_CALENDAR:true",
            order = "CURRENT,DARK_SKY,NIGHT_VISIBILITY,SEPARATOR,HOURLY,SEVEN_DAY,NATURAL_LIGHT,LUNAR_CALENDAR,SEPARATOR,SOLUNAR"
        ),
        "DARK_SKY", setOf("NIGHT_VISIBILITY"), InlineSubTab.DARK_SKY,
        listOf(
            InlineSubTab.DARK_SKY, InlineSubTab.HOURLY, InlineSubTab.SEVEN_DAY, InlineSubTab.NATURAL_LIGHT,
            InlineSubTab.LUNAR_CALENDAR, InlineSubTab.SOLUNAR
        )
    )

    // From version 34 (0.11.0), whose own update wrote the 7 days for people who had chosen nothing. The old placement of
    // the 7-day list is still in the file and counts no more.

    private fun checkFrom34(before: Saved, default: String?, hidden: Set<String>, open: InlineSubTab?, rows: List<InlineSubTab> = TODAY) =
        check(before, default, hidden, open, rows, versions = listOf(34))

    /** Before: the 7 days, as in every new installation of 34. */
    @Test
    fun from34_nothingSaved_allIsClosed() = checkFrom34(Saved(), null, emptySet(), null)

    @Test
    fun from34_allClosed_staysSo() = checkFrom34(Saved(asMenuItem = false, default = "CURRENT", flags = flags()), "CURRENT", emptySet(), null)

    @Test
    fun from34_theSevenDays_areReset() {
        checkFrom34(Saved(default = "SEVEN_DAY"), "CURRENT", emptySet(), null)
        screen.controller.pause().stop().destroy()
        checkFrom34(Saved(asMenuItem = true, default = "SEVEN_DAY", flags = flags()), "CURRENT", emptySet(), null)
    }

    @Test
    fun from34_theHours_stay() = checkFrom34(Saved(asMenuItem = false, default = "HOURLY", flags = flags()), "HOURLY", emptySet(), InlineSubTab.HOURLY)

    /** In 34 "hidden" is what the user chose, also for the 7 days that once stood under the current weather. */
    @Test
    fun from34_hiddenSections_stayHidden() {
        val hidden = setOf("SEVEN_DAY", "SOLUNAR")
        val rows = TODAY - InlineSubTab.SEVEN_DAY - InlineSubTab.SOLUNAR
        checkFrom34(Saved(asMenuItem = false, default = "HOURLY", flags = flags("SEVEN_DAY", "SOLUNAR")), "HOURLY", hidden, InlineSubTab.HOURLY, rows)
        screen.controller.pause().stop().destroy()
        checkFrom34(Saved(asMenuItem = false, default = "SEVEN_DAY", flags = flags("SEVEN_DAY", "SOLUNAR")), "CURRENT", hidden, null, rows)
    }

    // From version 35 on

    @Test
    fun from35_everyChoiceStays() {
        val choices = mapOf(null to null, "CURRENT" to null, "SEVEN_DAY" to InlineSubTab.SEVEN_DAY, "HOURLY" to InlineSubTab.HOURLY)
        for ((default, open) in choices) {
            check(Saved(asMenuItem = false, default = default, flags = flags("SOLUNAR")), default, setOf("SOLUNAR"), open, TODAY - InlineSubTab.SOLUNAR, listOf(35))
            screen.controller.pause().stop().destroy()
        }
        check(Saved(asMenuItem = false, default = "SEVEN_DAY", flags = flags("SEVEN_DAY")), "SEVEN_DAY", setOf("SEVEN_DAY"), null, TODAY - InlineSubTab.SEVEN_DAY, listOf(35))
    }

    // When

    @Test
    fun aNewInstallationOpensNothing() {
        write(Saved(), version = null)
        assertFalse(update())
        assertEquals(emptySet<String>(), hidden())
        write(Saved(), version = null)
        screen.open()
        assertEquals(emptyList<InlineSubTab>(), screen.openPages())
        assertEquals(TODAY, screen.shownRows())
    }

    @Test
    fun anUpdateToAVersionBefore35LeavesTheMenuAlone() {
        write(Saved(asMenuItem = false, default = "CURRENT", flags = flags("SEVEN_DAY")), version = 31)
        val before = menuSettings()
        assertFalse(update(to = 33))
        assertEquals(before, menuSettings())
        assertTrue(update(to = 35))
        assertEquals("CURRENT" to emptySet<String>(), file.getString(DEFAULT, null) to hidden())
    }

    /** An update that skips version 35 does the same. */
    @Test
    fun anUpdateTo36MovesTheMenuToo() {
        write(Saved(flags = flags("SEVEN_DAY")), version = 33)
        assertTrue(update(to = 36))
        assertEquals("CURRENT" to emptySet<String>(), file.getString(DEFAULT, null) to hidden())
        write(Saved(default = "SEVEN_DAY", flags = flags("SEVEN_DAY")), version = 34)
        assertTrue(update(to = 36))
        assertEquals("CURRENT" to setOf("SEVEN_DAY"), file.getString(DEFAULT, null) to hidden())
    }

    /** The old placement stays in the file, so only the version keeps the choices of the new page from being undone. */
    @Test
    fun whatIsChosenAfterTheUpdateStays() {
        for (from in listOf(33, 34)) for ((default, hidden) in listOf("CURRENT" to "SEVEN_DAY", "SEVEN_DAY" to "SOLUNAR", "SEVEN_DAY" to "SEVEN_DAY")) {
            write(Saved(asMenuItem = false, default = "SEVEN_DAY", flags = flags("SEVEN_DAY")), version = from)
            update()
            file.edit().putString(DEFAULT, default).putString(FLAGS, flags(hidden)).commit()
            for (version in listOf(35, 36, 40)) {
                assertFalse(update(to = version))
                assertEquals("From $from, at version $version", default to setOf(hidden), file.getString(DEFAULT, null) to hidden())
            }
        }
    }

    // The screen that Android restores after the update instead of starting a new one

    /** What is open when Android restores the screen of [version] with [before] and [openPage]. The next restored start is an ordinary one. */
    private fun openAfterRestoring(before: Saved, version: Int, openPage: InlineSubTab?): List<InlineSubTab> {
        val state = Bundle()
        screen.controller.pause().stop().saveInstanceState(state).destroy()
        write(before, version)
        openPage?.let { file.edit().putInt(OPEN_PAGE, it.ordinal).commit() }
        screen.open(state)
        val open = screen.openPages()

        if (InlineSubTab.LUNAR_CALENDAR !in open) screen.tap(InlineSubTab.LUNAR_CALENDAR)
        screen.turnThePhone()
        assertEquals("The next one", listOf(InlineSubTab.LUNAR_CALENDAR), screen.openPages())
        return open
    }

    /**
     * The first start of version 35 opens [open], also when Android restores the screen, whose [version] had [before] and
     * any page open: 33 did not save the one of a fresh start, so none, that one or one of long ago is in the file.
     */
    private fun checkRestored(before: Saved, open: InlineSubTab?, version: Int = 33) {
        screen.open()
        for (openPage in listOf(null, InlineSubTab.CURRENT, InlineSubTab.SEVEN_DAY, InlineSubTab.DARK_SKY)) {
            assertEquals("$openPage was open", listOfNotNull(open), openAfterRestoring(before, version, openPage))
        }
    }

    @Test
    fun aRestoredScreenWithoutADefaultOpensNothing() {
        checkRestored(Saved(), null)
        checkRestored(Saved(default = "CURRENT", flags = flags("SEVEN_DAY")), null)
    }

    /** Also the 7 days that are open on it are closed. */
    @Test
    fun aRestoredScreenOf34WithTheSevenDaysResetOpensNothing() = checkRestored(Saved(asMenuItem = false, default = "SEVEN_DAY"), null, version = 34)

    /** Without a choice, or with a name that no page has, 34 opened the 7 days by itself. */
    @Test
    fun aRestoredScreenOf34WithoutAChoiceOpensNothing() {
        checkRestored(Saved(), null, version = 34)
        checkRestored(Saved(default = "TIDES"), null, version = 34)
    }

    /** Where the user had chosen, it is a restored screen like any other: what was open stays open. */
    @Test
    fun aRestoredScreenOf34WithAnotherChoiceAndOneOf35KeepTheirPage() {
        screen.open()
        val cases = listOf("CURRENT", "HOURLY").map { 34 to it } + listOf(null, "CURRENT", "HOURLY", "SEVEN_DAY").map { 35 to it }
        for ((version, default) in cases) for (openPage in listOf(InlineSubTab.CURRENT, InlineSubTab.SEVEN_DAY, InlineSubTab.DARK_SKY)) {
            assertEquals(
                "$version with $default, $openPage was open", listOf(openPage) - InlineSubTab.CURRENT,
                openAfterRestoring(Saved(asMenuItem = false, default = default), version, openPage)
            )
        }
    }

    @Test
    fun aRestoredScreenWithTheHoursAsDefaultOpensThem() = checkRestored(Saved(default = "HOURLY"), InlineSubTab.HOURLY)

    @Test
    fun aRestoredScreenWithTheSevenDaysAsDefaultOpensThem() = checkRestored(Saved(default = "SEVEN_DAY"), InlineSubTab.SEVEN_DAY)

    @Test
    fun aRestoredScreenWithSolunarAsDefaultOpensIt() = checkRestored(Saved(default = "SOLUNAR"), InlineSubTab.SOLUNAR)

    @Test
    fun aRestoredScreenOfWhoHadAMenuItemOpensTheirDefaultOrNone() {
        checkRestored(Saved(asMenuItem = true), null)
        checkRestored(Saved(asMenuItem = true, default = "SEVEN_DAY"), InlineSubTab.SEVEN_DAY)
    }

    private companion object {
        const val FILE = "weather_location_prefs"
        const val MENU_ITEM = "app_seven_day_as_menu_item"
        const val DEFAULT = "app_default_launch_sub_tab"
        const val FLAGS = "app_menu_enabled_json"
        const val ORDER = "app_menu_order_json"
        const val OPEN_PAGE = "app_inline_sub_tab_index"
        const val VERSION = "app_last_run_version_code"

        /** Version 1.0.0, to which the settings are updated here. */
        const val NEW = 35

        /** The rows in the order of today. */
        val TODAY = listOf(
            InlineSubTab.HOURLY, InlineSubTab.SEVEN_DAY, InlineSubTab.NATURAL_LIGHT, InlineSubTab.LUNAR_CALENDAR,
            InlineSubTab.NIGHT_VISIBILITY, InlineSubTab.DARK_SKY, InlineSubTab.SOLUNAR
        )

        /** All flags, as every version writes them, with [hidden] off. */
        fun flags(vararg hidden: String): String = InlineSubTab.entries.joinToString(",") { "${it.name}:${it.name !in hidden}" }
    }
}
