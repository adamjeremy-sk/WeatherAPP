# ACTION_PLAN — WeatherAPP Libre
Maintained by the Orchestrator. What is open, in order of priority; an item is skipped only by Adam's decision, written in HANDOFF.md §2. **R0 to R7 are closed**, 0.11.0 (VC34) came out on 2026-12-28. Their items, findings and decisions D1 to D11, in full: `docs/archive/ACTION_PLAN_R0-R7.md`; what was learned: `docs/milestones/R<n>-review.md`. A gate or finding id (R3.7, N-60, C-H1, A-L5) that is not here is there.

## How to read this
- **Milestones** (`R8`) hold gates (`R8.1`). Each gate follows AI_ONBOARDING §2: Step 0 audit, steps, evidence files, "Prompt doubts", fix loops inside the gate, then one commit and push. Each milestone ends with a review before the next starts.
- **Kind**: `CODE` (a Coder subagent edits code), `DOCS` (the Orchestrator edits documents), `DECISION` (Adam decides first), `CHECK` (Adam checks on a device), `TEST`, `IDEA`.
- **Risk**: `LOW`; `ORD` ordinary; `HIGH` = HIGH-STAKES (adds a cold second review, AI_ONBOARDING §1); `UNLOCK` = edits a PROTECTED path, so the prompt carries an UNLOCK line.
- **Finding ids** `N-…` are numbered on; the next free one is **N-101**.
- **Done when** = the evidence that closes the gate. A defect gate shows a red run first, then the fix, then a green run. The test count never falls.
- Status: ☐ open · ▶ in progress · ☑ done.

## R9 — Version 1.0.0 (VC35), Adam, 2026-12-28
Released on 2026-12-28; its review is not held yet. It ended the beta and still uses Open-Meteo. Not in it: turning the globe with a finger and the layout for tablets (both postponed).

| ID | Task | Kind / Risk | Done when | Status |
|---|---|---|---|---|
| R9.1 | **N-88** All sections closed at a fresh start; a saved "7 days" of version 34 is reset once; other choices stay; VC35 | CODE / HIGH, small | `docs/milestones/R9.1-prompt.md` | ☑ second reader PASS |
| R9.2 | **N-89** Charts in slices: all requests at once, Environment Canada first in Canada, backup at 3 s, given up at 20 s, 42 s in all, a bar that moves with every answer; "30-year average" instead of "normal" | CODE / ORD, large | `docs/milestones/R9.2-prompt.md` | ☑ full suite passed on Adam's computer |
| R9.3 | Public wording without "beta" (`docs/milestones/release-1.0.0-draft1.md`), listing in nine versions, new pictures of the charts (the old ones say "Normal values") | DOCS | Adam's yes | ☑ words; pictures only when Adam wants them |
| R9.4 | Phone test, then the release | CHECK | Adam | ☑ 2026-12-28; live on Google Play |

## R10 — Version 1.1.0: Adam's list of 2026-12-30 (nothing built)
Adam, 21:09 and 21:32: all of this and N-91 are 1.1.0, the next release. Order: N-92; N-99 (added on 2027-01-01, its place proposed); the globe (N-90, N-94); the themes and the Orrery (N-93); N-95; the notices (N-97, N-96). The server is only prepared here (R8): tried in a QEMU machine until its recipe is complete. The app changes over to it in 1.1.1.

