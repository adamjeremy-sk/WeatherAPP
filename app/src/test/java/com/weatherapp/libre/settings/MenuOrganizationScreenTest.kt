// Tests Organize Menu on the real main screen: the rows, the start section, what is hidden, dragging, a screen reader, the reset and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.CompoundButton
import android.widget.TextView
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.R
import androidx.core.view.doOnDetach
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.MenuOrganizationAdapter
import com.weatherapp.libre.MenuPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MenuOrganizationScreenTest : MainScreenSettingsTestBase() {

    private fun openScreen() = open { showMenuOrganizationScreen() }

    /** For who chose the 7 days as the start section before. */
    private fun openScreenWithTheSevenDaysChosen(): Dialog {
        preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.SEVEN_DAY)
        return openScreen()
    }

    private fun Dialog.list(): RecyclerView = findViewById(R.id.rvMenuOrgItems)

    private fun Dialog.items(): List<String> = (list().adapter as MenuOrganizationAdapter).getItemList().toList()

    private fun Dialog.row(key: String): View = list().findViewHolderForAdapterPosition(items().indexOf(key))!!.itemView

    /** The part of the row that takes the taps. */
    private fun Dialog.card(key: String): View = row(key).findViewById(R.id.cardOrgRow)

    private fun Dialog.isOn(key: String): Boolean = row(key).findViewById<CompoundButton>(R.id.switchOrgItemEnabled).isChecked

    /** The rows with the mark of the start section. */
    private fun Dialog.marked(): List<String> =
        items().filter { it != "SEPARATOR" && row(it).findViewById<View>(R.id.tvDefaultBadge).visibility == View.VISIBLE }

    private fun Dialog.tap(key: String) {
        card(key).performClick()
        idle()
    }

    private fun Dialog.longPress(key: String) {
        card(key).performLongClick()
        idle()
    }

    private fun Dialog.separators() = textOf(R.id.tvSeparatorCount) to preferences.menu.getMenuOrder().count { it == "SEPARATOR" }

    private fun current() = main.astronomyManager.activeInlineSubTab

    private fun show(subTab: InlineSubTab) {
        main.astronomyManager.switchInlineSubTab(subTab, main.weatherDisplayManager.currentLocation, null)
        idle()
    }

    private fun isOnThePage(section: InlineSubTab) = main.mainSections.isShown(section)

    private fun atTheStart() = main.mainSections.startSection()

    @Test
    fun opensWithItsRowsAndColours() {
        val dialog = openScreen()

        assertEquals("2" to 2, dialog.separators())
        assertEquals("The current weather is no section", preferences.menu.getMenuOrder() - "CURRENT", dialog.items())
        assertEquals(dialog.items().size, dialog.list().childCount)
        assertShows(dialog, "Menu Organization", "Reset to Default", "Separator")
        assertHeaderColours(dialog)
        for (id in listOf(R.id.tvNumSeparatorsTitle, R.id.tvSeparatorCount)) assertEquals(palette().textPrimary, dialog.colorOf(id))
        assertEquals(palette().textSecondary, dialog.colorOf(R.id.tvHeaderDesc))
        assertTrue("Nothing is hidden", dialog.items().all { it == "SEPARATOR" || dialog.isOn(it) })
    }

    @Test
    fun thePlacementOfTheSevenDaysIsGone() {
        assertFalse("7-Day Forecast Placement" in openScreen().texts())
    }

    @Test
    fun theStepperAddsAndRemovesSeparatorsUpToSix() {
        val dialog = openScreen()
        val before = dialog.items()
        dialog.press(R.id.btnMinusSeparators)
        assertEquals("The last one goes", before.filterIndexed { place, _ -> place != before.lastIndexOf("SEPARATOR") }, dialog.items())
        dialog.press(R.id.btnPlusSeparators)

        repeat(7) { dialog.press(R.id.btnPlusSeparators) }
        assertEquals("6" to 6, dialog.separators())
        assertEquals(preferences.menu.getMenuOrder() - "CURRENT", dialog.items())

        repeat(7) { dialog.press(R.id.btnMinusSeparators) }
        assertEquals("0" to 0, dialog.separators())
        assertEquals(preferences.menu.getMenuOrder() - "CURRENT", dialog.items())
    }

    // What is hidden

    @Test
    fun turningOffTheOpenSectionSavesAndClosesIt() {
        show(InlineSubTab.SOLUNAR)
        val dialog = openScreen()

        dialog.tap("SOLUNAR")

        assertEquals(false, preferences.menu.getMenuEnabledFlags()[InlineSubTab.SOLUNAR])
        assertEquals(InlineSubTab.CURRENT, current())
        assertFalse(isOnThePage(InlineSubTab.SOLUNAR))

        dialog.tap("SOLUNAR")
        assertEquals(true, preferences.menu.getMenuEnabledFlags()[InlineSubTab.SOLUNAR])
        assertTrue(isOnThePage(InlineSubTab.SOLUNAR))
    }

    /** The start section may be hidden: then nothing is open at the start. It is still the choice when it comes back. */
    @Test
    fun theStartSectionCanBeHiddenAndShownAgain() {
        val dialog = openScreen()
        dialog.longPress("DARK_SKY")
        assertEquals(InlineSubTab.DARK_SKY, atTheStart())

        dialog.row("DARK_SKY").findViewById<View>(R.id.switchOrgItemEnabled).performClick()
        idle()
        assertFalse(isOnThePage(InlineSubTab.DARK_SKY))
        assertEquals(InlineSubTab.CURRENT, atTheStart())
        assertEquals(listOf("DARK_SKY"), dialog.marked())

        dialog.tap("DARK_SKY")
        assertEquals(InlineSubTab.DARK_SKY, atTheStart())
    }

    // The section that is open at the start

    @Test
    fun withoutAChoiceNoneIsMarkedAndAllIsClosed() {
        assertEquals(emptyList<String>(), openScreen().marked())
        assertEquals(InlineSubTab.CURRENT, atTheStart())
    }

    @Test
    fun aLongPressChoosesTheStartSectionAndShowsIt() {
        val dialog = openScreen()
        dialog.tap("DARK_SKY")
        assertFalse(isOnThePage(InlineSubTab.DARK_SKY))

        dialog.longPress("DARK_SKY")

        assertEquals(InlineSubTab.DARK_SKY, preferences.menu.getDefaultLaunchSubTab())
        assertEquals(InlineSubTab.DARK_SKY, atTheStart())
        assertEquals(listOf("DARK_SKY"), dialog.marked())
        assertTrue(dialog.isOn("DARK_SKY") && isOnThePage(InlineSubTab.DARK_SKY))
        assertTrue(ShadowToast.showedToast("Open when the app starts: True Dark Sky"))
    }

    @Test
    fun aLongPressOnTheStartSectionTakesTheChoiceAway() {
        val dialog = openScreenWithTheSevenDaysChosen()
        assertEquals(listOf("SEVEN_DAY"), dialog.marked())

        dialog.longPress("SEVEN_DAY")

        assertEquals(InlineSubTab.CURRENT, preferences.menu.getDefaultLaunchSubTab())
        assertEquals(InlineSubTab.CURRENT, atTheStart())
        assertEquals(emptyList<String>(), dialog.marked())
        assertTrue("It is still on the page", isOnThePage(InlineSubTab.SEVEN_DAY))
        assertTrue(ShadowToast.showedToast("All sections are closed when the app starts"))

        assertEquals("Also when the screen opens again", emptyList<String>(), openScreen().marked())
        dialog.longPress("SEVEN_DAY")
        assertEquals(InlineSubTab.SEVEN_DAY, atTheStart())
    }

    @Test
    fun aHiddenStartSectionStaysHiddenWhenTheChoiceIsTakenAway() {
        val dialog = openScreenWithTheSevenDaysChosen()
        dialog.tap("SEVEN_DAY")
        dialog.longPress("SEVEN_DAY")
        assertEquals(InlineSubTab.CURRENT, preferences.menu.getDefaultLaunchSubTab())
        assertFalse(dialog.isOn("SEVEN_DAY") || isOnThePage(InlineSubTab.SEVEN_DAY))
    }

    // The order

    @Test
    fun movingARowSavesTheOrder() {
        val dialog = openScreen()
        val before = dialog.items()

        (dialog.list().adapter as MenuOrganizationAdapter).moveItem(0, 1)

        val moved = listOf(before[1], before[0]) + before.drop(2)
        assertEquals(moved, dialog.items())
        assertEquals("The current weather keeps its place in the file", listOf("CURRENT") + moved, preferences.menu.getMenuOrder())
    }

    /** A name of another version, or one that comes twice, is no row. */
    @Test
    fun onlySectionsAndSeparatorsAreRows() {
        preferences.menu.saveMenuOrder(listOf("SOLUNAR", "TIDES", "SEPARATOR", "SOLUNAR") + (MenuPreferences.DEFAULT_MENU_ORDER - "SOLUNAR"))
        val items = openScreen().items()
        assertEquals(listOf("SOLUNAR", "SEPARATOR", "HOURLY", "SEVEN_DAY"), items.take(4))
        assertEquals(1, items.count { it == "SOLUNAR" })
        assertFalse("TIDES" in items || "CURRENT" in items)
    }

    /** A finger on [view], held for a second if [isLong], then moved down by [distance] and lifted. */
    private fun Dialog.touch(view: View, isLong: Boolean, distance: Int) {
        val corner = IntArray(2).also(view::getLocationInWindow)
        val x = corner[0] + view.width / 2f
        val y = corner[1] + view.height / 2f
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, at: Float) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, at, 0)
            root().dispatchTouchEvent(event)
            event.recycle()
            shadowOf(main.mainLooper).idleFor(Duration.ofMillis(20))
        }
        send(MotionEvent.ACTION_DOWN, y)
        if (isLong) shadowOf(main.mainLooper).idleFor(Duration.ofSeconds(1))
        if (distance > 0) for (step in 1..10) send(MotionEvent.ACTION_MOVE, y + distance * step / 10f)
        send(MotionEvent.ACTION_UP, y + distance)
        idle()
    }

    /** Sorting is no choice: a drag of the start section must not take its mark away. */
    private fun checkDragging(isLong: Boolean) {
        val dialog = openScreenWithTheSevenDaysChosen()
        assertEquals(listOf("HOURLY", "SEVEN_DAY", "SEPARATOR"), dialog.items().take(3))
        val row = dialog.row("SEVEN_DAY")
        assertTrue("The row was laid out", row.height > 0)
        dialog.touch(row.findViewById(R.id.ivDragHandle), isLong, distance = row.height * 5 / 4)
        assertEquals(listOf("HOURLY", "SEPARATOR", "SEVEN_DAY"), dialog.items().take(3))
        assertEquals(listOf("CURRENT") + dialog.items(), preferences.menu.getMenuOrder())
        assertEquals(InlineSubTab.SEVEN_DAY, atTheStart())
        assertEquals(listOf("SEVEN_DAY"), dialog.marked())
    }

    @Test
    fun draggingTheHandleMovesTheRowAndKeepsTheStartSection() = checkDragging(isLong = false)

    @Test
    fun aSlowDragKeepsTheStartSectionToo() = checkDragging(isLong = true)

    /** Also when the finger moves on: only the handle drags. */
    @Test
    fun aFingerHeldOnARowChoosesItAndMovesNothing() {
        val dialog = openScreen()
        val before = dialog.items()
        val row = dialog.row("HOURLY")
        for ((distance, start) in listOf(0 to InlineSubTab.HOURLY, row.height * 5 / 4 to InlineSubTab.CURRENT)) {
            dialog.touch(dialog.row("HOURLY").findViewById(R.id.tvOrgItemName), isLong = true, distance = distance)
            assertEquals(start, atTheStart())
            assertEquals(before, dialog.items())
        }
    }

    // A screen reader

    private fun Dialog.node(key: String): AccessibilityNodeInfo = card(key).createAccessibilityNodeInfo()

    /** Name, state, and what a double tap and a long press do, as a screen reader gets them. */
    private fun Dialog.spoken(key: String): List<String?> = node(key).let { node ->
        fun label(action: Int) = node.actionList.single { it.id == action }.label?.toString()
        listOf(
            node.contentDescription?.toString(), node.stateDescription?.toString(),
            label(AccessibilityNodeInfo.ACTION_CLICK), label(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        )
    }

    @Test
    fun aScreenReaderSaysTheStartSectionWhatIsHiddenAndWhatALongPressDoes() {
        val dialog = openScreenWithTheSevenDaysChosen()
        assertEquals(listOf("7-Day Forecast, start section", "shown", "hide it", "start with all sections closed"), dialog.spoken("SEVEN_DAY"))
        assertEquals(listOf("Solunar Activity", "shown", "hide it", "open it when the app starts"), dialog.spoken("SOLUNAR"))

        dialog.tap("SOLUNAR")
        assertEquals(listOf("Solunar Activity", "hidden", "show it", "open it when the app starts"), dialog.spoken("SOLUNAR"))
        dialog.longPress("SOLUNAR")
        assertEquals(listOf("Solunar Activity, start section", "shown", "hide it", "start with all sections closed"), dialog.spoken("SOLUNAR"))
        assertEquals("7-Day Forecast", dialog.spoken("SEVEN_DAY").first())

        val switch = dialog.row("SOLUNAR").findViewById<View>(R.id.switchOrgItemEnabled)
        assertEquals("The row is one button", View.IMPORTANT_FOR_ACCESSIBILITY_NO, switch.importantForAccessibility)
        val separator = dialog.node("SEPARATOR")
        assertFalse("It has nothing to turn on or to choose", separator.isClickable || separator.isLongClickable)
        assertTrue("It is reached as one row", dialog.card("SEPARATOR").isScreenReaderFocusable)
        assertEquals("Separator", separator.contentDescription.toString())
    }

    /** The moves that a screen reader offers for the row at [place]. */
    private fun Dialog.moves(place: Int, up: String = "Move up", down: String = "Move down"): List<String> =
        cardAt(place).createAccessibilityNodeInfo().actionList.mapNotNull { it.label?.toString() }.filter { it in listOf(up, down) }

    private fun Dialog.cardAt(place: Int): View = list().findViewHolderForAdapterPosition(place)!!.itemView.findViewById(R.id.cardOrgRow)

    /** Moves the row at [place] as a screen reader does, and gives back what is said then. */
    private fun Dialog.move(place: Int, label: String): String {
        val accessibility = shadowOf(main.getSystemService(AccessibilityManager::class.java))
        val before = accessibility.sentAccessibilityEvents.size
        val card = cardAt(place)
        val action = card.createAccessibilityNodeInfo().actionList.single { it.label?.toString() == label }
        assertTrue(card.performAccessibilityAction(action.id, null))
        idle()
        return accessibility.sentAccessibilityEvents.drop(before).filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }.joinToString { it.text.joinToString() }
    }

    private fun withAScreenReader() = shadowOf(main.getSystemService(AccessibilityManager::class.java)).run {
        setEnabled(true)
        setTouchExplorationEnabled(true)
    }

    /** A screen reader cannot drag the handle. */
    @Test
    fun aScreenReaderMovesRowsAndSeparators() {
        withAScreenReader()
        val dialog = openScreenWithTheSevenDaysChosen()
        val last = dialog.items().lastIndex
        assertEquals(listOf("HOURLY", "SEVEN_DAY", "SEPARATOR", "NATURAL_LIGHT"), dialog.items().take(4))
        for (place in 0..last) {
            assertEquals("Row $place", listOfNotNull("Move up".takeIf { place > 0 }, "Move down".takeIf { place < last }), dialog.moves(place))
        }

        val row = dialog.cardAt(1)
        var timesGone = 0
        row.doOnDetach { timesGone++ }
        assertEquals("7-Day Forecast, now number 1 of 9", dialog.move(1, "Move up"))
        assertEquals(listOf("SEVEN_DAY", "HOURLY", "SEPARATOR", "NATURAL_LIGHT"), dialog.items().take(4))
        assertEquals(listOf("CURRENT") + dialog.items(), preferences.menu.getMenuOrder())
        val page = main.findViewById<android.view.ViewGroup>(R.id.layoutSections)
        assertEquals("The main page follows", main.getString(R.string.title_seven_day_forecast), page.getChildAt(0).findViewById<TextView>(R.id.tvSectionName).text)
        // The focus of a screen reader is on a view: it stays while the view does. (Here every layout takes it away, because
        // Robolectric's windows count as invisible, so it cannot be asked for itself.)
        assertSame("The same row", row, dialog.cardAt(0))
        assertEquals("It has not left the window", 0, timesGone)
        assertEquals("The first has no up", listOf("Move down"), dialog.moves(0))
        assertEquals("The second has one now", listOf("Move up", "Move down"), dialog.moves(1))

        assertEquals("Separator, now number 4 of 9", dialog.move(2, "Move down"))
        assertEquals(listOf("SEVEN_DAY", "HOURLY", "NATURAL_LIGHT", "SEPARATOR"), dialog.items().take(4))

        assertEquals("Solunar Activity, now number 8 of 9", dialog.move(last, "Move up"))
        assertEquals("The new last one", listOf("Move up"), dialog.moves(last))
        assertEquals("It is no choice", InlineSubTab.SEVEN_DAY, atTheStart())
        dialog.press(R.id.btnPlusSeparators)
        assertEquals("With a row after it", listOf("Move up", "Move down"), dialog.moves(last))
    }

    @Test
    @Config(qualifiers = "+fr")
    fun aScreenReaderMovesRowsInFrench() {
        withAScreenReader()
        val dialog = openScreen()
        assertEquals("Prévisions sur 7 jours, maintenant en position 3 sur 9", dialog.move(1, "Déplacer vers le bas"))
        assertEquals("Séparateur, maintenant en position 1 sur 9", dialog.run { move(1, "Déplacer vers le haut") })
        assertEquals(listOf("SEPARATOR", "HOURLY", "SEVEN_DAY"), dialog.items().take(3))
    }

    /** What a screen reader does with the two actions, not a finger. */
    @Test
    fun theActionsOfAScreenReaderWork() {
        val dialog = openScreen()
        dialog.card("HOURLY").performAccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, null)
        idle()
        assertEquals(InlineSubTab.HOURLY, atTheStart())
        dialog.card("HOURLY").performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null)
        idle()
        assertFalse(isOnThePage(InlineSubTab.HOURLY))
    }

    @Test
    @Config(qualifiers = "+fr")
    fun aScreenReaderSpeaksFrench() {
        val dialog = openScreenWithTheSevenDaysChosen()
        assertEquals(
            listOf("Prévisions sur 7 jours, section de départ", "section affichée", "masquer la section", "garder toutes les sections fermées au démarrage"),
            dialog.spoken("SEVEN_DAY")
        )
        dialog.tap("SOLUNAR")
        assertEquals(
            listOf("Activité solunaire", "section masquée", "afficher la section", "ouvrir la section au démarrage"),
            dialog.spoken("SOLUNAR")
        )
    }

    // Reset and closing

    @Test
    fun resetSavesTheDefaultsAndReopens() {
        preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.DARK_SKY)
        preferences.menu.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { it != InlineSubTab.SOLUNAR })
        preferences.menu.saveMenuOrder(MenuPreferences.DEFAULT_MENU_ORDER.reversed())
        show(InlineSubTab.LUNAR_CALENDAR)
        val dialog = openScreen()

        dialog.press(R.id.btnResetDefaults)

        assertEquals(MenuPreferences.DEFAULT_MENU_ORDER, preferences.menu.getMenuOrder())
        assertEquals(InlineSubTab.entries.associateWith { true }, preferences.menu.getMenuEnabledFlags())
        assertEquals(InlineSubTab.CURRENT, preferences.menu.getDefaultLaunchSubTab())
        assertEquals("What is open stays open", InlineSubTab.LUNAR_CALENDAR, current())
        assertTrue((InlineSubTab.entries - InlineSubTab.CURRENT).all(::isOnThePage))
        assertTrue(ShadowToast.showedToast("Reset to default settings"))
        assertFalse(dialog.isShowing)
        assertNotSame(dialog, latest())
        assertTrue(latest().isShowing)
        assertEquals(emptyList<String>(), latest().marked())
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun backClosesIt() = checkClosing { manager.showMenuOrganizationScreen() }

    @Test
    fun aClosingActivityOpensNothing() = checkNothingOpensOnAClosingActivity { manager.showMenuOrganizationScreen() }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        val dialog = openScreen()

        assertShows(dialog, "Organisation du menu", "Réinitialiser par défaut", "Séparateur")
        dialog.press(R.id.btnResetDefaults)
        assertTrue(ShadowToast.showedToast("Réinitialisé aux paramètres par défaut"))

        latest().longPress("DARK_SKY")
        assertTrue(ShadowToast.showedToast("Section ouverte au démarrage\u00a0: Ciel noir véritable"))
        latest().longPress("DARK_SKY")
        assertTrue(ShadowToast.showedToast("Toutes les sections sont fermées au démarrage"))
    }
}
