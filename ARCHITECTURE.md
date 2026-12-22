# Architecture — WeatherAPP Libre
Privacy-first, ad-free Android weather + astronomy app (Kotlin, GPLv3, public beta on Play): manual location tabs, selectable forecast models, official ECCC/MeteoAlarm alerts, on-device Meeus-grade solar/lunar tools, home-screen widgets. No GPS permission, no accounts, no ad/analytics SDKs.

*Last verified against repo: v0.9.0 (VC31), structure read 2026-11-03 and re-audited 2026-11-12 at bec248f; alerts, backup and website parts updated 2026-12-14 (milestone R1); R3.2, R3.8, R3.9, R3.14 swept in on 2026-12-15 (2785bca). Claim tags: **[V]** verified by a command or test; **[U]** unverified; **[F]** known false or violated today, with its fix scheduled in ACTION_PLAN.md. An untagged line is a structural description read from the repo; if the repo disagrees, the repo wins. No astronomy accuracy claim is [V] until a golden test earns it (AGENTS.md rules 23-24).*

## Modules & build
| Module | Path | Responsibility | Depends on |
|---|---|---|---|
| `:app` | app/ | All app code, XML+ViewBinding UI, workers, unit tests | :theme-engine |
| `:theme-engine` | theme-engine/ | Portable palette module (3 files) | none |
Build: AGP 9.4.1, Gradle 9.6.0, version catalog (gradle/libs.versions.toml), compileSdk/targetSdk 37, minSdk 33, Java 11 in both modules, R8 + shrinkResources on release.
Build gate: `verifyEdgeToEdge` task (app/build.gradle.kts) scans src/main for forbidden deprecated window APIs; never bypass or weaken it. **[V]** It is wired to `preBuild`, so every build runs it, `bundleRelease` (the Play artifact) and the unit tests included (R1.4, shown by dry runs).
Release signing: falls back to the debug key when keystore properties are absent (intentional, documented in app/build.gradle.kts; such builds cannot go to Play).
Runtime deps: appcompat, material, constraintlayout, activity-ktx, core-ktx, OkHttp, Gson, Retrofit (+gson converter), swiperefreshlayout, WorkManager, coroutines, play-app-update-ktx. Debug: LeakCanary. Tests: JUnit4, Robolectric, work-testing, xmlpull/xpp3/kxml2.

