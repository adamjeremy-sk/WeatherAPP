// Tests the tool that finds cut texts: on a made-up layout it finds each kind of fault, and nothing where all can be read.
package com.weatherapp.libre

import android.text.TextUtils
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CutTextsTest {

    private val localeBefore = Locale.getDefault()

    private val app = RuntimeEnvironment.getApplication()

    @After
    fun tearDown() = endOfLook(localeBefore)

    /** [content] in a page of 200 x 400 px. */
    private fun faultsOf(content: View): List<String> {
        val page = FrameLayout(app).apply { addView(content) }
        page.measure(MeasureSpec.makeMeasureSpec(200, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(400, MeasureSpec.EXACTLY))
        page.layout(0, 0, 200, 400)
        return page.cutTexts().map { it.fault }
    }

    private fun text(words: String, width: Int = ViewGroup.LayoutParams.MATCH_PARENT, height: Int = ViewGroup.LayoutParams.WRAP_CONTENT, change: TextView.() -> Unit = {}) =
        TextView(app).apply {
            text = words
            textSize = 14f
            layoutParams = FrameLayout.LayoutParams(width, height)
            change()
        }

    private fun assertFault(expected: String, content: View) = faultsOf(content).let { assertTrue("$it", it.size == 1 && it.single().startsWith(expected)) }

    @Test
    fun whatCanBeReadHasNoFault() {
        assertEquals(emptyList<String>(), faultsOf(text("Short")))
        assertEquals("Several lines", emptyList<String>(), faultsOf(text("One word after the other, on several lines")))
        assertEquals("A hyphen", emptyList<String>(), faultsOf(text("Thunder-storm-warning")))
        assertEquals("Below the window of a scroll view", emptyList<String>(), faultsOf(ScrollView(app).apply { addView(text("One word\n".repeat(40).trim())) }))
        assertEquals("Not shown", emptyList<String>(), faultsOf(text("Thunderstormwarnings", width = 20) { visibility = View.GONE }))
    }

    @Test
    fun anEllipsis() = assertFault("ends in an ellipsis", text("One word after the other") { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })

    @Test
    fun moreLinesThanAreShown() = assertFault("has ", text("One word after the other, on several lines") { maxLines = 1 })

    @Test
    fun higherThanItsView() = assertFault("is higher than its view", text("One word after the other", height = 30))

    @Test
    fun widerThanItsView() = assertFault("is wider than its view", text("One word after the other") { setHorizontallyScrolling(true) })

    @Test
    fun aBrokenWord() = assertFault("has a broken word: Thunderstor|mwarnings", text("Thunderstormwarnings today"))

    @Test
    fun smallerThanTwelve() = assertFault("is shrunk", text("One word after the other", height = 60) { maxLines = 1; setAutoSizeTextTypeUniformWithConfiguration(6, 14, 1, 2) })

    @Test
    fun cutByTheViewAround() =
        assertFault("is cut by the view around it", FrameLayout(app).apply { layoutParams = FrameLayout.LayoutParams(200, 30); addView(text("One word after the other", height = 300)) })

    @Test
    fun noRoomAtAll() = assertFault("has no room", LinearLayout(app).apply { addView(text("First", width = 200)); addView(text("Second", width = 0)) })

    @Test
    fun longerTextsAreAThirdLonger() {
        assertEquals("Overcastov", longer("Overcast"))
        assertEquals("Numbers and short words stay", "9.0 km • Low", longer("9.0 km • Low"))
        val words = "Configure system options, storage cache, and forecast sources."
        assertTrue(longer(words).length.toDouble() / words.length in 1.2..1.4)
    }

    /** The look is that of the activities that come after it: the words, the size of the letters and the width. */
    @Test
    fun theLookIsThatOfTheScreen() {
        Look("fr", 2f, width = 400).set()
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals("Météo actuelle", resources.getString(R.string.subtab_current_weather))
        assertEquals(2f, resources.configuration.fontScale, 0f)
        assertEquals(400, resources.configuration.screenWidthDp)
    }
}
