// Tests that full-screen dialogs keep their content above the keyboard when drawn edge to edge.
package com.weatherapp.libre

import android.app.Dialog
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DialogKeyboardInsetTest {

    private fun bottomPaddingAfter(insets: WindowInsetsCompat): Int {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        dialog.setContentView(FrameLayout(activity))
        SystemBarContrastHelper.applyDialogEdgeToEdge(dialog)
        dialog.show()
        val decor = dialog.window!!.decorView
        ViewCompat.dispatchApplyWindowInsets(decor, insets)
        return decor.paddingBottom
    }

    @Test
    fun bottomPaddingFollowsKeyboardWhenShown() {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 0, 0, 48))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 900))
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()
        assertEquals(900, bottomPaddingAfter(insets))
    }

    @Test
    fun bottomPaddingIsSystemBarsWithoutKeyboard() {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 0, 0, 48))
            .build()
        assertEquals(48, bottomPaddingAfter(insets))
    }
}
