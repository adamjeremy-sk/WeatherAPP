// Tests the alert log screen: its rows, the sort, filter and clear controls, and Back.
package com.weatherapp.libre.settings

import androidx.appcompat.app.AlertDialog
import android.app.Dialog
import android.content.DialogInterface
import android.widget.TextView
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.widget.LinearLayout
import com.weatherapp.libre.R
import com.weatherapp.libre.allTexts
import com.weatherapp.libre.alerts.AlertLogEntry
import com.weatherapp.libre.alerts.AlertLogRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowPopupMenu
import org.robolectric.shadows.ShadowToast
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertLogScreenTest : CacheScreensTestBase() {

    private lateinit var zone: TimeZone

    @Before
    fun useUtc() {
        zone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    /** Three entries: 2026-01-01, 02 and 03 at 12:00 UTC. The second one is a test alert. */
    private fun seed() = runBlocking {
        val day = 86_400_000L
        val first = 1_767_268_800_000L
        AlertLogRepository.saveEntry(activity, AlertLogEntry(1, first, "Alma", "Frost", "Moderate", false))
        AlertLogRepository.saveEntry(activity, AlertLogEntry(2, first + day, "Brest", "Wind", "Extreme", true))
        AlertLogRepository.saveEntry(activity, AlertLogEntry(3, first + 2 * day, "Caen", "Rain", "Minor", false))
    }

    private fun openLog() = open { showAlertLogScreen() }

    private fun Dialog.entries(): LinearLayout = findViewById(R.id.layoutAlertLogEntries)

    private fun Dialog.rows(): List<List<String>> = entries().let { list -> (0 until list.childCount).map { list.getChildAt(it).allTexts() } }

    private fun Dialog.places(): List<String> = rows().map { it.first() }

    private fun pick(dialog: Dialog, button: String, item: String) {
        dialog.click(button)
        val menu = ShadowPopupMenu.getLatestPopupMenu().menu
        val id = (0 until menu.size()).map { menu.getItem(it) }.single { it.title.toString() == item }.itemId
        assertTrue(menu.performIdentifierAction(id, 0))
        idle()
    }

    @Test
    @Config(qualifiers = "fr")
    fun aWarningWithoutANameHasTheAppsWordsForIt() {
        runBlocking { AlertLogRepository.saveEntry(activity, AlertLogEntry(1, 1_767_268_800_000L, "Alma", "Weather Alert", "Moderate", false)) }

        assertEquals(listOf("Alma", "Alerte météo", "Modérée"), openLog().rows().single().let { listOf(it[0], it[1], it.last()) })
    }

    @Test
    fun opensWithTheNewestEntryFirst() {
        seed()

        val dialog = openLog()

        assertEquals(
            listOf(
                listOf("Caen", "Rain", "Sat, Jan 3 • 12:00 PM", "Minor"),
                listOf("Brest", "TEST", "Wind", "Fri, Jan 2 • 12:00 PM", "Extreme"),
                listOf("Alma", "Frost", "Thu, Jan 1 • 12:00 PM", "Moderate")
            ),
            dialog.rows()
        )
        for (text in listOf("Alert Log", "Newest First", "Show All", "Clear Log")) assertTrue(text in dialog.texts())
        val root = dialog.findViewById<ViewGroup>(R.id.layoutAlertLogRoot)
        assertEquals(palette().backgroundLight, (root.background as ColorDrawable).color)
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun theSortMenuOrdersTheRowsAndNamesTheButton() {
        seed()
        val dialog = openLog()

        pick(dialog, "Newest First", "Oldest First")
        assertEquals(listOf("Alma", "Brest", "Caen"), dialog.places())
        pick(dialog, "Oldest First", "By Severity")
        assertEquals(listOf("Brest", "Alma", "Caen"), dialog.places())
        pick(dialog, "By Severity", "Newest First")
        assertEquals(listOf("Caen", "Brest", "Alma"), dialog.places())
        assertTrue("Newest First" in dialog.texts())
    }

    @Test
    fun theFilterMenuHidesAndShowsTheTests() {
        seed()
        val dialog = openLog()

        pick(dialog, "Show All", "Hide Tests")
        assertEquals(listOf("Caen", "Alma"), dialog.places())
        pick(dialog, "Hide Tests", "Show All")
        assertEquals(listOf("Caen", "Brest", "Alma"), dialog.places())
        assertTrue("Show All" in dialog.texts())
    }

    private fun askToClear(dialog: Dialog, answer: Int, button: String = "Clear Log"): String {
        dialog.click(button)
        val question = latest() as AlertDialog
        val message = question.findViewById<TextView>(android.R.id.message)!!.text.toString()
        question.getButton(answer).performClick()
        idle()
        return message
    }

    @Test
    fun clearAsksFirstAndThenEmptiesTheLog() {
        seed()
        val dialog = openLog()

        assertEquals("Clear all alert log entries?", askToClear(dialog, DialogInterface.BUTTON_POSITIVE))

        assertEquals(emptyList<AlertLogEntry>(), AlertLogRepository.getAllEntries(activity))
        assertEquals(emptyList<List<String>>(), dialog.rows())
        assertEquals("Alert log cleared", ShadowToast.getTextOfLatestToast())
        assertTrue(dialog.isShowing)
    }

    @Test
    fun cancellingTheQuestionKeepsTheLog() {
        seed()
        val dialog = openLog()

        askToClear(dialog, DialogInterface.BUTTON_NEGATIVE)

        assertEquals(3, AlertLogRepository.getAllEntries(activity).size)
        assertEquals(3, dialog.rows().size)
    }

    @Test
    fun theBackButtonAndTheBackKeyCloseTheScreen() {
        for (close in listOf<Dialog.() -> Unit>({ clickBackButton() }, { pressBackKey() })) {
            val dialog = openLog()
            dialog.close()
            assertFalse(dialog.isShowing)
            assertEquals(0, manager.getMenuStackDepth())
        }
    }

    @Test
    fun aClosingActivityOpensNothing() {
        activity.finish()

        manager.showAlertLogScreen()
        idle()

        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        seed()
        val dialog = openLog()

        for (text in listOf("Journal des alertes", "Plus récentes d'abord", "Tout afficher", "Effacer le journal", "TEST")) {
            assertTrue("$text in ${dialog.texts()}", text in dialog.texts())
        }
        pick(dialog, "Plus récentes d'abord", "Plus anciennes d'abord")
        pick(dialog, "Plus anciennes d'abord", "Par gravité")
        pick(dialog, "Tout afficher", "Masquer les tests")
        assertEquals(listOf("Alma", "Caen"), dialog.places())
        assertEquals("Effacer toutes les entrées du journal des alertes\u00a0?", askToClear(dialog, DialogInterface.BUTTON_POSITIVE, "Effacer le journal"))
        assertEquals("Journal des alertes effacé", ShadowToast.getTextOfLatestToast())
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theRowsHaveFrenchDatesAndSeverities() {
        seed()
        // The words that the app stores today; the seeded entries have those of the alert messages.
        runBlocking {
            for ((index, stored) in listOf("UNKNOWN", "INFO", "YELLOW", "ORANGE", "RED").withIndex()) {
                AlertLogRepository.saveEntry(activity, AlertLogEntry(10L + index, 1_000L * (index + 1), "Dax", "Orage", stored, false))
            }
        }

        val rows = openLog().rows()

        assertEquals(listOf("Caen", "Rain", "sam. 3 janv. • 12:00", "Mineure"), rows.first())
        assertEquals(
            listOf("Mineure", "Extrême", "Modérée", "Rouge", "Orange", "Jaune", "Information", "Inconnue"),
            rows.map { it.last() }
        )
    }

    @Test
    fun bySeverityRanksEveryStoredWordAndPutsTheNewestFirstInARank() {
        // Saved oldest first, two words a rank, so that a rank kept in the stored order would show the older one first.
        val stored = listOf("odd", "UNKNOWN", "info", "minor", "YELLOW", "Moderate", "ORANGE", "Severe", "RED", "Extreme")
        runBlocking {
            for ((index, word) in stored.withIndex()) {
                AlertLogRepository.saveEntry(activity, AlertLogEntry(20L + index, 1_000L * (index + 1), word, "Wind", word, false))
            }
        }
        val dialog = openLog()

        pick(dialog, "Newest First", "By Severity")

        assertEquals(
            listOf("Extreme", "RED", "Severe", "ORANGE", "Moderate", "YELLOW", "minor", "info", "UNKNOWN", "odd"),
            dialog.places()
        )
    }
}
