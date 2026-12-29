# Changelog

Version history and release notes for WeatherAPP Libre, detailing added features, changes, and fixes across every release.

## About This Changelog

Every public release of WeatherAPP Libre is listed below, newest first. Each entry is grouped by type of change or by topic. The types of change are:

- Added — new features and capabilities.
- Changed — adjustments to existing behaviour or layout.
- Fixed — corrections to defects, alignment, and stability issues.

Version numbers are followed by a VC## suffix denoting the internal Android version code for that release.

## 1.0.0VC35 Latest

Released December 29, 2026

### Main page

- All sections are closed when the app starts. To have one open, long-press its row in **Menu Organization**. If the 7-day forecast was open at the start, this update closes it once.

### Charts

- The charts load much faster. Each part appears as soon as it arrives, in any order.
- A bar shows how much has arrived and how much is still to come.
- When a weather station answers slowly, the app shows the values of the forecast model in the meantime. They are drawn fainter and named as the model's, and the measured values replace them when they arrive.
- In Canada, today's readings now come straight from Environment Canada, to a tenth of a degree.
- "Normal values" are now called "30-year average". Loading them still takes a few minutes the first time for a place, and the bar counts the time down.

## 0.11.0VC34

Released December 28, 2026

### Main page

- The current weather has a new look: a globe with your place in the middle. It shows day and night on the Earth as they are at this moment, the lights of the cities, and the Sun and the Moon on their paths.
- **Play the day** runs through the next 24 hours in about 20 seconds, with the forecast of each hour. Pause it, or drag the bar to any time.
- The time and the date stand above the globe. For a place where the clock differs from yours, the app says whose time it is.
- Everything is on one page now. The hourly forecast, the 7-day forecast and the pages for the Sun and the Moon are sections below the current weather. Tap a section to open it, and tap it again to close it.
- Each closed section already shows its key fact, such as the next hour or tonight's dark sky window.
- The lists are wider, and an open section has the whole screen.
- **Menu Organization** in the settings sets the order of the sections, which ones are hidden, and which one is open when the app starts. Your old settings are kept.
- The UV index and the visibility are shown with every forecast model. GEM, ECMWF and CMA-GFS lack one or both, so the app takes the missing values from Open-Meteo's best match. Tap the current weather to see where they come from.
- A clear night shows a moon instead of a sun.
- With a screen reader you can move the sections too, and the globe says in words what it shows.

### Charts

- A new screen, turned sideways to use the full width of your phone. Open it with the row **Charts** on the main page.
- **Hours:** yesterday, today and tomorrow. You see what was measured beside what had been forecast the day before. Tap any hour to read it in words.
- **Days:** the past week and the days ahead, with the normal values for the time of year and the records. Outside Canada and the United States, the warmest and coldest since 1996 take the place of the records.
- **Month:** a calendar with the high and low of each day. In Canada and the United States, it colours each day by how far it was from normal.
- **Forecasts:** which forecast model was closest at your place in the last 7 and 30 days. Outside Canada, the 30 days appear after some weeks of use.
- The measured values come from the nearest weather station, mostly an airport. Where there is none, the app says so and shows the values of the model.

### Alerts

- Official warnings for the United States and its territories, from the National Weather Service. You are notified of warnings and watches. Advisories and statements appear in the app only. The texts are in English.
- When a tornado or flash flood warning becomes an emergency, your phone sounds again and says so.
- European warnings name the national weather service that issued them and link to MeteoAlarm.
- Fixed: after you had cleared the alert cache, a warning that became more severe could sound twice.

### Sun and Moon

- Golden hour and blue hour are shown in the far north, also on days when the Sun stays in their range for hours.
- The moons of the lunar calendar are easy to see in every theme.

### Languages

- The app now speaks German, Spanish, Indonesian, Brazilian Portuguese and Russian, besides English and French.
- You can search for a place in your own language, for example "Москва" or "Ciudad de México".
- The system settings of your phone let you choose a language for this app alone.
- The manual and the other information pages are still in English.

