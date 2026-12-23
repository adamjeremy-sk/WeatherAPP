// Tests that the info pages and the cached-data detail are shown without a WebView, that links open in the browser, and that the old page cache is removed once.
package com.weatherapp.libre.pages

import android.app.Dialog
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.text.Selection
import android.text.Spannable
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import com.google.android.material.card.MaterialCardView
import com.weatherapp.libre.BuildConfig
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.R
import com.weatherapp.libre.SettingsDialogManager
import com.weatherapp.libre.WeatherRepository
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InfoPageScreenTest {

    private lateinit var activity: AppCompatActivity
    private lateinit var manager: SettingsDialogManager

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        activity.setTheme(com.google.android.material.R.style.Theme_MaterialComponents_DayNight_NoActionBar)
        manager = SettingsDialogManager(activity, ActivityMainBinding.inflate(activity.layoutInflater), LocationPreferences(activity))
    }

    private fun prefs(): SharedPreferences = activity.getSharedPreferences("weather_location_prefs", Context.MODE_PRIVATE)

    private fun treeOf(view: View): List<View> =
        listOf(view) + if (view is ViewGroup) (0 until view.childCount).flatMap { treeOf(view.getChildAt(it)) } else emptyList()

    private fun viewsOf(dialog: Dialog): List<View> = treeOf(dialog.window!!.decorView)

    private fun textsOf(dialog: Dialog): List<String> = viewsOf(dialog).filterIsInstance<TextView>().map { it.text.toString() }

    private fun assertNoWebView(dialog: Dialog) {
        assertFalse("A WebView is shown", viewsOf(dialog).any { it is WebView })
    }

    private fun shownBy(open: SettingsDialogManager.() -> Unit): Dialog {
        ShadowDialog.reset()
        manager.open()
        return checkNotNull(ShadowDialog.getLatestDialog()) { "No dialog was shown" }.also { assertTrue(it.isShowing) }
    }

    private val pages = mapOf<String, SettingsDialogManager.() -> Unit>(
        "about" to { showAboutSettingsScreen() },
        "almanac" to { showLunarAlmanacSettingsScreen() },
        "changelog" to { showChangelogSettingsScreen() },
        "licenses" to { showLicensesSettingsScreen() },
        "privacypolicy" to { showPrivacySettingsScreen() },
        "roadmap" to { showRoadmapSettingsScreen() },
        "usermanual" to { showUserManualSettingsScreen() }
    )

    private fun headingsOf(page: String): List<String> =
        activity.assets.open("pages/$page.md").bufferedReader().use { it.readLines() }
            .filter { it.startsWith("#") }.map { it.trimStart('#').trim() }

    @Test
    fun aboutShowsItsBundledPageWithoutWebView() {
        val dialog = shownBy { showAboutSettingsScreen() }
        assertNoWebView(dialog)
        val texts = textsOf(dialog)
        assertTrue("$texts", "About WeatherAPP Libre" in texts)
        assertTrue("$texts", activity.getString(R.string.about_page_title, BuildConfig.VERSION_NAME) in texts)
        assertEquals("The dialog is tracked", 1, manager.getMenuStackDepth())
    }

    @Test
    fun everyPageHasItsHeadingsForScreenReaders() {
        for ((page, open) in pages) {
            val dialog = shownBy(open)
            assertNoWebView(dialog)
            val shown = viewsOf(dialog).filter { ViewCompat.isAccessibilityHeading(it) }.map { (it as TextView).text.toString() }
            assertEquals(page, headingsOf(page), shown)
        }
    }

    @Test
    fun everyPageShowsAllItsText() {
        for ((page, open) in pages) {
            val expected = MarkdownParser.parse(activity.assets.open("pages/$page.md").bufferedReader().use { it.readText() })
                .blocks.map { it.content.text }
            val shown = textsOf(shownBy(open)).flatMap { it.lines() }.filter { it.isNotBlank() }.map { it.substringAfter('\t') }
            assertEquals(page, expected, shown.drop(1)) // the first text is the title in the header
        }
    }

    private fun linksIn(view: TextView): List<URLSpan> =
        (view.text as? Spanned)?.getSpans(0, view.text.length, URLSpan::class.java)?.toList().orEmpty()

    @Test
    fun everyTextWithALinkTakesTaps() {
        for ((page, open) in pages) {
            for (view in viewsOf(shownBy(open)).filterIsInstance<TextView>()) {
                assertEquals("$page: ${view.text.take(40)}", linksIn(view).isNotEmpty(), view.movementMethod is LinkMovementMethod)
            }
        }
    }

    @Test
    fun textHasEnoughContrastInEveryTheme() {
        val modes = ThemeMode::class.java.declaredFields.filter { it.type == Int::class.javaPrimitiveType }.map { it.name to it.getInt(null) }
        assertTrue("$modes", modes.size >= 13)
        val tooLow = modes.flatMap { (name, mode) ->
            prefs().edit().putInt("app_theme_mode", mode).commit()
            val dialog = shownBy { showLicensesSettingsScreen() }
            val background = BoutiqueThemeEngine.getThemePalette(mode).backgroundLight
            assertTrue("$name: background", viewsOf(dialog).any { (it.background as? ColorDrawable)?.color == background })
            val page = viewsOf(dialog).filterIsInstance<ScrollView>().single()
            val colours = treeOf(page).filterIsInstance<TextView>().flatMap { view ->
                val spans = (view.text as? Spanned)?.getSpans(0, view.text.length, ForegroundColorSpan::class.java).orEmpty()
                listOf("body" to view.currentTextColor) + spans.map { "heading" to it.foregroundColor } +
                    if (linksIn(view).isEmpty()) emptyList() else listOf("link" to view.linkTextColors.defaultColor)
            }.distinct()
            assertEquals(name, setOf("body", "heading", "link"), colours.map { it.first }.toSet())
            colours.map { (what, colour) -> Triple(name, what, ColorUtils.calculateContrast(colour, background)) }.filter { it.third < 4.5 }
        }
        assertEquals(emptyList<Any>(), tooLow)
    }

    @Test
    fun backButtonClosesThePage() {
        val dialog = shownBy { showPrivacySettingsScreen() }
        viewsOf(dialog).single { it.contentDescription == activity.getString(R.string.cd_back) }.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(dialog.isShowing)
        assertEquals(0, manager.getMenuStackDepth())
    }

    /** Taps the middle of the first link of the page and returns its address. */
    private fun tapFirstLink(dialog: Dialog): String {
        shadowOf(Looper.getMainLooper()).idle()
        val view = viewsOf(dialog).filterIsInstance<TextView>().first { linksIn(it).isNotEmpty() }
        val link = linksIn(view).first()
        val offset = ((view.text as Spanned).getSpanStart(link) + (view.text as Spanned).getSpanEnd(link)) / 2
        val line = view.layout.getLineForOffset(offset)
        val x = view.totalPaddingLeft + view.layout.getPrimaryHorizontal(offset)
        val y = view.totalPaddingTop + (view.layout.getLineTop(line) + view.layout.getLineBottom(line)) / 2f
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            view.dispatchTouchEvent(MotionEvent.obtain(0L, 10L, action, x, y, 0))
        }
        return link.url
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aLinkOpensInTheBrowser() {
        val url = tapFirstLink(shownBy { showLicensesSettingsScreen() })
        assertEquals("https://github.com/adamjeremy-sk/WeatherAPP", url)
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(url, intent.dataString)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aLinkWithoutABrowserShowsTheToast() {
        shadowOf(activity.application).checkActivities(true)
        tapFirstLink(shownBy { showLicensesSettingsScreen() })
        assertEquals(activity.getString(R.string.toast_could_not_open_browser), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun rendererStylesTheBlocks() {
        val renderer = MarkdownRenderer(BoutiqueThemeEngine.LIGHT_PALETTE, 20) { }
        val text = renderer.render(MarkdownParser.parse("# Title\n\nA **bold** and *slanted* [link](https://example.org/).\n\n- one\n  1. two").blocks)
        assertEquals("Title\n\nA bold and slanted link.\n\n•\tone\n\n1.\ttwo", text.toString())
        fun shown(what: Any) = text.subSequence(text.getSpanStart(what), text.getSpanEnd(what)).toString()
        val styles = text.getSpans(0, text.length, StyleSpan::class.java).map { it.style to shown(it) }
        assertEquals(setOf(Typeface.BOLD to "Title", Typeface.BOLD to "bold", Typeface.ITALIC to "slanted"), styles.toSet())
        assertEquals(listOf("https://example.org/" to "link"), text.getSpans(0, text.length, URLSpan::class.java).map { it.url to shown(it) })
        val margins = text.getSpans(0, text.length, LeadingMarginSpan::class.java)
        assertEquals(
            listOf(Triple("•\tone", 0, 20), Triple("1.\ttwo", 20, 40)),
            margins.map { Triple(shown(it), it.getLeadingMargin(true), it.getLeadingMargin(false)) }
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun wrappedListItemsLineUpBehindTheirMarker() {
        val renderer = MarkdownRenderer(BoutiqueThemeEngine.LIGHT_PALETTE, 40) { }
        val text = renderer.render(MarkdownParser.parse("- first words of an item that needs more than one line\n  - second level words that need more than one line too").blocks)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, TextPaint().apply { textSize = 15f }, 200).build()
        for ((word, left) in listOf("first" to 40f, "second" to 80f)) {
            val start = text.indexOf(word)
            assertEquals("$word: first line", left, layout.getPrimaryHorizontal(start), 0.5f)
            val secondLineStart = layout.getLineStart(layout.getLineForOffset(start) + 1)
            assertTrue("$word: wraps", secondLineStart < text.indexOf("line", start))
            assertEquals("$word: second line", left, layout.getPrimaryHorizontal(secondLineStart), 0.5f)
        }
    }

    /** Opens the Cached Data Inspector and returns its row for [key]. */
    private fun cachedDataRow(key: String): View = viewsOf(shownBy { showCachedDataInspectorScreen() }).first { view ->
        view is MaterialCardView && view.isClickable && treeOf(view).any { it is TextView && it.text.toString() == key }
    }

    @Test
    fun cachedDataDetailShowsTheWholeEntryAsSelectableText() {
        val json = "{\"html\":\"<b>&amp;</b>\",\"values\":[" + (1..500).joinToString(",") + "]}"
        prefs().edit().putString("disk_cache_json_test", json).commit()
        val row = cachedDataRow("disk_cache_json_test")
        val dialog = shownBy { row.performClick() }
        assertNoWebView(dialog)
        val content = viewsOf(dialog).filterIsInstance<TextView>().single { it.text.toString() == json }
        assertTrue(content.isTextSelectable)
        assertEquals(Typeface.MONOSPACE, content.typeface)
    }

    /** Opens the detail of an entry that holds [content] and returns the view with its text. */
    private fun shownEntry(content: String): TextView {
        LocationPreferences(activity).savePersistentCache("large", content, 1L)
        val row = cachedDataRow("disk_cache_json_large")
        val detail = shownBy { row.performClick() }
        return viewsOf(detail).filterIsInstance<TextView>().single { it.isTextSelectable }
    }

    private fun json(length: Int): String = ("{\"values\":[" + (1..60_000).joinToString(",")).take(length).also { assertEquals(length, it.length) }

    /** Also prints how long the text takes to lay out; the time is information, not an assertion. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun cachedDataDetailShowsALargeEntryCompletely() {
        for (length in listOf(60_000, 100_000, 300_000)) {
            val json = json(length)
            val view = shownEntry(json)
            val shown = view.text.toString()
            assertEquals(json, shown.replace("\n", ""))
            assertEquals("Lines are broken only above 100,000 characters", length > 100_000, "\n" in shown)
            if (length > 100_000) assertTrue(shown.lines().dropLast(1).all { it.length == 1_000 })

            val start = System.nanoTime()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            println("Laying out $length characters took ${(System.nanoTime() - start) / 1_000_000} ms, ${view.layout.lineCount} lines")
            assertEquals("The last line ends with the text", shown.length, view.layout.getLineEnd(view.layout.lineCount - 1))
        }
    }

    @Test
    fun shortLinesAndCharacterPairsOfALargeEntryAreNotBroken() {
        val shortLines = "line of a CAP message\n".repeat(6_000)
        assertEquals(shortLines, shownEntry(shortLines).text.toString())
        val pairs = "a" + "\uD83C\uDF11".repeat(60_000)
        val shown = shownEntry(pairs).text.toString()
        assertEquals(pairs, shown.replace("\n", ""))
        assertTrue("\n" in shown && shown.lines().none { it.first().isLowSurrogate() || it.last().isHighSurrogate() })
    }

    @Test
    fun copyAndShareOfALargeEntryGiveTheOriginal() {
        val original = "first line\n" + json(150_000)
        val view = shownEntry(original)
        assertTrue(view.text.length > original.length)
        Selection.setSelection(view.text as Spannable, 0, view.text.length)
        view.onTextContextMenuItem(android.R.id.copy)
        val clipboard = activity.getSystemService(ClipboardManager::class.java)
        assertEquals(original, clipboard.primaryClip!!.getItemAt(0).text.toString())

        Selection.setSelection(view.text as Spannable, 5, 2_015)
        view.onTextContextMenuItem(android.R.id.shareText)
        val chooser = shadowOf(activity).nextStartedActivity
        val sent = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(original.substring(5, 2_013), sent.getStringExtra(Intent.EXTRA_TEXT))
    }

    /** What `MainActivity.onCreate` calls at every start of the app; the same version each time. */
    private fun startApp() = LocationPreferences(activity).checkAndPerformVersionMigration(31, WeatherRepository())

    @Test
    fun oldPageCacheIsRemovedOnce() {
        prefs().edit().clear()
            .putString("web_page_html_about.html", "<html></html>")
            .putLong("web_page_time_about.html", 1L)
            .putString("disk_cache_json_x", "{}")
            .putString("web_other", "kept")
            .putInt("app_theme_mode", 2)
            .commit()

        startApp()

        val versionKeys = setOf("app_last_run_version_code", "app_last_run_version_name")
        assertEquals(setOf("disk_cache_json_x", "web_other", "app_theme_mode", "app_page_cache_cleared_v1"), prefs().all.keys - versionKeys)
        assertTrue(prefs().getBoolean("app_page_cache_cleared_v1", false))

        prefs().edit().putString("web_page_html_later", "x").commit()
        startApp()
        assertEquals("The removal runs once per install", "x", prefs().getString("web_page_html_later", null))
    }

    @Test
    fun oldWebViewFolderIsRemovedAndItsNeighboursStay() {
        prefs().edit().clear().commit()
        val webView = File(activity.dataDir, "app_webview")
        val neighbours = listOf("app_webview_other/keep.txt", "app_other/app_webview/keep.txt", "files/keep.txt", "keep.txt")
            .map { File(activity.dataDir, it) }
        for (file in neighbours + File(webView, "Default/Local Storage/leveldb/000003.log") + File(webView, "Default/Cookies")) {
            file.parentFile!!.mkdirs()
            file.writeText("x")
        }

        startApp()

        assertFalse(webView.exists())
        for (file in neighbours) assertEquals(file.path, "x", file.readText())
    }

    @Test
    fun removalIsTriedAgainWhenTheWebViewFolderCannotBeDeleted() {
        prefs().edit().clear().putString("web_page_html_about.html", "x").commit()
        val folder = File(activity.dataDir, "app_webview").apply { mkdirs() }
        val withoutDataDir = object : ContextWrapper(activity) {
            override fun getDataDir(): File = throw IllegalStateException("no data folder")
        }

        LocationPreferences(withoutDataDir).checkAndPerformVersionMigration(31, WeatherRepository())
        assertFalse("The keys go in any case", prefs().contains("web_page_html_about.html"))
        assertFalse("Not marked as done", prefs().contains("app_page_cache_cleared_v1"))

        startApp()
        assertFalse(folder.exists())
        assertTrue(prefs().getBoolean("app_page_cache_cleared_v1", false))
    }

    @Test
    fun openingAPageWritesNoPageCache() {
        shownBy { showAboutSettingsScreen() }
        assertNull(prefs().all.keys.firstOrNull { it.startsWith("web_page_") })
    }
}
