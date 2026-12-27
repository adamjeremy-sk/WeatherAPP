// Tests that the texts of the libraries are in the app only in the languages of the app, so that no screen mixes two languages.
package com.weatherapp.libre

import android.content.Context
import android.content.res.Configuration
import com.weatherapp.libre.rails.StringFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LibraryLanguagesTest {

    /** "Save" on Material's date picker. */
    private fun saveIn(locale: Locale): String {
        val app: Context = RuntimeEnvironment.getApplication()
        val configuration = Configuration(app.resources.configuration).apply { setLocale(locale) }
        return app.createConfigurationContext(configuration).getString(com.google.android.material.R.string.mtrl_picker_save)
    }

    private val appLanguages = StringFile.all().map { it.locale.language }

    @Test
    fun theLanguagesOfTheAppHaveTheirOwn() {
        for (language in appLanguages - "en") assertNotEquals(language, saveIn(Locale.ENGLISH), saveIn(Locale.forLanguageTag(language)))
    }

    @Test
    fun aLanguageThatTheAppLacksIsEnglishHereToo() {
        val lacking = listOf("it", "nl", "pl", "ja", "de", "es", "pt", "ru").filterNot { it in appLanguages }
        assertEquals(lacking.associateWith { saveIn(Locale.ENGLISH) }, lacking.associateWith { saveIn(Locale.forLanguageTag(it)) })
    }
}