### Times, places and widgets

- Every time in the app and its widgets follows your phone's 12-hour or 24-hour setting.
- British Columbia, Alberta, Manitoba and the Northwest Territories no longer change their clocks. The app shows the right time there, also on a phone that has not received the new rules.
- Without a network, widgets go on with the hours of the last forecast.
- The weather icon of the widgets can be seen on light themes too.
- A widget shows the same night visibility as the main page.
- Large letters no longer cut off texts in the app. Small widgets leave something out instead.
- Switches and buttons in the settings have the colours of your theme.

### App icon

- The app has a redrawn icon.

## 0.10.1VC33

Released December 23, 2026

### Fixed & Improved

- Fixed the main page showing the worst weather of the day beside the current temperature. It now shows the weather of the moment, as the widgets already did.
- The support address is now adamhainstock@tutamail.com.

## 0.10.0VC32

Released December 23, 2026

### Alerts

- European weather alerts work. In 0.9.0 they never arrived.
- Canadian warnings are shown in French on a French phone.
- Several warnings at once: tap the banner to read each one in full.
- A warning found before you allowed notifications is announced as soon as you do.
- Warnings end on time without a network, and come back after a restart of the phone.

### Forecast

- The hourly forecast shows the right hours. Before, it was shifted by the time zone of the place.
- Switching places never shows the values or warnings of the place before.
- An old forecast says how old it is, and the app reloads when a new day has begun.
- Air quality is shown.

### Sun and Moon

- Moon phases, rise and set times and eclipses are checked against the U.S. Naval Observatory and NASA, to about a minute.
- After midnight, the night that is still running comes first.
- A bright summer night is called twilight, not night.
- The Moon's transit and apparent diameter are right; the solunar rating uses its whole scale.

### Widgets and app

- Widgets follow the light and dark setting of the phone, keep their forecast after an update, and show no made-up weather when new.
- More of the app speaks French: notifications, lists, widgets.
- The information pages open without a network.

## 0.9.0VC31

Released December 15, 2026

### Fixed & Improved

- Fixed missing tornado, severe thunderstorm and tsunami warnings in Canada. Environment Canada publishes these separately from its other alerts, and the app was not checking there.
- Fixed missing Environment Canada alerts for Alberta, Yukon, the Northwest Territories, Nunavut, Gatineau and the Îles-de-la-Madeleine.
- Fixed two saved locations in the same region (such as Ottawa and Toronto) missing an alert or showing each other's.
- Alerts that have ended are now cleared right away. Before, they could stay on screen for up to an hour, or show as still in effect when the same message covered several areas.
- Alerts now show the severity and end time for your own area when one message covers several areas.
- Alerts issued earlier in the day are now found when you add a location in the evening or your phone has been offline.
- Alert checks no longer stop or hang when a download is cut off or one alert service is unavailable.
- Clearing the cache now also clears stored alerts and checks for current ones right away. The Cached Data Inspector now lists stored alerts.

### Privacy

- Saved locations, settings and alert choices are now kept out of Android backups and phone-to-phone transfers, as intended. On a new phone, you set the app up again.
- Removed the Statcounter visitor counter from our website, which also supplies the app's information screens.

## 0.8.2VC30

Released November 3, 2026

### Fixed & Improved

- Fixed repeated weather alert notifications: an alert that was updated or cancelled by the issuing agency was re-notified on every background sync (roughly every 15 minutes), because older versions of the same alert were treated as new.
- Alert updates now replace the existing notification quietly; your phone alerts again only if the alert's severity increases.
- Cancelled and expired alerts now clear their notification, and the alert banner no longer shows an alert after it has been cancelled.
- The Alert Log now records each alert once, instead of once per update or repeat.
- Hardened the alert cache against entries saved by older versions of the app.
- Fixed long day names (such as "Wednesday") in the 7-day forecast and times (such as "11:00 PM") in the hourly forecast wrapping onto two lines. Labels now stay on one line and shrink slightly at large font sizes.
- Fixed extra space above the header on the Data Cache, Cached Data Inspector and Alert Log screens.

