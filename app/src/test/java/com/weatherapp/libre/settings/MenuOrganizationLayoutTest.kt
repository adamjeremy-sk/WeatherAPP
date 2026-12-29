// Tests how Organize Menu looks when it opens: at its top, and with every word whole, also with the largest letters.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.text.Layout
import android.view.View
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.R
import com.weatherapp.libre.withDescendants
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MenuOrganizationLayoutTest : MainScreenSettingsTestBase() {

    @After
    fun outOfTouchMode() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)

    private fun openScreen() = open { showMenuOrganizationScreen() }

    private fun dp(value: Int): Int = (value * main.resources.displayMetrics.density).toInt()

    private fun Dialog.text(id: Int): TextView = findViewById(id)

    /** The place of a view in its window: left, top, right and bottom. */
    private fun View.place(): List<Int> = IntArray(2).also(::getLocationInWindow).let { listOf(it[0], it[1], it[0] + width, it[1] + height) }

    /** A real phone is in touch mode, in which a list may take the first focus, and the page scrolls to it. */
    @Test
    fun itOpensAtItsTopInTouchMode() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        val scroll = openScreen().root().withDescendants().filterIsInstance<NestedScrollView>().single()
        assertTrue("In touch mode", scroll.isInTouchMode)
        assertTrue("It is longer than the screen", scroll.getChildAt(0).height > scroll.height)
        assertEquals(0, scroll.scrollY)
    }

    /** Every letter is on the screen, and a line ends only between two words. */
    private fun assertWhole(view: TextView) {
        val layout: Layout = view.layout
        val text = view.text.toString()
        for (line in 0 until layout.lineCount) {
            assertEquals("Shortened: $text", 0, layout.getEllipsisCount(line))
            val end = layout.getLineEnd(line)
            assertTrue("$text is broken at $end", end == text.length || text[end - 1].isWhitespace() || text[end - 1] == '-')
            assertTrue("$text is wider than its place", layout.getLineWidth(line) <= view.width - view.paddingLeft - view.paddingRight + 1)
        }
        assertTrue("$text is cut: ${view.height}", view.height - view.totalPaddingTop - view.totalPaddingBottom >= layout.height)
    }

    private fun checkAllIsWhole() {
        val dialog = openScreen()
        val title = dialog.text(R.id.tvHeaderTitle)
        val button = dialog.text(R.id.btnResetDefaults)
        assertWhole(title)
        assertWhole(button)
        assertTrue("The button is under the title", button.place()[1] >= title.place()[3])
        assertTrue("The header leaves room for the page", dialog.findViewById<View>(R.id.cardHeader).height < dp(250))

        for (section in InlineSubTab.entries - InlineSubTab.CURRENT) {
            preferences.menu.saveDefaultLaunchSubTab(section)
            val list: RecyclerView = openScreen().findViewById(R.id.rvMenuOrgItems)
            val names = list.withDescendants().filter { it.id == R.id.tvOrgItemName }.map { it as TextView }
            assertEquals(9, names.size)
            names.forEach(::assertWhole)
            val badge = list.withDescendants().single { it.id == R.id.tvDefaultBadge && it.visibility == View.VISIBLE }
            assertWhole(badge as TextView)
        }
    }

    @Test
    @Config(fontScale = 2f)
    fun allIsWholeWithTheLargestLetters() = checkAllIsWhole()

    @Test
    @Config(qualifiers = "fr-w360dp-h740dp-xhdpi", fontScale = 2f)
    fun allIsWholeWithTheLargestLettersInFrench() = checkAllIsWhole()

    /** With letters of the usual size the button and the mark stand beside the names, at the end of the line. */
    @Test
    fun withUsualLettersAllIsOnOneLine() {
        preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.SEVEN_DAY)
        val dialog = openScreen()
        val header = dialog.findViewById<View>(R.id.cardHeader)
        val title = dialog.text(R.id.tvHeaderTitle)
        val button = dialog.text(R.id.btnResetDefaults)
        assertEquals(1, title.layout.lineCount)
        assertEquals(dp(36), button.height)
        assertEquals("At the end of the header", header.place()[2] - dp(16), button.place()[2])
        assertEquals("On one line", (title.place()[1] + title.place()[3]) / 2f, (button.place()[1] + button.place()[3]) / 2f, 1f)

        val row = dialog.findViewById<RecyclerView>(R.id.rvMenuOrgItems).getChildAt(1)
        val badge = row.findViewById<View>(R.id.tvDefaultBadge)
        val name = row.findViewById<TextView>(R.id.tvOrgItemName)
        assertEquals("The 7 days", View.VISIBLE, badge.visibility)
        assertEquals("Beside the switch", row.findViewById<View>(R.id.switchOrgItemEnabled).place()[0] - dp(8), badge.place()[2])
        assertEquals("On one line", (name.place()[1] + name.place()[3]) / 2f, (badge.place()[1] + badge.place()[3]) / 2f, 1f)
    }
}
