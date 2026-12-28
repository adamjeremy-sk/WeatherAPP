// Test helper: brings every page, screen and dialog of the app on the screen, one after the other, for the tests of colours and of cut texts and for pictures.
package com.weatherapp.libre

import android.app.Dialog
import android.view.View
import android.widget.TextView
import androidx.core.view.GravityCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.weatherapp.libre.alerts.AlertConsentDialog
import com.weatherapp.libre.alerts.AlertLogEntry
import com.weatherapp.libre.alerts.AlertLogRepository
import com.weatherapp.libre.alerts.cache.GlobalAlertCache
import com.weatherapp.libre.alerts.models.AlertSeverity
import com.weatherapp.libre.alerts.models.AlertSource
import com.weatherapp.libre.alerts.models.UnifiedAlert
import kotlinx.coroutines.runBlocking
import org.robolectric.shadows.ShadowDialog
import java.time.Instant

/** The test class needs [ShadowUpdateFactory], as `AppUpdateManagerTest` does, else the dialogs about updates do not come. */
class EveryScreen(private val screen: MainScreenHarness) {

    private val main get() = screen.main
    private val settings get() = main.settingsDialogManager

    /** Values that fill every tile and row: wind with gusts, the air quality, a chance of rain, and the longest words for the weather. */
    fun store() {
        val now = minutesAgo(0)
        val codes = LongestTexts(screen.app.createConfigurationContext(screen.app.resources.configuration)).weatherCodes
        val json = forecastJson(edmontonZone, now, -28.5, windDirection = 315, uv = 4.0)
            .replace(""""weather_code":3,""", """"weather_code":2,"wind_gusts_10m":65.0,"airQualityIndex":135,""")
            .replace(Regex(""""weather_code":\[[^]]*]"""), """"weather_code":[${codes.take(8).joinToString(",")}]""")
            .replace("\"daily\":{", "\"daily\":{" + days("wind_speed_10m_max", 48.0) + days("wind_gusts_10m_max", 85.0) + days("precipitation_sum", 12.5))
            .replace("\"hourly\":{", "\"hourly\":{" + (HOURLY + ("weather_code" to codes.first())).joinToString("") { (name, value) -> "\"$name\":[${List(192) { value }.joinToString(",")}]," })
        screen.preferences.storeForecastFile(edmonton, json, now.toEpochMilli())
        screen.preferences.menu.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
        screen.preferences.saveVolumeScrollEnabled(true) // shows the slider under its switch
        screen.preferences.saveRecentLocation(montreal)
        screen.preferences.saveRecentLocation(sydney)
        runBlocking {
            AlertLogRepository.clearAll(screen.app)
            for ((number, severity) in listOf("Extreme", "Moderate").withIndex()) {
                AlertLogRepository.saveEntry(screen.app, AlertLogEntry(number + 1L, LOGGED, "Edmonton", "Severe Thunderstorm Warning", severity, number == 0))
            }
        }
    }

    private fun days(name: String, value: Double) = "\"$name\":[${List(8) { value }.joinToString(",")}],"

    /** Calls [look] with the name and the view of each place in turn; [only] picks some of them. */
    fun visit(only: (String) -> Boolean = { true }, look: (name: String, root: View) -> Unit) {
        visitTheMainPage(only, look)
        for ((name, show) in dialogs()) {
            if (!only(name)) continue
            val before = ShadowDialog.getShownDialogs().size
            show()
            screen.idle()
            val dialog = checkNotNull(ShadowDialog.getShownDialogs().drop(before).lastOrNull()) { "$name shows nothing" }
            look(name, checkNotNull(dialog.window).decorView)
            ShadowDialog.getShownDialogs().filter { it.isShowing }.asReversed().forEach(Dialog::dismiss)
            screen.idle()
        }
    }