## 0.8.1VC28

Released October 29, 2026

### Fixed & Improved

- Fixed a layout regression where small floating confirmation dialogs (such as the lunar cache generator prompt) were rendered off-screen due to over-aggressive Android 15 edge-to-edge system bar enforcement. Floating dialogs now correctly bypass the fullscreen edge-to-edge helper.

## 0.8.0VC27

Released October 29, 2026

### Added

- Added daily precipitation totals (rain, snow, sum) and maximum probability to the 7-day expanded forecast details.
- Added strict AppWidgetManager ID ownership and tab-index bounds checking to all widget receivers to reject malformed intents.
- Added explicit cleanup() lifecycle methods to SettingsDialogManager, WeatherDisplayManager, and AstronomyDisplayManager to prevent WindowManager leaks and handler runaways on Activity destruction.
- Expanded the automated test suite from 178 to 216 passing tests, achieving comprehensive coverage of the forecast, widget, and alert delivery pipelines.
- Added extensive regression tests for alert polygon boundary math, consent gates, provider failure isolation, and cache corruption recovery.
- Centralized dialog edge-to-edge configuration and 4-side inset padding into a single SystemBarContrastHelper utility, automatically applied to all tracked settings dialogs and explicitly applied to all standalone alerts/pickers.
- Installed a mechanical verifyEdgeToEdge Gradle build gate that scans source code for forbidden deprecated window APIs, permanently preventing Play Store edge-to-edge regressions in future releases.

### Changed

- Wired test alert injection paths (ECCC and EU harnesses) into the Alert Log repository for accurate diagnostic history.
- Dynamically generated bounding boxes for EU test fixtures to ensure they correctly match any target European location tab.
- Applied WorkManager constraints (NetworkType.CONNECTED, BatteryNotLow) to the periodic WidgetSyncWorker to prevent unnecessary background wakeups and battery drain.
- Implemented a process-wide synchronized lock in LocationPreferences to eliminate race conditions where the main app and widget sync workers could overwrite each other's saved locations.
- Wrapped AlertLogRepository read-modify-write operations in a coroutine Mutex to prevent concurrent alert history corruption.
- Capped the persistent forecast disk cache at 50 entries with automatic FIFO eviction of the oldest data to prevent unbounded SharedPreferences growth.
- Hard-capped the volume-key rapid-cycle date loop at 10 seconds and added an onPause lifecycle observer to guarantee termination if the app is backgrounded while a key is held.
- Purged dead code: deleted obsolete name-keyed alert dismissal functions and two orphaned layout XML files.
- Converted all blocking network calls (call.execute()) to non-blocking, coroutine-friendly call.enqueue() wrappers across the weather repository, alert providers, and settings HTML fetches, freeing up IO threads and improving cancellation behavior.
- Implemented in-flight network request deduplication in WeatherRepository using a ConcurrentHashMap of Deferred values to prevent duplicate API calls when the app and widget sync simultaneously.
- Synchronized the system night-mode state immediately when switching boutique themes, preventing stale values-night resource resolution until the next app launch.

### Fixed & Improved