| ID | Task | Kind / Risk | Done when | Status |
|---|---|---|---|---|
| next | **N-92** Choosing a theme must not send the user back to the top of the list. Seen in the code: the card closes the screen and `showThemeSettingsScreen` opens a new one (`ThemeManager.kt`) | CODE / LOW | Choose the last theme: the list stays where it was, with and without a night-mode rebuild | ☐ |
| next | **N-99** (Adam, 2027-01-01) Charts, Month: the left and right arrows move when the name of the month changes; they need a fixed place of their own. Seen in the code: in `chart_month.xml` they stand in a `ChipGroup` right after `tvMonthName`, so they follow its width and drop below it when it is long. Decided (Adam, 2027-01-01): the arrows fixed at the right edge of the column, the name takes the room that is left and wraps there | CODE / LOW | Red, then green: both arrows keep the same place through all 12 months, in the longest language and at large text; phone test | ☐ |
| later | **N-93** A daily random theme, with the **Orrery** (name: Adam, 2026-12-30 21:02; what was agreed stands below this table) | CODE / ORD, large (new preference keys: plan first, AGENTS rule 10) | Plan with Adam's yes, then tests and phone test | ☐ agreed, not planned |
| later | **N-90** Turn the globe with a finger, north stays up; a flick gives a satisfying spin; perhaps the Sun and Moon pull away from the Earth the faster it spins. The Sun's colours stay tied to the place (`SkyPathPainter`, `SunPicture` use the view). Was postponed on 2026-12-28 | CODE / ORD | Phone test for stutter; the page still scrolls | ☐ |
| later | **N-94** Two-finger zoom on the globe (none today). Open: how far the map's detail allows | CODE / ORD | Phone test | ☐ question |
| later | **N-95** Play the day over 36 hours from now, as today but 12 hours longer (`DayPlayer.DAY_MINUTES`, `PLAY_MILLIS`). Proposed: the same pace, so 30 s; days after tomorrow must be named rightly | CODE / ORD | Tests past the second midnight; phone test | ☐ |
| later | **N-96** A notification when the temperature goes above or below a chosen value, perhaps per tab. Proposed: per tab a high and a low, both off to start, on one screen with N-97 | CODE / ORD (new preference keys: plan first, AGENTS rule 10) | Plan with Adam's yes, then tests and phone test | ☐ |
| later | **N-97** Choose which tabs send weather alerts (today one switch, and every tab's place is checked) | CODE / HIGH (alerts; new preference keys) | Plan with Adam's yes, then tests and phone test | ☐ |
| next | **N-98** Tests in several processes: in `app/build.gradle.kts`, `tasks.withType<Test>`: `maxParallelForks = providers.gradleProperty("testForks").map { it.toInt() }.getOrElse(1)`; Adam's computer sets `testForks=12` in its own `~/.gradle/gradle.properties`, the virtual machine too | TEST / LOW | The same number of tests with 1, 2 and 12 | ▶ in the build file since 2026-12-31; 8 processes run all 2,465 tests in about 4 minutes, 12 need more than the 20 GB of the virtual machine. Not compared with 1 and 2 |

**N-93, as agreed (2026-12-30, 20:40 to 21:02)**
- A setting, off to start. On the first opening of a day it picks two themes: a light one (the Sun's) for the day and a dark one (the Moon's) for the night, changing at sunrise and sunset.
- The Orrery: a switch under that setting, on when the setting is turned on; off, the themes still change, without the show.
- The show: the camera swings up to look down on the pole, almost straight down with a slight tilt; 12 pockets (6 light, 6 dark, alternating, in their themes' colours) ring the globe; the globe spins; the Sun and the Moon run on their paths and drop into pockets, lift out and glide back to where they truly are; the camera swings back to the place. About 4 s, a tap skips it, none with reduced motion, the forecast loads underneath. No numbers, chips or red and black: it must not look like gambling.
- Seen in the code: centring on a pole and a smooth turn between two views exist (`GlobeOrientation`, `GlobeTurn`); from straight above neither body can be hidden (they go at 1.36 radii). The Sun's colour comes from the camera angle and must be tied to the place. A change between light and dark rebuilds the screen: solve this first.
- A place in the southern hemisphere looks down on the South Pole (Adam, 21:09). Open for the plan: what widgets and "system default" do.

## Postponed, and small leftovers
| ID | Task | Kind / Risk | Done when | Status |
|---|---|---|---|---|
| R7.13 | **N-83** (Adam, 2026-12-27 17:12) A layout for tablets and unfolded phones, from 600 dp of width: the globe on the left, the sections on the right. Folding and unfolding keeps the place, the open section and the scroll; nothing important lies on the hinge | CODE / ORD | Pictures at 600, 840 and 1280 dp, square and 4:3, in both directions; folded to unfolded and back in a test | ☐ postponed, after 1.0.0 (Adam, 2026-12-28 20:46); its rules stand in `docs/milestones/R7.8-prompt.md` |
| next | **N-91** Canadian English in what is there already: "color", "behavior", "favors", "license" as a noun in the app's strings, the pages and the website (proper names stay) | DOCS / LOW | A search finds none | ☐ with the next version |
| later | **N-84** Unused files of the old main page (`MetricGridAdapter.kt` and its layouts, `day_cell_height_placeholder`) | CODE / LOW | A build without them | ☐ |
| later | **N-85** The lunar calendar's week begins on Sunday for everybody (`AstronomyDisplayManager`); the charts follow the phone's region | CODE / LOW | Test in two regions | ☐ |
| later | **N-100** (Adam, 2027-01-01: for further discussion, nothing decided) Rain radar. Tried live that day, no key: Environment Canada `geo.weather.gc.ca/geomet`, WMS layers `RADAR_1KM_RRAI`, `RADAR_1KM_RSNO`, `Radar_1km_SfcPrecipType`, every 6 minutes, 3 hours back, 1 km, the U.S. is in the picture too; NOAA `opengeo.ncep.noaa.gov`, layer `conus_bref_qcd`, about every 2 minutes, 2 hours back. Europe: EUMETNET OPERA, CC BY 4.0, 5 minutes, 1 km, only raw files found (HDF5, GeoTIFF), so it needs the server. RainViewer: free only for personal and educational use. Proposed: a closed row "Radar" with a flat map, Canada and the U.S. first, after 1.1.1; or on the globe, after N-94. Open: close map or globe; Environment Canada's usage policy for many phones (page not read); privacy policy; is the map data detailed enough | IDEA | Adam decides | ☐ question |
| later | **N-86** The name of CMA-GFS takes two lines in the list of models | IDEA | | ☐ |
| later | **N-87** With large letters a day's record mark is left out where its number needs the place; the day's words still have it | IDEA | | ☐ |

## R8 — The server: prepared with 1.1.0, in use from 1.1.1 (off Open-Meteo's service)
**Adam, 2026-12-30 21:32:** 1.1.1 comes when his server gear is set up, about the middle of January 2027. Open-Meteo stays as it is until then, and no letter goes to them. The rehearsal in QEMU needs a processor model with AVX2 (with KVM, `-cpu host`).
**Adam, 2026-12-30 20:34: a server hosted at home, as soon as he has his network gear.** This replaces "directly from the sources" and "no server of our own" below: the server is to run Open-Meteo's open-source code (commercial self-hosting allowed, the data is CC BY 4.0). R8.1 stays useful; R8.3 is to be written for the server. To settle there: the ensemble model (GEFS) is not in Open-Meteo's public data; its city search data is for non-commercial use only; whether past model runs are available (the forecast check chart); the privacy policy and Google's Data safety form (the server receives places); uptime; the server apart from any machine where agents work, and no signing keys on that computer.

Before that (Adam, 2026-12-27 16:47):
"0.11.0 will build around open-meteo, and 0.12.0 will build around dropping open-meteo and going directly to the sources." No server of our own. 0.11.0 is out since 2026-12-28; nothing is built before R8.3 has his yes.

| ID | Task | Kind / Risk | Done when | Status |
|---|---|---|---|---|
| R8.1 | **N-80** Research: which service gives what, for where, under which terms; tried live | DOCS | Every piece of the app has a source or a decision | ▶ three rounds: `docs/sources/national-services-2026-12-27/README.md`, with the open questions |
| R8.3 | Recipe of the server, rehearsed (what is known and when it is done: `docs/sources/home-server-2026-12-30/README.md`); then the plan of 1.1.1 with its gates | DOCS | Adam's yes | ☐ after R8.1 |

For the 30-year averages NASA POWER was tried on 2026-12-28 with the check of R7.9 F1 (Regina, 1981 to 2010, moved to the station): 0.9° off on average and 2.11° at most; the archive in use 0.6° and 1.57°. The limit is 2.0° in each value, so it fails as it is. `swob-realtime` of Environment Canada gives the hours of today for Canada (R9.2).

## Open with Adam (none blocks)
- GEFS on our own server: fetch it from NOAA ourselves, or drop it from the app (asked 2026-12-30, to decide during the rehearsal).
- The review of R9 is not held yet (AI_ONBOARDING §2.7).
- Open-Meteo's terms for an app that is sold: its free service is for non-commercial use. Left as it is until 1.1.1, no letter (Adam, 2026-12-30).
- F-Droid: `play-app-update-ktx` stands in the way.
- Ideas without a gate: twilight around noon in the polar night (N-29), extensions (`docs/extensions.md`), and what the public roadmap names: meteor showers, aurora, warnings for Australia.

## Standing rules while this plan runs
- One milestone at a time; a review before the next (AI_ONBOARDING §2.7).
- New findings go into this file with an id and a priority; they are never carried as loose notes (AGENTS.md rule 17).
- The test count never falls. A golden tolerance is never loosened to pass (AGENTS.md rule 24).
- The Coder never touches PROTECTED paths without an UNLOCK line (AGENTS.md rule 23). A UI problem never changes a formula.
- Every ARCHITECTURE.md claim carries [V], [U] or [F]; an [F] has a gate here.
