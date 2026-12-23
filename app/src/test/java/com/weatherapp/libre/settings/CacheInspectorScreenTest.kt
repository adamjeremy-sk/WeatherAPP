// Tests the cached-data inspector and its detail dialog: the rows, the clear button, what it starts, and Back.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.allTexts
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.withDescendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CacheInspectorScreenTest : CacheScreensTestBase() {

    private val alertKey = GlobalAlertCache.ENTRY_PREFIX + "place"

    private fun alertPrefs() = activity.getSharedPreferences(GlobalAlertCache.PREFS_NAME, Context.MODE_PRIVATE)

    private fun seed() {
        activity.cacheDir.mkdirs()
        File(activity.cacheDir, "note.txt").writeText("hello file")
        alertPrefs().edit().putString(alertKey, "[]").commit()
        preferences.savePersistentCache("k", "{\"a\":1}", 0L)
    }

    private fun openInspector() = open { showCachedDataInspectorScreen() }

    private fun Dialog.row(key: String): List<String> =
        cards().single { it.isClickable && key in it.allTexts() }.allTexts()

    @Test
    fun opensWithARowForEachEntry() {
        seed()

        val dialog = openInspector()

        assertEquals("Cached Data Inspector", dialog.texts().first())
        assertEquals(listOf("FILE", "note.txt", "10 B", "hello file"), dialog.row("note.txt"))
        assertEquals(listOf("PREFS", alertKey, "2 B", "[]"), dialog.row(alertKey))
        assertEquals(listOf("FILE", "disk_cache_json_k", "7 B", "{\"a\":1}"), dialog.row("disk_cache_json_k"))
        val content = dialog.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        assertEquals(palette().backgroundLight, (content.background as ColorDrawable).color)
        assertEquals(1, manager.getMenuStackDepth())
    }

    @Test
    fun anEmptyCacheShowsAMessage() {
        activity.cacheDir.deleteRecursively()

        val dialog = openInspector()

        assertTrue("No cached files or weather data found." in dialog.texts())
        assertTrue(dialog.cards().none { it.isClickable })
    }

    private fun Dialog.backButtonDescription(): String =
        root().withDescendants().filterIsInstance<android.widget.ImageButton>().single().contentDescription.toString()

    @Test
    @Config(qualifiers = "+fr")
    fun theBackButtonsAreNamedInFrench() {
        seed()

        val inspector = openInspector()
        assertEquals("Retour", inspector.backButtonDescription())
        inspector.cards().single { it.isClickable && "note.txt" in it.allTexts() }.performClick()
        idle()
        assertEquals("Retour", latest().backButtonDescription())
    }

    private fun clearAll() {
        val dialog = openInspector()
        dialog.click("Clear All Cache")

        assertFalse(dialog.isShowing)
        assertEquals("Cache cleared. Pull down to refresh.", ShadowToast.getTextOfLatestToast())
        assertFalse(File(activity.cacheDir, "note.txt").exists())
        assertFalse(alertPrefs().contains(alertKey))
        assertNull(preferences.getPersistentCacheJson("k"))
    }

    @Test
    fun clearAllEmptiesTheCacheAndSyncsAlertsAfterOptIn() {
        seed()
        preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)

        clearAll()

        assertEquals(1, immediateSyncs())
    }

    @Test
    fun clearAllStartsNoSyncWithoutOptIn() {
        seed()

        clearAll()

        assertEquals(0, immediateSyncs())
    }

    @Test
    fun theBackButtonAndTheBackKeyCloseTheScreen() {
        for (close in listOf<Dialog.() -> Unit>({ clickBackButton() }, { pressBackKey() })) {
            val dialog = openInspector()
            dialog.close()
            assertFalse(dialog.isShowing)
            assertEquals(0, manager.getMenuStackDepth())
        }
    }

    @Test
    fun aRowOpensItsContentAndBackReturnsToTheList() {
        seed()
        val list = openInspector()
        for (close in listOf<Dialog.() -> Unit>({ clickBackButton() }, { pressBackKey() })) {
            list.click("note.txt")
            val detail = latest()
            assertEquals(listOf("note.txt", "10 B", "hello file"), detail.texts())
            assertEquals(2, manager.getMenuStackDepth())

            detail.close()

            assertFalse(detail.isShowing)
            assertTrue(list.isShowing)
            assertEquals(1, manager.getMenuStackDepth())
        }
    }

    @Test
    fun aClosingActivityOpensNothing() {
        activity.finish()

        manager.showCachedDataInspectorScreen()
        idle()

        assertEquals(0, ShadowDialog.getShownDialogs().size)
    }

    @Test
    @Config(qualifiers = "+fr")
    fun theTextsAreInFrench() {
        seed()

        val dialog = openInspector()

        assertEquals("Inspecteur de données mises en cache", dialog.texts().first())
        assertTrue("10 o" in dialog.row("note.txt"))
        dialog.click("Vider tout le cache")
        assertEquals("Cache vidé. Tirez vers le bas pour actualiser.", ShadowToast.getTextOfLatestToast())
        activity.cacheDir.deleteRecursively()
        assertTrue("Aucun fichier mis en cache ou donnée météo trouvé." in openInspector().texts())
    }
}