- Hardened the CAP-CP XML parser against XXE and OOM attacks by disabling DTD processing and enforcing a 5MB byte ceiling.
- Restricted in-app WebView navigation strictly to the weatherapplibre.ca allowlist; external links now launch in the system browser.
- Gated the test-alert injection menu behind BuildConfig.DEBUG to prevent end-user access in production builds.
- Replaced fragile string-matching for test alerts with a typed isTest boolean in the alert banner manager.
- Added a fail-fast guard for the MeteoGate API key to prevent silent EU alert fetch failures.
- Protected 4 Gson-serialized almanac classes with @Keep annotations to ensure survival through R8 minification.
- Documented the intentional release signing fallback (debug key) in the build script to prevent future CI/CD confusion.
- Corrected the legacy 2x2 widget receiver and manifest metadata to accurately reflect its true 2x1 layout dimensions.
- Fixed a UX quirk where the live header clock would stall during network fetches; the update heartbeat now survives timezone resolution delays.
- Verified and confirmed all display-layer array indexing is safely bounds-guarded and null-safe against truncated provider responses.
- Eliminated a redundant double-save and double-fetch cycle during location tab initialization.
- Added a 1e-9 epsilon tolerance to the alert polygon edge-matching algorithm, ensuring locations exactly on a polygon boundary (or within floating-point ULP noise) are correctly included, matching the inclusive semantics of circular alert zones.

## 0.7.0VC26

Released October 22, 2026

### Added

- Integrated the MeteoAlarm network for comprehensive European weather alerts, complete with system-level push notifications and strict opt-in consent enforcement.
- Added full-content inspection for cached weather data within the settings menu.
- Added visual preview images for all home screen widgets in the system widget picker.

### Changed

- Replaced the deprecated Environment Canada Atom feed with a modern Datamart directory scraper that directly parses CAP-CP XML, unifying the Canadian and international alert pipelines.
- Overhauled the alert state management engine to enforce strict geographic boundaries, eliminating cross-contamination between multi-region tabs and implementing coordinate-scoped dismissal tracking.
- Unified app iconography with a custom stroke-style design system and stabilized lunar calendar navigation controls.
- Redesigned the Solunar Activity page with collapsible daily forecasts and standardized expanded detail panels across all forecast views.
- Abbreviated long natural light phases in widgets to prevent text truncation.
- Modernized internal architecture and back-navigation handling for modern Android compatibility.

### Fixed & Improved

- Restored solar calculation precision by enforcing 64-bit coordinate serialization, resolving time offsets and missing azimuth angles in the daily forecast cards.
- Resolved a UI freeze when generating the 3-year lunar event map by implementing a versioned background cache.
- Restored hidden weather easter eggs (snowfall and heat mirage) to render prominently above all UI elements.

## 0.6.5VC25

Released October 20, 2026

### Added

- Widget Configuration Centralization: Removed the widget configuration popup from the home screen picker flow and centralized all widget management into a dedicated settings menu (Drawer > System > Widgets).
- Widget Theming & Opacity Control: Introduced full Boutique Theme Engine integration for widgets, allowing users to apply any of the app's bespoke themes (or follow the system/app theme). Added a highly visual Widget Opacity slider (1-100%, default 70%) with a live contrast preview cell, allowing precise translucency calibration against any home screen wallpaper.
- Boutique Theme Expansion: Added two new Boutique Themes: Frutiger Aero (Light) and Hardy Heron (Dark).

### Changed

- Astronomical Heuristics Refinement: Adjusted the Blue Hour astronomical window from -6° to -4° down to -8° to -4°, providing astrophotographers with a more accurate and extended deep cobalt sky window. Audited and verified the mathematical integrity of night visibility cloud cover interactions and true dark sky window calculations.
- Lunar Almanac Polish: Refined the Lunar Calendar to display dual viewing metrics: "Stellar" (favoring dark skies for deep-space observation) and "Selenic" (favoring illuminated moons for lunar observation). Streamlined the 3-year Special Lunar Events sheet by removing redundant "Next Phase" countdowns and suppressing special-event outline strokes for a cleaner list view.
- Share Intent & Polish: Modernized the "Share This Project" intent with updated Google Play Store and official website calls-to-action.

### Fixed & Improved

