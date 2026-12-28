// Tests that a turn of the phone lays the main page out anew without building it again, and that it then looks like one that was opened that way.
package com.weatherapp.libre

import android.app.DatePickerDialog
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = TurnOfThePhoneTest.UPRIGHT)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TurnOfThePhoneTest {

    private var screen: MainScreenHarness? = null

    @After
    fun tearDown() {
        screen?.close()
    }

    private fun open(section: InlineSubTab = InlineSubTab.CURRENT, names: List<String> = listOf("Edmonton", "Montreal", "Sydney")): MainScreenHarness {
        screen?.close()
        return MainScreenHarness().also {
            screen = it
            it.setAnimations(false)
            it.preferences.menu.saveDefaultLaunchSubTab(section)
            it.preferences.storeForecast(edmonton, edmontonZone, minutesAgo(0), 5.5)
            listOf(edmonton, montreal, sydney).zip(names).forEachIndexed { i, (place, name) -> it.preferences.saveTabLocation(i, place.copy(name = name)) }
            it.open()
            it.settle()
        }
    }

    /** Until nothing more comes from other threads: the facts of the sections, and what a page works out. */
    private fun MainScreenHarness.settle() {
        var before = emptyList<String>()
        var sameSince = 0
        await("a page that stands still") {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            val now = look()
            sameSince = if (now == before && sections().all { line(it).isNotEmpty() }) sameSince + 1 else 0
            before = now
            Thread.sleep(20)
            sameSince >= 15
        }
    }

    private fun MainScreenHarness.sections(): List<InlineSubTab> = shownRows() - InlineSubTab.CURRENT

    private fun MainScreenHarness.turnTo(qualifiers: String) {
        val before = main
        RuntimeEnvironment.setQualifiers(qualifiers)
        controller.configurationChange()
        settle()
        assertSame("Built again", before, main)
    }

    /** Where every view stands that can be seen, and how large its letters are; the values of the weather are the same everywhere. */
    private fun MainScreenHarness.look(): List<String> {
        val root = main.binding.main
        val shown = mutableListOf<String>()
        fun visit(view: View) {
            if (view.visibility != View.VISIBLE) return
            val place = Rect(0, 0, view.width, view.height).also { root.offsetDescendantRectToMyCoords(view, it) }
            val name = if (view.id > 0) view.resources.getResourceEntryName(view.id) else ""
            val letters = (view as? TextView)?.let { ", ${it.textSize}, ${it.lineCount} lines" }.orEmpty()
            shown += "${view.javaClass.simpleName} $name $place$letters"
            if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        visit(root)
        return shown
    }

    private fun assertSameAsOpenedThatWay(
        section: InlineSubTab,
        names: List<String> = listOf("Edmonton", "Montreal", "Sydney"),
        language: String = "en",
        compared: (List<String>) -> List<String> = { it }
    ) {
        RuntimeEnvironment.setQualifiers("$language-$ON_ITS_SIDE")
        val onItsSide = compared(open(section, names).look())
        RuntimeEnvironment.setQualifiers("$language-$UPRIGHT")
        val page = open(section, names)
        val upright = compared(page.look())
        assertNotEquals("Sanity", upright, onItsSide)

        page.turnTo("$language-$ON_ITS_SIDE")
        assertEquals("$section on its side", onItsSide.joinToString("\n"), compared(page.look()).joinToString("\n"))
        page.turnTo("$language-$UPRIGHT")
        assertEquals("$section upright again", upright.joinToString("\n"), compared(page.look()).joinToString("\n"))
    }

    @Test
    fun theFrontPage() = assertSameAsOpenedThatWay(InlineSubTab.CURRENT)

    @Test
    fun hourByHour() = assertSameAsOpenedThatWay(InlineSubTab.HOURLY)

    @Test
    fun sevenDays() = assertSameAsOpenedThatWay(InlineSubTab.SEVEN_DAY)

    @Test
    fun naturalLight() = assertSameAsOpenedThatWay(InlineSubTab.NATURAL_LIGHT)

    @Test
    fun theMoonCalendar() = assertSameAsOpenedThatWay(InlineSubTab.LUNAR_CALENDAR)

    @Test
    @Config(fontScale = 2f)
    fun largeLettersInFrench() = assertSameAsOpenedThatWay(InlineSubTab.SEVEN_DAY, language = "fr") { shown ->
        // A line of letters that were smaller for a while is 1 dp lower on Android, so the places differ by that
        shown.map { line -> Regex("""Rect\((-?\d+), -?\d+ - (-?\d+), -?\d+\)""").replace(line) { "from ${it.groupValues[1]} to ${it.groupValues[2]}" } }
    }

    /** They have room beside each other only on the wide side. */
    @Test
    fun longNamesOnTheTabs() = assertSameAsOpenedThatWay(InlineSubTab.CURRENT, listOf("Saint-Jean-sur-Richelieu", "Trois-Rivières-Ouest", "Garmisch-Partenkirchen"))

    @Test
    fun aRowAtTheTopStaysThere() {
        val page = open()
        page.tap(InlineSubTab.HOURLY)
        page.settle()
        fun top(): Int = Rect().also { page.main.binding.scrollMain.offsetDescendantRectToMyCoords(page.row(InlineSubTab.HOURLY), it) }.top - page.main.binding.scrollMain.scrollY
        val before = top()
        assertTrue("Sanity", page.main.binding.scrollMain.scrollY > 0)
        page.turnTo(ON_ITS_SIDE)
        assertEquals(before, top())
        page.turnTo(UPRIGHT)
        assertEquals(before, top())
    }

    /** Its layout for a phone on its side is another one, which it takes when it is opened. */
    @Test
    fun theCalendarOfADateCloses() {
        val page = open(InlineSubTab.NATURAL_LIGHT)
        page.main.findViewById<View>(R.id.layoutInlineDateClickable).performClick()
        page.idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog is DatePickerDialog && dialog.isShowing)
        page.turnTo(ON_ITS_SIDE)
        assertFalse(dialog.isShowing)
    }

    internal companion object {
        const val UPRIGHT = "w411dp-h891dp-port-xhdpi"
        const val ON_ITS_SIDE = "w891dp-h411dp-land-xhdpi"
    }
}
