// Tests that a text makes its letters smaller only where a word has no room, and not below their size without larger letters.
package com.weatherapp.libre

import android.view.LayoutInflater
import android.view.View.MeasureSpec
import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WholeWordsTextViewTest {

    @After
    fun tearDown() = RuntimeEnvironment.setFontScale(1f)

    /** "Astronomische Dämmerung" with letters of 16 sp. */
    private fun view(letters: Float): WholeWordsTextView {
        RuntimeEnvironment.setFontScale(letters)
        val activity = Robolectric.buildActivity(ThemedTestActivity::class.java).setup().get()
        return WholeWordsTextView(activity).apply {
            text = "Astronomische Dämmerung"
            textSize = 16f
        }
    }

    private fun WholeWordsTextView.layIn(dp: Int): WholeWordsTextView = apply {
        measure(MeasureSpec.makeMeasureSpec(dp * 2, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test
    fun aWordWithoutRoomMakesTheLettersSmallerUntilItIsWhole() {
        val view = view(2f)
        val usual = view.textSize
        assertTrue(view.layIn(160).textSize < usual)
        assertEquals(emptyList<CutText>(), view.cutTexts())
        assertEquals("Two words on two lines", 2, view.lineCount)
        assertEquals("With room again", usual, view.layIn(300).textSize)
    }

    @Test
    fun theLettersStayAsLargeAsWithoutTheUsersSetting() {
        assertEquals(16f * 2, view(2f).layIn(30).textSize, 0.5f)
    }

    @Test
    fun withUsualLettersTheyStayAtTwelve() {
        assertEquals(12f * 2, view(1f).layIn(30).textSize, 0.5f)
    }

    @Test
    @Config(qualifiers = "+night")
    fun theyHaveThemAtNightToo() = theLayoutsOfTheAppHaveSuchTexts()

    @Test
    fun theLayoutsOfTheAppHaveSuchTexts() {
        val activity = Robolectric.buildActivity(ThemedTestActivity::class.java).setup().get()
        val row = LayoutInflater.from(activity).inflate(R.layout.item_solar_phase, null)
        assertTrue(row.findViewById<TextView>(R.id.tvPhaseName) is WholeWordsTextView)
    }
}