- System Default Theme Fidelity: Permanently resolved the legacy "System Default Theme" bug. The toggle now flawlessly tracks the device's true light/dark state using un-overridden system configuration resources, ensuring the UI and widgets perfectly mirror the OS polarity.
- Edge-to-Edge API 35+ Compliance: Re-established full Android 15 compliance by purging deprecated android:windowLightStatusBar XML attributes and relying exclusively on the programmatic WindowInsetsController for system bar contrast.
- 7-Day Forecast Localization & Cleanup: Resolved French localization bypasses for sky conditions and moon phase names in the 7-day forecast. Removed atmospheric lunar phenomena (halos, coronas, moonbows) from the daily forecast expanded cells, keeping them exclusively accessible within the dedicated Moon Phase & Cycle popup to reduce visual clutter.
- Hero Cell State Fix: Resolved a defect where the main hero weather cell was incorrectly pulling the hero weather state from a previously viewed location tab.
- Cache & Polish: Confirmed the default cache TTL correctly identifies 60 minutes and resolved minor widget caching bugs.

## 0.6.4VC24

Released October 17, 2026

### Changed

- Cache TTL Alignment: Reduced the default weather cache time-to-live from 120 minutes to 60 minutes, synchronizing it perfectly with the WorkManager polling interval and XML update period.

### Fixed & Improved

- Widget Clipping Fix: Tightened the vertical height budget across all three widget layouts (2x1, 4x1, 4x2) by reducing root padding to 4dp, shrinking margins to 2dp, and capping the 4x2 temperature height at 48dp, eliminating layout clipping on constrained third-party and OEM launchers like Niagara and Xiaomi.
- Widget Sync Invalidation Trigger: Bridged the cache-write to widget-read disconnect by adding an immediate invalidation trigger in the WeatherRepository. Whenever the main app successfully writes fresh data to the persistent cache, all active widget instances are now enumerated, synchronously rebuilt, and forced to redraw instantly, permanently eliminating the stale "--" temperature fallback state.

## 0.6.3VC23

Released October 16, 2026

### Changed

- Theme Engine Modularization: Extracted BoutiqueThemeEngine and ColorPalette into a standalone, portable Android Library module (theme-engine) for reuse across projects. The module exposes a single public surface via ThemeMode constants and getPalette(), with zero coupling to host-app business logic. Legacy Fire Engine installs continue to self-heal to the Dark theme via the host app's migration resolver.
- Widget Information Architecture Overhaul: Restructured all three widget footprints for clarity and consistency. Removed the redundant city name from all layouts (the selected tab pill already displays it). Sunrise/sunset now render universally as locale-neutral arrows (↑/↓) on all layouts. Moonrise/moonset moved to the right column on 4x1 and 4x2 with localized labels. The 4x2 middle timings row narrowed to Transit and Nadir only; the feature panel (Night Visibility, Solunar Activity, True Dark Sky) now expands to fill available height.
- 2x1 Widget Conversion: Converted the small widget from a 2x2 quadrant grid to a compact 2x1 two-column stack, removing the pill bar to fit within one-cell height grants on tight launchers. Left column carries the solar narrative (icon, sun arrows, condition, high/low); right column carries the lunar narrative (hero temperature, moon arrows, moon phase name, night context, illumination). Increased icon size to 32dp and temperature autosize ceiling to 30sp for improved visual presence.

### Fixed & Improved

- 4x1 Alignment Fix: Resolved horizontal centering drift on the 4x1 temperature by restructuring the content row into three equal-weight regions (left data, hero temp, right data), ensuring the temperature renders on the exact centerline across all launcher implementations.

## 0.6.2VC22

Released October 15, 2026

### Added

- Home Screen Widgets: Added 4x2, 4x1, and 2x2 widgets with on-widget location tab pills, tap-to-deep-link into the app, Material You dynamic theming, sunrise/sunset rows, active natural light period display, and optional Night Visibility / Solunar Activity lines.

### Changed

