// A bare activity in the app's own theme, and small view helpers, for the dialog and theme tests.
package com.weatherapp.libre

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class ThemedTestActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_WeatherAPP)
        super.onCreate(savedInstanceState)
    }
}

/** This view and everything under it, in drawing order. */
fun View.withDescendants(): List<View> =
    listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).withDescendants() } else emptyList()

/** The texts of all the text views under this view. */
fun View.allTexts(): List<String> = withDescendants().filterIsInstance<TextView>().map { it.text.toString() }

/** The one text view (buttons included) under this view that shows exactly [text]. */
fun View.viewShowing(text: String): TextView =
    withDescendants().filterIsInstance<TextView>().single { it.text.toString() == text }