## Source tree — :app (com.weatherapp.libre), grouped by role
root/ managers: MainActivity (thin host: wiring+intents only), WeatherDisplayManager, AstronomyDisplayManager, HourlyDisplayManager, SettingsDialogManager (~2,300 lines: owns every settings screen), LocationDialogManager, ThemeManager, DarkSkyManager, NightVisibilityManager, SolunarManager, CacheInspector, AppUpdateManager, EasterEggManager.
root/ data & prefs: WeatherRepository (Open-Meteo OkHttp+Gson, model routing, in-flight request dedup, disk cache capped at 50 entries FIFO), LocationPreferences (SharedPreferences facade: settings, tabs as Double raw-bits, cache JSON blobs; process-wide synchronized lock), WidgetPreferences, WeatherModels, AstronomicalModels, HourlyMapper, WeatherCodeUtils, UnitUtils, UrlConfig (all remote URLs), SolarPhaseDetail.
root/ RecyclerView adapters: DayForecast, HourlyForecast, LocationSearch, MenuOrganization, MetricGrid, DarkSkyWindow, NightVisibilityPeriod, SolarEvent, SolarPhase, SolunarDay.
root/ widgets: WidgetSyncWorker (60-min periodic, CONNECTED + battery-not-low constraints, redraw helpers), WeatherWidgetProvider.kt (BaseWeatherWidgetProvider + open WeatherWidgetProvider + 4x2/4x1/2x1 subclasses).
root/ views & helpers: SnowflakeView + HeatShimmerView (easter-egg overlays), ExpandCollapseHelper, SystemBarContrastHelper (central edge-to-edge + 4-side insets for dialogs; small floating dialogs bypass it).
alerts/ pipeline: workers/AlertSyncWorker (15-min, consent-gated), routing/AlertProviderRouter, providers/AlertProvider + EcccProvider (Datamart CAP-CP scrape) + EcccDatamart (which folders hold a province's alerts; pure functions) + EcccFolderMemo (R3.13b **[V]**: hour folders that ended over 2 h ago are remembered 4 h in `cacheDir/eccc/hour_folders.json`; ECCC files warnings up to 21 min after the hour, measured over 540 folders) + MeteoAlarmProvider + meteoalarm/MeteoGateClient (Retrofit) + MeteoGateModels, cache/GlobalAlertCache, models/UnifiedAlert + CapModels + AlertFetchResult, CapXmlParser (DTD disabled, 5 MB ceiling), AlertMatcher (polygon/circle, 1e-9 edge epsilon), AlertNotificationHelper, AlertBannerManager, AlertConsentDialog, utils/CountryCodeMapper + CountryCodeResolver, AlertLogRepository (Mutex-guarded) + AlertLogEntry, GlobalAlertTestHarness (debug-only menu, typed isTest flag).
lunar/ PROTECTED Meeus math. Moon position **[V]** (LunarPosition + LunarPeriodicTerms = full Tables 47.A/47.B; `MoonTableGoldenTest`, `MeeusMoonGoldenTest`, `JplHorizonsGoldenTest`: within 6″ of JPL Horizons at 15 dates). Moon phases **[V]** (MoonPhaseCalculator + MoonPhaseTerms = Meeus ch. 49; `MoonPhaseGoldenTest`, `MoonPhaseTableGoldenTest`: 100 USNO phases within 60 s). Rise/set and eclipses: see ACTION_PLAN R2. Files: AstroTime, AstronomyMath, AtmosphericRefraction, DeltaT (Espenak polynomials), LunarCalculator, LunarDataTypes, LunarEclipseCalculator, LunarPosition, MoonPhaseCalculator, MoonRiseSetCalculator, Observer, SolarPosition, TopocentricConverter.
solar/ PROTECTED math. Rise and set **[V]** follow the almanac definition at sea level (Sun: true altitude -0.8333°; Moon: -(34′ + semidiameter); no horizon dip; `UsnoRiseSetGoldenTest`: 109 USNO times within 60 s). Evenings that end after midnight: ACTION_PLAN R2.12. Files: SolarPositionEngine, SolarRiseSetSolver, SolarLightingEngine (twilight/golden/blue), SolarDataTypes, Observer.
almanac/: MoonAlmanacManager, LunarCalendarManager, LunarDayAdapter, LunarCacheManager (3-yr event cache), CalendarIntentHelper. Gson-serialized almanac classes carry @Keep.

## theme-engine (portable; zero app coupling)
ThemeMode (int-constant modes), ColorPalette (typed tokens), BoutiqueThemeEngine (getPalette(mode), luminance-derived contrast). Public surface = ThemeMode + getPalette only.

## Manifest components
Activity: .MainActivity (only Activity). Receivers: .WeatherWidgetProvider4x2 / 4x1 / 2x1 (exported=true, custom ACTION_WIDGET_SWITCH_TAB; receivers validate widget ID ownership and tab-index bounds). No services, no AlarmManager; WorkManager only.
Permissions: INTERNET, POST_NOTIFICATIONS, SET_ALARM only.
Backup: allowBackup=true. **[V]** `backup_rules.xml` and `data_extraction_rules.xml` (Android 12+, cloud backup and device transfer) exclude the whole preferences folder, each preferences file by name, and the WebView storage folder `app_webview`. `BackupRulesTest` reads the file names from the code and fails when a list misses one or names one that does not exist (R1.2). So nothing is restored on a new phone, alert consent included.

## Layouts & resources (res/)
layout/: activity_main.xml (composition root: <include> tags only) + 15 section_*.xml decomposed sections.
layout/: 16 item_*.xml + view_day_cell.xml = RecyclerView cells matching the adapters above.
layout/: 19 dialog_*.xml = every settings/info screen is a fullscreen Dialog (no extra Activities, no bottom sheets) + nav_header_settings.xml.
layout/: widget_layout_2x1/4x1/4x2.xml (RemoteViews).
xml/: widget_info_2x1/4x1/4x2; backup_rules.xml; data_extraction_rules.xml.
values/: strings.xml + values-fr/strings.xml (French typography enforced); values-night/ for night overrides.

## Assets & tests
assets/cap_fixtures/: 6 CAP XML (tornado warning/update/cancel, thunderstorm, winter storm, special statement) — drive reconcile tests and the debug harness.
assets/meteoalarm_fixtures/: 3 MeteoGate JSON (red wind, orange rain, yellow frost).
app/src/test/: over 690 unit tests **[V]** on 2026-12-21 (232 at v0.8.2, 243 after R0, 365 after R1) mirroring packages (root, alerts, alerts/workers, lunar, solar, almanac, rails). A falling count is a defect.
rails/ (test package, R0.2) **[V]**: RepoRoot, ProtectedManifest, SizeBaseline and their tests. `ProtectedPathsTest` compares SHA-256 of every file under lunar/, solar/ and any `golden/` directory with `config/protected.sha256` (18 files today); `SizeRatchetTest` compares file sizes with `config/size-baseline.txt` (7 main files over 500 lines; the numbers may only fall); `BackupRulesTest` (R1.2) checks the backup rules against the code; `WebsitePrivacyTest` (R1.3) fails when a root `*.html` page loads anything from another host; `RailsComparerTest` (9 tests) proves both comparers fire on fake mismatches; `LogPrivacyTest` (R3.14) fails when a log call in main code prints a coordinate, a place name, or a URL, key or location/alert object; `NoBottomSheetTest` (R3.9) fails on any bottom sheet in main code or resources. `app/build.gradle.kts` declares both config files (`railsConfig`) and the root HTML pages (`websitePages`) as inputs of every Test task, proven by controlled changes.
src/test/resources/eccc/: real CAP files from the ECCC Datamart with a README giving their source addresses. Never edit them.
Known debt: two same-named SolarLightingEngineTest classes (test root and test solar/) — merge pending. CI: `.github/workflows/ci.yml` builds, tests and runs R8 on every push to `main` and on pull requests (R4.6). `golden/` tests measure the astronomy against published values since R2.1; the UI managers have no tests (CODE_AUDIT L13). Every remaining item is in ACTION_PLAN.md.

## Root & website
Gradle: settings.gradle.kts, root build.gradle.kts, app/build.gradle.kts, theme-engine/build.gradle.kts, gradle/libs.versions.toml, app/proguard-rules.pro, app/src/main/keepRules/rules.keep.
Website at repo root = weatherapplibre.ca (CNAME). The app shows seven of the pages from bundled markdown (`assets/pages/*.md`, `pages/InfoPageScreen` + `MarkdownRenderer`), without a WebView or the network (R3.12, **[V]**; `InfoPageSyncTest` fails when a website heading or link is missing there); external links open in system browser: index, about, almanac, changelog, licenses, privacypolicy, roadmap, support, usermanual, template.html. changelog.txt is the plain-text changelog source. docs/extensions.md = unimplemented draft schema v1.

## Data flow
Forecast: manager → WeatherRepository → Open-Meteo (api, ensemble-api, air-quality-api, geocoding-api) → SharedPreferences JSON cache → widgets draw cache-only.
Alerts: AlertSyncWorker → router → EcccProvider (dd.weather.gc.ca) | MeteoAlarmProvider (api.meteogate.eu) → GlobalAlertCache → banner + notification (opt-in).
Astronomy: pure on-device compute from lat/lon/elev + ZoneId; UTC Instants throughout. Measured accuracy **[V]**: Sun and Moon positions within 21″ and 6″ of JPL Horizons, phases within 60 s and rise and set within 60 s of the U.S. Naval Observatory (`golden/` tests). Open: eclipse contacts (up to 4 min, R2.6) and evenings that end after local midnight (R2.12).

## Key decisions
Locations manual; alerts strictly opt-in (ALERT_CONSENT_OPT_IN); zero synthetic alerts in release builds.
No DI, no Compose, no ViewModel/StateFlow: ViewBinding + manager classes mutate views directly.
Network calls use non-blocking enqueue() wrappers (no call.execute()).
Secrets via local.properties → BuildConfig (METEOGATE_API_KEY); never committed. Missing key → a fetch for a European location returns Failure; every other location still syncs, and the unit tests pass without a key (R1.4, R3.14, **[V]**). The key is sent only over https to api.meteogate.eu, by a network interceptor, so never along a redirect (R3.14, **[V]**). MeteoAlarm warning details are kept in memory for 3 h (R3.8).
GPLv3 + trademark reservation (NOTICE). Open decision: play-app-update-ktx blocks F-Droid eligibility.

## Conventions the agent keeps getting wrong
A display or UI problem is never fixed by changing a formula in lunar/ or solar/ (AGENTS.md rule 23): stop and report. The 2026-11-12 audit did find real defects in the math itself (ASTRONOMY_AUDIT); they are fixed only in an UNLOCK gate with golden tests (ACTION_PLAN R2). Precision bugs also arise in the data layer: Float coordinates caused a 5-min sunrise error.
Coordinates/elevation Double end-to-end (putDouble/getDouble raw long bits); Float truncation caused a 5-min sunrise error. `SavedPlaceStore` keeps the default and last-used places as Double raw bits with all their fields, and still writes the old Float keys for older versions; when a Float disagrees with its Double, an older version saved last and the Floats win (R3.7, **[V]**).
Alert providers return typed Failure (AlertFetchResult), never emptyList() on error — empty wipes the cache.
CAP expires may carry offsets (+02:00): OffsetDateTime.parse, not Instant.parse.
Expiry (R3.2, **[V]**): the cache returns only alerts active now; a notification is posted with a timeout at its alert's expiry (an expired one is not posted); before each fetch the sync removes expired alerts and cancels their notifications; one lock guards every read-merge-write of `GlobalAlertCache`. Alert chains: providers re-return the full 24-h CAP history every sync. GlobalAlertCache.reconcile() groups messages into chains (union-find over id + references), keeps the latest-sent winner, drops chains whose winner is a Cancel, and carries a stable chainKey. The worker notifies only net-new reconciled alerts; one notification per chain+location (AlertNotificationHelper.notificationIdFor); Updates replace silently unless severity rises; vanished chains cancel their notification. Never diff against the raw provider list. The banner reads the cache again 1 s after the next expiry (R3.15). After a sync, `StaleAlertCleanup` removes the cache entries of places that are no longer tabs and cancels the alert notifications that nothing backs, unless a place failed and has no readable entry (R3.15, **[V]**). The first sync after a restart of the phone (`Settings.Global.BOOT_COUNT`, key `alert_notifications_boot_count`) posts the cached active alerts again, silently (`RestartNotifications`, R3.18, **[V]**).
Dismissals coordinate-scoped (app_alert_dismissed_<lat>_<lon>_<id>); test alert IDs timestamped.
ECCC Datamart (checked live 2026-12-15, R1.6): `https://dd.weather.gc.ca/{YYYYMMDD}/WXO-DD/alerts/cap/{YYYYMMDD}/{folder}/{hh}/*.cap`, 24-h lookback over today and yesterday in UTC. `/today/` holds only the current UTC day, so it is not used. `{folder}` is the responsible office: ON→CWTO, QC→CWUL then CWTO (Gatineau) and CWHX (Îles-de-la-Madeleine), SK+MB→CWWG, AB→CWWG then CWEG, BC+YT→CWVR, NT+NU→CWNT, NS+NB+PE→CWHX, NL→CWHX then CYQX; and for everyone also `LAND`, where ECCC files tornado warnings, severe thunderstorm warnings and tsunami alerts; of those, only files coded for a province that is not a neighbour are skipped. A Canadian location whose province is not recognized reads every office.
ECCC messages (R1.7): one CAP file can hold several info blocks for different areas, with different severity; a block with responseType AllClear and urgency Past means "ended". AlertMatcher returns the best block for the location (active before ended, then the most severe), and an ended block becomes msgType "Cancel", which clears the chain. A file that does not parse is not memoized.
ECCC errors: 404 means nothing was filed. Any other failure with no alert found returns Failure, never an empty Success; with an alert found, Success with the memoized alerts of that location added, so that a known ending still counts. A Success merges into the cache and never wipes it. When every location fails the worker retries once, then waits for the next regular run.
The ECCC memo key is `eccc_memo_{office}_{lat}_{lon}_{file}`, so each location has its own verdict (R1.1); entries expire after 48 h.
Strings externalized EN+FR with French typography (space before :;!?»); formatting only via UnitUtils/WeatherCodeUtils.
Colors only from theme-engine palette tokens; no hex in views/adapters/drawables.
Edge-to-edge: full-screen dialogs go through SystemBarContrastHelper; small floating dialogs must NOT (0.8.1 regression). SystemBarContrastHelper pads the dialog's decorView by the system-bar insets; never add a second systemBars padding listener on a dialog's content root (that doubled the top band on Data Cache / Cache Inspector / Alert Log until 0.8.2).
Forecast label columns (item_day_forecast 88dp, item_hourly_row time 72dp) are fixed-width for row alignment and use maxLines=1 + uniform autosize; keep that pattern for any new fixed label column.
Shell commands run from the project root with relative paths; built-in IDE file tools may use absolute paths inside the project (see AGENTS.md TOOLING).

## Do not touch
**PROTECTED** (AGENTS.md rule 23; the Coder edits these only in a gate whose prompt carries an `UNLOCK:` line): `app/src/main/java/com/weatherapp/libre/lunar/`, `app/src/main/java/com/weatherapp/libre/solar/`, any `golden/` test directory, and `config/protected.sha256` (the last two exist since gate R0.2; `ProtectedPathsTest` fails on any change, **[V]**). Protected means the Coder must not edit it. It does **not** mean correct: the earlier label "verified ≤1 min / ≤1° vs official sources" is withdrawn (it had no test behind it; ASTRONOMY_AUDIT_2026-11-12.md).
verifyEdgeToEdge build gate (do not disable or loosen; wiring it to more tasks is allowed).
local.properties, keystores, app/release/ binaries: never commit, and the Coder never opens them (cloud model; AGENTS.md rule 13).
Root `*.html` pages are the live website AND the in-app info pages. They load nothing from another host (`WebsitePrivacyTest`, **[V]**, R1.3; Statcounter was removed on 2026-12-14). Their wording is public: Adam sees it before it is pushed.
