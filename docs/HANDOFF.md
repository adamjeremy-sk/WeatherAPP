# HANDOFF.md — Orchestrator Continuity Log
Maintained by the Orchestrator per AI_ONBOARDING.md §6. A new instance reads this third, after AI_ONBOARDING.md and ARCHITECTURE.md, then ACTION_PLAN.md. **Capped at 15 KB.** Earlier logs, in full: `docs/archive/HANDOFF_2026-11-04.md`, `HANDOFF_2026-11-12_log.md`, `HANDOFF_2026-12-14.md` (before the change to Claude subagents) and `HANDOFF_2026-12-24.md` (with the decisions of 2026-12-14 to 23 in full).

## 1. Current State  *(overwrite every update)*
| Field | Value |
|---|---|
| Updated | 2026-12-28 01:05. **Milestone R7: more goes into 0.11.0.** |
| App version | **0.11.0 (VC34)** is on `main` since 2026-12-27, website and privacy policy live. On Google Play: 0.10.1 (VC33). 0.11.0 was NOT uploaded; Adam waits for R7 and keeps the number 0.11.0 (VC34). |
| Repo | `main` on GitHub is the truth. Every `wip/` branch, `release/0.11.0`, `privacy-draft` and `website` are outdated: Adam may delete them. |
| Tests | 2,377 on `main` (9915629, 2026-12-28), 0 failures, 60 skipped (pictures and measurements). In this workspace the whole suite no longer fits into memory at once: run it in two parts. |
| In work | R7: on `main` are the globe as front page (R7.8 step 1), "Play the day", the charts with four views, R7.10 and the icon. Adam's second phone test (01:01): "all pain points are gone and everything looks good". In work: R7.7 (final reader), R7.12 (pictures and video, `copies/shots2`). The approved texts are applied by script in `copies/pages`, not on `main` before the release. Prompts: `docs/milestones/R7.*-prompt.md`. R8 (0.12.0) is research only. |
| Next action | (1) Finish R7. (2) Texts, website and new screenshots to Adam; publish only after his yes. (3) Adam: signed build, phone checks (last table of `docs/milestones/for-adam.md`), upload, Data safety note. |
| Awaiting Adam | The upload and the phone checks. Open, none blocks: the last section of `docs/milestones/for-adam.md` (Open-Meteo's terms for a paid app, F-Droid, Data safety form). |
| Never on `main` before the release | Manual, changelog, privacy policy, roadmap, website: a push of `website/` or `app/src/main/assets/pages/` publishes the live website. |
| Workspace | 2 cores, 8 GB: one build at a time through `/home/claude/gw` or `gwclean` (which ends old Kotlin daemons first), `--max-workers=1`; the first full build takes about 13 minutes, later full suites 5 to 9. Gate copies by `git clone` into `/home/claude/copies/`; changes back by `git diff --binary` and `git apply --3way --index`. Never copy `.gradle/`. After each push look at CI (`gh run list`): its time zone data is newer than the workspace's, so no test with a fixed winter time uses America/Edmonton. The workspace is lost with the chat, so push unfinished work to a `wip/` branch before a chat ends. |
| Live checks | ECCC: as R1.6. MeteoGate: `docs/tools/meteogate-live-check/`. NWS: `docs/sources/nws-2026-12-24/README.md` (needs a User-Agent). Open-Meteo refuses the workspace's address at times (429): use Adam's computer. Astronomy: `docs/sources/r2-reference/oracle/`. |

**Open decisions**: none that block. Older: Open-Meteo's terms; F-Droid eligibility vs play-app-update-ktx.

## 2. Decisions  *(standing decisions in one line; append new dated ones at the end)*
**Standing (older ones summarized; full text in the archive)**
- Gemma is retired permanently (Adam, 2026-11-03). Gemini and Qwen are not used unless Adam says so (2026-12-14).
- Standing corrections go into AGENTS.md, with a dated line here when it changes; every prompt opens with the "FIRST: read AGENTS.md" block and a "Last verified" line.
- Alert updates replace the notification silently; re-alert only when severity increases; cancel or expiry clears it (Adam, 2026-11-03).
- VC29 is skipped in the changelog (an undocumented label hotfix, rebuilt in 0.8.2).
- Rule 10 gates the AlertProvider interface, prefs schema, Gson cache formats and backup rules: plan first.
- Adam adopted all recommendations of CODE_AUDIT, ASTRONOMY_AUDIT and DRIFT_ANALYSIS (2026-11-12).
- "FROZEN/VERIFIED" is withdrawn: `lunar/` and `solar/` are PROTECTED and NOT VERIFIED. VERIFIED returns only with a golden test that cites its source (2026-11-12).
- No carried debt; tables and constants need provenance; HIGH gates get a second reader (2026-11-12).
- The Orchestrator gives parameters, the Coder writes all the code, tests included. Exception: R2, where formulas, code, tables and tests may be dictated, each number with its source (2026-11-12).
- The MeteoGate key stays in `local.properties` (2026-11-12). Subagents never see it; their build uses a placeholder.
- D2: openly licensed Moon tables, verified, in `docs/sources/meeus-ch47/`. D7: audits in `docs/audits/`. D9: bundled markdown pages with our own renderer replace the WebView, the website stays HTML (gate R3.12).

**2026-12-14 to 23 (Adam; full text in `docs/archive/HANDOFF_2026-12-24.md`)**
- No Gemini: Claude subagents write the code, the Orchestrator audits, builds, tests, commits and pushes each passed gate at once, signed `adamjeremy-sk` with the GitHub noreply address. Sonnet for ordinary gates, Opus for alert, privacy, astronomy and saved-data gates; the second reader for HIGH gates is a separate subagent.
- D1: Statcounter is removed everywhere. D3: almanac definition of rise and set. D4: elevation ignored. D5: Spotless. D8: published Ch. 49 formula only. D10: widgets on the "system" theme follow the phone. D11: the UNLOCK for R2 and R3.6(e) is used up.
- Versions follow SemVer. Milestones R1 to R5 are closed.
- 2026-12-22: the Orchestrator decides milestone reviews and the choices in them and lists each in `docs/milestones/for-adam.md`; a choice that would take about 1,000 changed lines to undo waits for Adam.
- 2026-12-23: the MeteoGate key is free and an old copy in the git history is no concern; it still stays out of new commits and logs. The website lives in `website/`, documents in `docs/`, the root holds the minimum; site texts at Fog index 10 to 12. Support address: adamhainstock@tutamail.com. Public wording needs his approval.

**2026-12-24 (Adam)**
- 10:21: decision 13 is left to the Orchestrator, who chose to fix it (N-60): it concerns BC, Manitoba and the NWT as well as Alberta. Live check 10:30 from Adam's computer: Open-Meteo sends the new offsets for Calgary, Yellowknife and Inuvik (-6), Vancouver (-7) and Winnipeg (-5).
- 10:28: N-57, N-58, N-59, N-60, N-61 and N-63 are to be done. N-59 needs `solar/SolarRiseSetSolver.kt`: his order is the UNLOCK for that gate only.
- 10:35: the main page changes: current weather stays on top; every other page becomes a section below it, a closed row with its key fact that opens in place, one at a time; the button at the top right and the 7-day placement switch go; Organize Menu sets order and hiding, the default page is the section open at the start. Sections use the full width of the 7-day rows, and an opened one scrolls to the top.
- 10:35: warnings of the U.S. National Weather Service: the place's coordinates are sent, as their service finds the zones; notifications for warnings and watches, advisories only in the app; English text also in French. The privacy policy and the Data safety form change with it.
- 10:35: all of this ships together as 0.11.0.
- 13:11: "You do what you need to do. You go ahead": his yes to change one expected value in the protected `EveningPastMidnightGoldenTest` (Reykjavik at 00:01 in June: the evening's golden hour is current beside the daytime), for R6.5 only.
- 14:22: every time in the app follows the phone's 12/24-hour setting (N-64, gate R6.8).

**2026-12-26 (Adam)**
- 10:39: about six subagents for the rest of 0.11.0, two at a time and at times three.
- 21:47: the texts of 0.11.0 are approved (as sent at 21:05); people who said yes to alerts are not asked again; the screen keeps the name "Menu Organization".
- 21:48: new screenshots for the website and for Google Play (made that evening; tool in `docs/tools/website-screenshots/`).
- 2026-12-27, 00:46: the last changed sentences approved, and his yes to publish 0.11.0.

**2026-12-27 (Adam)**
- 11:18 to 11:26: UV index and visibility are filled from Open-Meteo's best match; the current weather opens and closes on its own, open at every fresh start; all five known faults (N-65, N-66, N-68, N-69, N-70) and translations into German, Spanish, Indonesian, Brazilian Portuguese (for every Portuguese phone) and Russian: all in 0.11.0 (VC34), no 0.11.1.
- 12:34: the current weather no longer stands inside a big card; its tiles stand directly on the page (N-76, with R7.3).
- 15:39 to 15:48: the current weather, hero part to Moon phase, becomes one unit and the draw of the app: a globe focused on the pinned place, with day and night side, Sun and Moon around it, and "Play the day" (R7.8; sketches in `docs/milestones/R7.8-*.html`). Release time for 0.11.0 is irrelevant: "We are making something awesome, even if more features come along."
- 15:56 to 16:06: charts, all of them (N-79, R7.9), on a screen of their own on its side. Open-Meteo stays as it is; its terms for a sold app are dealt with later. Its limits count per internet address, not per app (terms page and its server's code, `RateLimiter.swift`, read 2026-12-27).
- 16:27: he likes the first pictures of the globe, and the public texts are approved as sent (`docs/milestones/release-0.11.0-draft2.md`). What the globe and the charts add to them still needs his yes. Nothing is published before the release.
- 16:42 to 16:47: he likes the sketch of the charts screen. **0.11.0 is built around Open-Meteo; 0.12.0 drops it and asks the sources directly, without a server of our own** (R8; research in `docs/sources/national-services-2026-12-27/`).
- 17:03: airport readings of the world also in the charts of 0.11.0 (R7.9, part A2).
- 17:10 to 17:14: a new app icon, "Orbit" (R7.11); pictures for Google Play (feature image, phone, tablet, foldable) and new ones on the website (R7.12); a layout for tablets and unfolded phones (R7.13).
- 18:27: the row "Current Weather" goes; the globe with everything around it is always open and is the front page; time and date stand above it. This ends what he asked at 11:25 (opens and closes).
- 19:05: he likes the charts' hours view; his words for its lines: "Actual", "Forecast (Historical)", "Forecast".
- 21:54: the layout for tablets and foldables (R7.13) waits for **0.11.1**, with its screenshots.
- 22:00: the last public texts are approved as sent (`docs/milestones/release-0.11.0-draft3.md`); with a video for Google Play on his YouTube channel.
- 22:40 to 22:46: his phone test (`R7.9-prompt.md`, end); the new store listing is approved (`docs/store/`), in nine versions; no hurry with the release. 23:27: "less is more" (AGENTS rule 25).

## 2b. Coder Profile  *(edit as evidence accumulates)*
**Claude subagents (Opus 5.5 for all of R1).** Strong: they wrote correct code and thorough tests from contracts; every red run failed for the stated reason; they found defects the prompt had missed (two ways for the alert sync to hang, WebView data in backups, a false sentence in the privacy policy) and reported their own slips. Watch: their shell's default folder changes between commands, so every command needs an explicit `cd` (two read-only commands ran in the wrong copy); "Prompt doubts" are worth reading in full but are not always right (one claimed that a partial sync wipes cached alerts; `reconcile` keeps them). Read the diff and the tests, not only the report.
**Workspace facts.** The setup is a script since 2026-12-24 (`docs/tools/cloud-workspace/setup.sh`); why it does what it does stands in its comments. On 2026-12-15 the second readers again found what the Coder and the Orchestrator missed: R3.2 two untested paths and a timeout that the next sync did not move; R3.14 an alert id built from coordinates and a test that failed without an API key. Coders that keep their context make the fix continuations cheap. Gemini's profile: archive, `HANDOFF_2026-12-14.md` §2b.

## 3. Backlog & Known Debt
All findings and backlog items are in **ACTION_PLAN.md**, ordered by priority, each with an ID. There is no separate list here. Parked, not scheduled: docs/extensions.md (theme and forecast-provider manifests, schema v1); F-Droid eligibility vs play-app-update-ktx.

## 4. Session Log  *(newest first, keep 3)*
### 2026-12-26/27 — R6 closed, 0.11.0 published
- Two coders and two second readers on one build slot. The server process restarted twice and the workspace once; the agents went on by themselves, but a measurement that ran in the background was lost.
- The second reader of R6.6 found a double sound that 0.10.1 has too, for Canada and Europe: after a cleared cache, when another sync runs before the one that the clear asked for. An old test had that sound as its expected value. Lesson: a test written from the code can hold a fault in place; ask what the user hears.
- Pictures again found what tests did not: 88 % and 89 % of the same Moon under each other.
- The final reader found what no gate owned: with a section open a new warning was off the screen. Everything learned: `docs/milestones/R6-review.md`.
- A test that opened the screen at the real hour failed after sunset, and six more failed on CI alone, whose zone data is newer. Now `gwtime` runs tests at another time. Shifting Gradle's own clock made it delete its cache; it fetched everything again.
### 2026-12-24 — R6 started
- Six fixes, warnings for the United States and a new main page, up to seven gates at once on one build slot: the slot was the limit, not the coders. The server process restarted once; the coders went on from their copies.
- Mistakes of the Orchestrator, found by coders, readers or recordings: a contrast rule that made the full moon look like an eclipse; a VTEC code read as "over" that means "about to end"; a tornado emergency that would have been silent. Lesson: look at a picture before a rule about looks goes out, and follow one recorded event from its first message to its last.
- `emergency_without_code.json` held names of missing persons; they were replaced before the commit. Read recordings of alerts for private data before they go into git.
### 2026-12-21 to 23 — R3, R2, R4 and the final audit
- 21st evening to 23rd: about forty gates, several at a time. Usage limits stopped nobody; the server process restarted a few times and every agent went on by itself.
- European alerts (R3.16) took eight fixes and six readings; a random simulation found what readers did not, and it is a permanent test. Lesson: for code with many states, write the simulation first.
- The final audit by a fresh reader (R4.13) found 2 serious and 12 medium faults, most of them older than the programme: the hourly forecast was read as UTC, a tab could show another place's warning. Lesson: test data for an outside service comes from a recorded answer, never from what the author believes; and before a release a fresh reader follows the main paths from start to end.
- Coders that keep their context made fix rounds cheap; second readers with their own simulation found the most.
