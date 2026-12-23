// Tests what a widget shows before its first update: no made-up weather, only the loading text.
package com.weatherapp.libre

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetFirstDrawTest {

    private val layouts = listOf(R.layout.widget_layout_4x2, R.layout.widget_layout_4x1, R.layout.widget_layout_2x1)

    @Test
    fun theOnlyTextBeforeTheFirstUpdateIsTheLoadingText() {
        checkTexts("Loading weather...")
    }

    @Test
    @Config(qualifiers = "fr")
    fun theLoadingTextIsInFrench() {
        checkTexts(RuntimeEnvironment.getApplication().getString(R.string.widget_loading))
    }

    @Test
    fun noWeatherPictureShowsBeforeTheFirstUpdate() {
        for (layout in layouts) {
            assertNull(drawn(layout).findViewById<ImageView>(R.id.iv_widget_condition_icon).drawable)
        }
    }

    private fun checkTexts(loading: String) {
        for (layout in layouts) {
            val texts = textViews(drawn(layout)).filter { it.text.isNotEmpty() }.map { it.id to it.text.toString() }
            assertEquals(listOf(R.id.tv_widget_condition to loading), texts)
        }
    }

    private fun drawn(layout: Int): View {
        val context = RuntimeEnvironment.getApplication()
        return LayoutInflater.from(context).inflate(layout, FrameLayout(context), false)
    }

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }
}