    private fun visitTheMainPage(only: (String) -> Boolean, look: (String, View) -> Unit) {
        val root = main.binding.root
        if (only("main")) look("main", root)
        for ((section, list) in LISTS) {
            val name = "main-${section.name.lowercase()}"
            if (!only(name)) continue
            screen.tap(section)
            val rows = main.findViewById<RecyclerView>(list)
            val empty = main.findViewById<View>(R.id.tvDarkSkyEmptyState)
            idleMainLooperUntil { (rows.childCount > 0 && rows.height > 0) || (section == InlineSubTab.DARK_SKY && empty.isShown) }
            unfoldTheFirstRow(rows)
            for ((id, texts) in longestInRows()) write(texts, rows.withDescendants().filter { it.id == id }.toList())
            screen.idle()
            look(name, root)
            screen.tap(section)
        }
        if (only("main-longest")) {
            repeat(2) { turn ->
                for ((id, texts) in longestInTiles()) write(listOf(texts.getOrElse(turn) { texts[0] }), listOf(main.findViewById(id)))
                screen.idle()
                look("main-longest", root)
            }
        }
        if (only("main-played-day")) {
            val bar = main.binding.sectionPlayDay.barDay
            for (hours in listOf(5, 23)) {
                bar.performAccessibilityAction(
                    android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                    androidx.core.os.bundleOf(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE to hours * 60f)
                )
                screen.idle()
                look("main-played-day", root)
            }
            main.binding.sectionPlayDay.btnPlayDay.performClick() // "Pause"
            screen.idle()
            look("main-played-day", root)
            main.binding.sectionPlayDay.btnDayNow.performClick()
            screen.idle()
        }
        if (only("main-long-places")) {
            for (name in LONG_PLACES) {
                main.weatherDisplayManager.showPlace(name)
                screen.idle()
                look("main-long-places", root)
            }
            main.weatherDisplayManager.showPlace(edmonton)
            screen.idle()
        }
        if (only("main-four-tabs")) {
            screen.preferences.saveTabCount(4)
            screen.preferences.saveTabLocation(3, edmonton.copy(id = 9L, name = "Saint-Jean-sur-Richelieu"))
            main.setupLocationTabs()
            screen.idle()
            look("main-four-tabs", root)
            screen.preferences.saveTabCount(3)
            main.setupLocationTabs()
            screen.idle()
        }
        if (only("main-warning")) {
            screen.preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
            GlobalAlertCache.writeAlertsForLocation(screen.app, edmonton, listOf(warning("a")))
            main.weatherDisplayManager.updateAlertBanner()
            screen.idle()
            look("main-warning", root)
        }
        if (only("main-error")) {
            main.binding.pbLoading.visibility = View.VISIBLE
            main.weatherDisplayManager.loadWeather(forceRefresh = true)
            screen.awaitFailedLoad()
            main.binding.pbLoading.visibility = View.VISIBLE
            screen.idle()
            look("main-error", root)
            main.binding.pbLoading.visibility = View.GONE
            main.binding.layoutError.visibility = View.GONE
        }
        if (only("drawer")) {
            main.binding.drawerLayout.openDrawer(GravityCompat.START, false)
            screen.idle()
            look("drawer", main.binding.drawerScrollView)
            main.binding.drawerLayout.closeDrawer(GravityCompat.START, false)
        }
        screen.idle()
    }

    private fun write(texts: List<String>, views: List<View>) = views.zip(texts).forEach { (view, text) -> (view as TextView).text = text }

    private fun longestInTiles(): Map<Int, List<String>> = LongestTexts(main).run {
        mapOf(
            R.id.tvMainCondition to weather, R.id.tvAqi to airQuality, R.id.tvUvIndex to uv, R.id.tvSunrise to sunrise, R.id.tvSunset to sunset,
            R.id.tvMoonPhase to moon.map { "$it 🌖" }, R.id.tvTotalDaylight to listOf(duration)
        )
    }

    /** One for each row, from the top. */
    private fun longestInRows(): Map<Int, List<String>> = LongestTexts(main).run {
        mapOf(
            R.id.tvPhaseName to phasesOfLight, R.id.tvPhaseDuration to List(4) { duration }, R.id.tvWindowQuality to quality,
            R.id.tvSolunarRatingLabel to solunar, R.id.tvSolunarPhase to moon, R.id.tvPeriodCategory to night
        )
    }

    /** The rows that a tap makes longer. */
    private fun unfoldTheFirstRow(rows: RecyclerView) {
        val row = rows.getChildAt(if (rows.id == R.id.rvInlineHourly) 1 else 0) ?: return
        val tapped = row.withDescendants().firstOrNull { it.id == R.id.cardLunarDay } ?: row.withDescendants().firstOrNull { it.hasOnClickListeners() }
        tapped?.performClick()
        screen.idle()
    }

    private fun warning(id: String) = UnifiedAlert(
        id, AlertSource.ECCC, edmonton.latitude, edmonton.longitude, AlertSeverity.ORANGE, "Severe Thunderstorm Warning", "Severe Thunderstorm Warning in effect",
        "Conditions are favourable for the development of severe thunderstorms.", "Take cover immediately.", null,
        Instant.now().plusSeconds(7200).toString(), "City of Edmonton", sent = Instant.now().toString()
    )