- Widget Efficiency: Cache-first background sync via WorkManager with an adjustable 60-minute TTL; widgets refresh immediately on in-app tab edits and on app launch; no GPS and no independent network polling.
- Edge-to-edge API 35+ Compliant: Removed deprecated status/navigation bar coloring and theme attributes; added theme-aware system bar icon contrast via SystemBarContrastHelper; full window inset coverage across all Activities and full-screen dialogs; purged legacy window flags and opt-outs.
- Reorganized Theme Page: Regrouped the picker into Light Themes (Light, Crema, Frost, Orange Grove, Terracotta) and Dark Themes (Dark, Aurora, Charcoal, Cobalt, Jade) with simplified display names in English and French.
- Removed Fire Engine Theme: Deleted with a self-healing migration that moves legacy installs to the Dark theme; all special-case branches purged from drawers, headers, dialogs, and night-mode mapping.
- Removed Syzygy: Badge, data flag, and strings removed from the Lunar Calendar as redundant (occurs at every New and Full Moon); the term remains documented in the Lunar Almanac glossary.

### Fixed & Improved

- French Localization Fixes: Externalized all remaining hardcoded English strings (weather conditions, moon phases, sub-tab and menu labels, natural light phases, night visibility and solunar labels, forecast model and theme descriptions); enforced French typography (space before colons); localized dropdown menu entries and dialog buttons.

## 0.6.1VC21

Released October 14, 2026

### Added

- Lunar Calendar UI Overhaul: Replaced bottom sheets with a compact, inline week-by-week layout (Sunday–Saturday) featuring inline cell expansion for exhaustive lunar details.
- Long-Term Caching: Added a 3-year forward-looking lunar event cache generator with a progress bar and warning dialog, enabling instant loading of the "Special Lunar Events" filter.
- Atmospheric Phenomena Heuristics: Integrated probability calculations for Lunar Moonbows, Halos, Coronas, and Parselenes, now displayed in the main Moon Phase popup and 7-day forecast expanded views (including explicit "Unlikely" messaging when conditions are unfavorable).
- Enhanced Event Badging: Added dedicated badges for Penumbral, Partial, and Total eclipses, as well as Micromoons and Syzygy.

### Changed

- Performance Optimization: Implemented a 30ms debounce delay combined with user-configurable volume scroll speeds to prevent CPU lag during rapid date cycling.
- Vector Icon Correction: Swapped and corrected the path data for ic_moon_new.xml and ic_moon_full.xml to accurately represent their respective lunar phases.
- Theming & Navigation Fixes: Replaced the native DatePickerDialog with MaterialDatePicker to ensure instant, dynamic theme color updates without requiring an app restart. Removed redundant calendar navigation buttons.
- Settings Cleanup: Resolved the duplicate "Speed 1" entry in the Volume Key Date Cycling settings, enforcing a strict 1–7 sequence with improved, localized descriptions.
- Date Formatting: Ensured the year is explicitly displayed in the Special Events view to prevent ambiguity across the 3-year forecast range.

### Fixed & Improved

- Highlighting Parity: Fixed the "Today" cell highlighting in the Lunar Calendar to use solid, opaque colors, perfectly matching the visual rendering of the 7-day and hourly forecasts.
- Fixed Syzygy badge contrast for universal theme visibility.
- Mathematical Verification: Audited and confirmed the Blood Moon (Total Lunar Eclipse) calculation logic strictly adheres to Jean Meeus Chapter 55 standards (umbralMagnitude >= 1.0).

## 0.6.0VC20

Released October 13, 2026

### Added

- Published the complete application source code under the GNU GPLv3 license, ensuring long-term transparency and privacy guarantees.
- Added a "Cached Data" inspector in settings to view all locally stored weather files and clear the cache with one tap.
- Tapping the main weather hero card now displays a popup showing the exact time the forecast was cached and the active model source.
- Added an in-app Diagnostic Logs screen and internal event logger for advanced troubleshooting and support.
- Added a one-tap "Delete local app data" control in settings for a complete reset of app preferences.