    private fun dialogs(): List<Pair<String, () -> Unit>> = listOf(
        "warning-details" to {
            // One of each kind: under a European one stands more.
            GlobalAlertCache.writeAlertsForLocation(screen.app, edmonton, listOf(warning("a"), warning("b").copy(source = AlertSource.METEOALARM, senderName = "Meteorologisk Institutt")))
            screen.preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_OPT_IN)
            main.weatherDisplayManager.updateAlertBanner()
            main.binding.layoutAlertBanner.root.performClick()
        },
        "settings" to { settings.showSystemSettingsScreen(main.weatherDisplayManager) },
        "theme" to { main.themeManager.showThemeSettingsScreen() },
        "info" to { settings.showInfoSettingsScreen() },
        "info-page" to { settings.showAboutSettingsScreen() },
        "behaviour" to { settings.showBehaviourSettingsScreen() },
        "menu-organization" to { settings.showMenuOrganizationScreen() },
        "location-tabs" to { settings.showLocationTabsSettingsScreen() },
        "models" to { settings.showModelsSettingsScreen(main.weatherDisplayManager) },
        "alerts" to { settings.showWeatherAlertsSettingsScreen() },
        "widgets" to { settings.showWidgetsSettingsScreen() },
        "widget-theme" to { settings.showWidgetCustomThemePickerScreen(WidgetPreferences(main)) { } },
        "cache" to { settings.showCacheSettingsScreen() },
        "cache-entries" to { settings.showCachedDataInspectorScreen() },
        "alert-log" to { settings.showAlertLogScreen() },
        "alert-log-clear" to {
            settings.showAlertLogScreen()
            screen.idle()
            ShadowDialog.getLatestDialog().findViewById<View>(R.id.btnClear).performClick()
        },
        "place-search" to { main.locationDialogManager.showSearchLocationDialog { } },
        "recent-places" to { main.locationDialogManager.showRecentLocationsDialog { } },
        "alert-consent" to {
            screen.preferences.saveAlertConsentState(LocationPreferences.ALERT_CONSENT_UNSET)
            AlertConsentDialog.checkAndShowConsentPrompt(main, screen.preferences)
        },
        "data-information" to { main.binding.layoutHeroSection.performClick() },
        "moon" to { main.findViewById<View>(R.id.layoutMetricMoon).performClick() },
        "solar-alarm" to { main.astronomyManager.promptSetSolarAlarm(SUNRISE.copy(startInstant = Instant.now().plusSeconds(36_000))) },
        "lunar-map" to {
            screen.tap(InlineSubTab.LUNAR_CALENDAR)
            main.findViewById<View>(R.id.btnInlineLunarCache).performClick()
            screen.tap(InlineSubTab.LUNAR_CALENDAR)
        },
        "date-of-the-sun" to { main.findViewById<View>(R.id.layoutInlineDateClickable).performClick() },
        "date-of-the-moon" to {
            screen.tap(InlineSubTab.LUNAR_CALENDAR)
            main.findViewById<View>(R.id.tvInlineLunarWeekTitle).performClick()
            screen.tap(InlineSubTab.LUNAR_CALENDAR)
        },
        "update-available" to { checkForAnUpdate { setUpdateAvailable(BuildConfig.VERSION_CODE + 1) } },
        "update-none" to { checkForAnUpdate { setUpdateNotAvailable() } },
        "launches" to { main.appUpdateManager.show500LaunchMilestoneDialog() }
    )

    private fun checkForAnUpdate(answer: FakeAppUpdateManager.() -> Unit) {
        ShadowUpdateFactory.fake = FakeAppUpdateManager(main).apply(answer)
        main.appUpdateManager.checkPlayStoreUpdate(silent = false)
        screen.idle()
        ShadowUpdateFactory.fake = null
    }

    private companion object {
        /** Their titles have words that need the whole line with large letters. */
        val LONG_PLACES = listOf(
            edmonton.copy(id = 71L, name = "Regina", admin1 = "Saskatchewan"),
            edmonton.copy(id = 72L, name = "Garmisch-Partenkirchen", admin1 = "Mecklenburg-Vorpommern"),
            edmonton.copy(id = 73L, name = "Pietermaritzburg", admin1 = "KwaZulu-Natal")
        )

        /** 2026-01-03 at 12:00 UTC. */
        const val LOGGED = 1_767_441_600_000L

        val HOURLY = listOf(
            "precipitation_probability" to 100, "relative_humidity_2m" to 100, "visibility" to 12500.0, "wind_gusts_10m" to 85.0,
            "precipitation" to 12.5, "apparent_temperature" to -28.5
        )

        val SUNRISE = SolarPhaseDetail(1, "Astronomical Twilight", SolarPhaseKind.ASTRONOMICAL_TWILIGHT_MORNING, "", "", "")

        val LISTS = mapOf(
            InlineSubTab.HOURLY to R.id.rvInlineHourly, InlineSubTab.SEVEN_DAY to R.id.rvForecast,
            InlineSubTab.NATURAL_LIGHT to R.id.rvInlineSolarPhases, InlineSubTab.DARK_SKY to R.id.rvDarkSkyWindows,
            InlineSubTab.NIGHT_VISIBILITY to R.id.rvNightVisPeriods, InlineSubTab.SOLUNAR to R.id.rvSolunarDays,
            InlineSubTab.LUNAR_CALENDAR to R.id.rvInlineLunarWeek
        )
    }
}