### Changed

- Completely overhauled the solar and lunar calculation engines (17-module remediation). Integrated official Espenak/Meeus Delta T polynomials and Meeus Chapter 49 quarter-phase corrections for almanac-grade accuracy.
- Upgraded topocentric math and eradicated negative-epoch bugs, ensuring flawless calculations at the poles and for dates prior to 1970.
- Rebuilt the solar timeline engine to dynamically handle polar latitudes (Midnight Sun and Polar Night) without UI placeholders.
- Expanded the automated test suite to 140 tests to guarantee mathematical rigor and long-term numerical stability.
- Unified all in-app popups and dialogs with 16dp rounded corners and full BoutiqueThemeEngine color integration.
- Reorganized the System settings menu alphabetically and moved "Menu Organization" to the top level for easier access.
- minSdk changed; 32 -> 33.
- Renamed the mislabeled System screen cell and settings header from "7-Day Forecast Placement" to "Location Tabs"; the genuine 7-day placement control remains exclusively in Menu Organization.
- Removed the Default Location cell from Drawer > System; underlying preference logic and remaining entry points untouched.
- 7-day forecast now displays wind direction alongside wind speed via the shared UnitUtils formatter ("X km/h D" / "X mph D" in both unit systems).
- Location search dialog text now bound programmatically to BoutiqueThemeEngine palette tokens, restoring legibility across all dark themes.

### Fixed & Improved

- Corrected atmospheric refraction physics and integrated exact geometric horizon dip for high-altitude sunrise/sunset times, eliminating multi-minute errors.
- Fixed the Alert Log to correctly retain and display test alerts and historical CAP entries without background pruning.
- Fixed full-screen dialog layouts to properly respect the system status bar area.

## 0.5.2VC18

Released October 8, 2026

### Added

- Comprehensive localization infrastructure and externalized all user-facing strings to prepare for multi-language support.
- In-app User Manual accessible from the main navigation drawer and Info screen.

### Changed

- R8 code shrinking, obfuscation, and resource optimization enabled for release builds to improve security and performance.

## 0.5.1VC17

Released October 8, 2026

### Added

- Option to move the 7-day forecast into the drop-down menu.
- Toggle to choose whether the 7-day forecast appears in the menu or inline below Current Weather and Hourly Forecast.
- Menu Organization screen for reordering drop-down menu pages by dragging.
- Ability to set the default page shown on launch.
- Ability to enable or disable individual pages in the drop-down menu.

### Fixed & Improved

- Current Weather title now displays correctly on launch.
- Fixed when the 7-day forecast is displayed.
- Corrected the True Dark Sky window icons.
- Night Visibility Forecast now highlights the current stage of the night.

## 0.5.0VC16

Released October 7, 2026

### Added

- True Dark Sky, Night Visibility, and Solunar Activity forecasts.

## 0.4.8VC15

Released October 7, 2026

### Added

- Alert log history.

### Fixed & Improved

- Cleaned and hardened the compilation test suite.

## 0.4.7VC14

Released October 6, 2026

### Added

- "Feels like" temperature.
- Long-press on a location tab to open the location chooser.

### Changed

- Initial startup no longer requests a location full-screen.
- Menu layout refreshed.

### Fixed & Improved

- Text alignment in main page cells.
- Back button now returns to the main weather view.
- Repeated notification permission prompts on every update.
- Alignment in the 7-day forecast.

## 0.4.6VC13

Released October 3, 2026

### Changed

- Audited the legacy CAP notification system.

### Fixed & Improved

- Fixed in-app CAP notifications.
- System CAP notifications are now preserved.
- Fixed the About, Privacy Policy, Roadmap, and Support links.

## 0.4.5VC12

Released October 1, 2026

### Changed

- Natural light cell highlighting changed to show all current states.

### Fixed & Improved

- Fixed natural light time bands.
- Fixed opt-in notifications and weather alerts.
