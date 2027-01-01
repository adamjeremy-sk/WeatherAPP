# HANDOFF.md — Orchestrator Continuity Log
Maintained by the Orchestrator per AI_ONBOARDING.md §6. A new instance reads this third, after AI_ONBOARDING.md and ARCHITECTURE.md, then ACTION_PLAN.md. **Capped at 15 KB.** Earlier logs, in full: `docs/archive/HANDOFF_2026-11-04.md`, `HANDOFF_2026-11-12_log.md`, `HANDOFF_2026-12-14.md` (before the change to Claude subagents) and `HANDOFF_2026-12-24.md` (with the decisions of 2026-12-14 to 23 in full), `HANDOFF_2026-12-30.md` (those of 2026-12-24 to 30 in full).

## 1. Current State  *(overwrite every update)*
| Field | Value |
|---|---|
| Updated | 2027-01-01, after a day of talk only; for a clean session on Saturday, 2027-01-02. HEAD of `main` is the commit that brought this text, or later. |
| App version | **1.0.0 (VC35)** on `main`, live on Google Play since 2026-12-28 (30 minutes after he sent it); website and privacy policy live. The beta is over. App code unchanged since then. |
| Repo | `main` on GitHub (`adamjeremy-sk/WeatherAPP`, **public**: nothing private in it) is the truth. Every `wip/` branch, `wip/r9` included, `release/0.11.0`, `privacy-draft` and `website` are outdated: Adam may delete them. The folder on his computer is on `main`, at the same commit as GitHub on 2027-01-01 (98f2fb1, before this handoff). |
| Tests | Full suite on the virtual machine, 2026-12-31 at the code of 64fc4ba: 2,465 tests, 0 failed, 68 skipped (picture tests that run only when asked), about 4 minutes. CI on `main` runs with every push. |
| In work | Nothing. No gate is open, no prompt is out. |
| Folder move (2026-12-31) | Adam has moved the repo folder; the documents are updated. What is left of the move stands in `private/MOVE_NOTES.md`. |
| Next action | State readback, then wait for Adam. Then: the short review of R9; the plan of R10 (1.1.0), first gate N-92 (the list of themes jumps to the top), then N-99 (the arrows of the month chart move; the solution is decided: fixed at the right edge). N-93, N-96 and N-97 need a plan with his yes first. Part of 1.1.0 as well: a release script for Adam's computer (decisions, 2026-12-31). Beside it the rehearsal of the server: `docs/sources/home-server-2026-12-30/README.md`. |
| Awaiting Adam | A chat about network gear, planned for 2026-12-31: no note says that it was held, ask him. Radar (N-100): a close map or the globe. For the server: hardware, network and open questions stand in `private/PRIVATE_NOTES.md` (not in git). GEFS: keep or drop. F-Droid. |
| Never on `main` without Adam's yes | Manual, changelog, privacy policy, roadmap, website: a push of `website/` or `app/src/main/assets/pages/` publishes the live website. |
| Workspace | Set up again after a reset, a real phone over Wi-Fi, memory: `docs/tools/virtual-machine/README.md`. A virtual machine on Adam's computer: 12 cores, 19 GB (2026-12-31). JDK 25, the Android SDK (`~/Android/Sdk`, platform 37.0, build-tools 36.0.0) and the emulator are installed; `export ANDROID_HOME=~/Android/Sdk` first. The first full `:app:assembleDebug` took 2 minutes. The emulator phone (Android 17, x86_64): `~/.local/bin/phone start`, `stop`, `status`; ready in 15 seconds, OpenGL on Adam's graphics card, which the machine shares since 2026-12-31 (facts: `~/GPU.md` on the machine). The globe plays at under 1% late frames there, which says nothing about a phone. The debug build is an app of its own since 2026-12-31, "WeatherAPP Test" (`com.weatherapp.libre.debug`), so that it sits on a phone beside the one from Google Play. It has two launcher icons, so start `com.weatherapp.libre.debug/com.weatherapp.libre.MainActivity` by name. 12 workers and `testForks=8` stand in `~/.gradle/gradle.properties`: 12 test processes do not fit into 20 GB. The full suite takes about 4 minutes (2,465 tests, 68 of them skipped). Access and hand-over: AI_ONBOARDING sections 1 and 6. Gate copies by `git clone`; never copy `.gradle/`. CI's time zone data can be newer than the machine's, so no test with a fixed winter time uses America/Edmonton. |
| Live checks | ECCC: as R1.6. MeteoGate: `docs/tools/meteogate-live-check/`. NWS: `docs/sources/nws-2026-12-24/README.md` (needs a User-Agent). Open-Meteo refuses the workspace's address at times (429): use Adam's computer. (Seen from the cloud workspace, not tried from the virtual machine.) Astronomy: `docs/sources/r2-reference/oracle/`. |

**Open decisions**: none that block. Older: F-Droid eligibility vs play-app-update-ktx.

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

**2026-12-24 to 30 (Adam; full text in `docs/archive/HANDOFF_2026-12-30.md`)**
- Front page: the globe with everything around it is always open, time and date above it; every other page is a closed row below that opens in place, one at a time, all closed at a fresh start; a long press sets the one that opens at the start. "Menu Organization" keeps its name. Every time follows the phone's 12/24-hour setting.
- U.S. warnings: notifications for warnings and watches, advisories only in the app; English text also in French. Who said yes to alerts is not asked again.
- Charts: lines are called "Actual", "Forecast (Historical)", "Forecast"; "30-year average", never "normal"; everything asked at once, a bar whenever chart data loads, backup at 3 s, given up at 20 s, 42 s in all.
- Open-Meteo's limits count per internet address, not per app. NASA POWER refused for the averages (accuracy).
- "Less is more" (AGENTS rule 25). **All English is Canadian English** (rule 26). French of Canada and of France are two texts.
- The website makes no claims about itself (servers, cookies, visitors); a YouTube film embedded in a page is fine.
- The release build is Adam's, on his computer (the full test run was his too until 2026-12-31). Subagents: two at a time, at times three.
- **No new video unless Adam says so.** Usage was low in the week of 2026-12-28: work sparingly, short reports.
- Scripts and app pictures of films and ads are always kept, so that the next one is quick.
- Layout for tablets (N-83) postponed.
- 2026-12-30: 1.1.0 is Adam's list (ACTION_PLAN R10) and the rehearsal of a **server hosted at home** in QEMU; 1.1.1 changes over to it, about mid January 2027. Until then Open-Meteo stays, no letter to them. This replaces "straight from the sources, no server of our own".
- 2026-12-30, 21:35: nothing is started before he writes again on Saturday, 2027-01-02.
- 2026-12-31: the Orchestrator runs in Claude Code, in a virtual machine on Adam's computer. Adam makes every commit and push; he gets patches and one command through the outbox. This replaces "commits and pushes each passed gate at once" and the pushes to `wip/` branches above.
- 2026-12-31: builds and tests on the virtual machine use 12 cores; N-98 is in the build file, and problems are dealt with at the next test run.
- 2026-12-31: the full test run was done on the virtual machine at Adam's word, and is done there from now on. The release build stays his: it needs his signing key and the real MeteoGate key.
- 2026-12-31: releases move from Android Studio's menu "Generate Signed App Bundle" to the terminal, with 1.1.0. The script runs on his computer and checks the signature, because without the four `RELEASE_` entries in `local.properties` the build is signed with the debug key and gives no error. No agent sees those entries.
- 2026-12-31: test builds go straight to his phone over Wi-Fi when he turns Wireless debugging on and types the address. Only this app is installed and tested there.
- 2026-12-31: the seven benchmark and baseline-audit files of 2026-11-03 in the claude.ai Project are not needed and were left out on purpose.
- 2027-01-01: N-99, the arrows of the month chart stand fixed at the right edge of their column, level with the name; a long name wraps. Done second in 1.1.0, after N-92 (the order was proposed, he did not object).
- 2027-01-01: rain radar (N-100) is written down for further discussion; nothing is decided, and it is not part of 1.1.0.

## 2b. Coder Profile  *(edit as evidence accumulates)*
**Claude subagents (Opus 5.5 for all of R1).** Strong: they wrote correct code and thorough tests from contracts; every red run failed for the stated reason; they found defects the prompt had missed (two ways for the alert sync to hang, WebView data in backups, a false sentence in the privacy policy) and reported their own slips. Watch: their shell's default folder changes between commands, so every command needs an explicit `cd` (two read-only commands ran in the wrong copy); "Prompt doubts" are worth reading in full but are not always right (one claimed that a partial sync wipes cached alerts; `reconcile` keeps them). Read the diff and the tests, not only the report.
**Workspace facts.** The setup is a script since 2026-12-24 (`docs/tools/cloud-workspace/setup.sh`); why it does what it does stands in its comments. On 2026-12-15 the second readers again found what the Coder and the Orchestrator missed: R3.2 two untested paths and a timeout that the next sync did not move; R3.14 an alert id built from coordinates and a test that failed without an API key. Coders that keep their context make the fix continuations cheap.

## 3. Backlog & Known Debt
Everything open is in **ACTION_PLAN.md**, ordered by priority, each with an ID; the closed milestones are in `docs/archive/ACTION_PLAN_R0-R7.md`. Parked, not scheduled: docs/extensions.md (theme and forecast-provider manifests, schema v1); F-Droid eligibility vs play-app-update-ktx.

## 4. Session Log  *(newest first, keep 3)*
### 2027-01-01 — N-99 and the radar talk
- Only documents changed; no build and no test was run. N-99 and N-100 stand in the ACTION_PLAN with what was seen in the code and tried live.
- Radar: Environment Canada and NOAA answered from the virtual machine without a key. Environment Canada's pages on licence and usage policy could not be opened by the reading tool: read them before any plan.
### 2026-12-31 — the move to Claude Code
- Only documents and one comment changed: the old paths, the cloud workspace, who commits, and the version in AI_ONBOARDING. No app code was touched. Later that evening the build, the emulator, Adam's graphics card and his phone were set up.
- `LoadingScreenTest` failed once in a full run with 8 processes and never alone: it moved the phone's clock 41 seconds on before the background work had begun. A test waits for what the user sees, not for a fixed time; `ChartsScreen.settle()` is such a fixed wait (0.1 s), and other tests still use it.
- The old gate prompts in `docs/milestones/` and the scripts in `docs/tools/` keep the paths of their day.
### 2026-12-29/30 — ads, the server, the list for 1.1.0
- 22 pictures for Google Ads and a thumbnail (`docs/tools/google-ads/`; finished files in `evidence/google-ads-1.0.0/` and `evidence/youtube/` on Adam's computer). The website's picture of the days still says "Normal values"; new pictures only when Adam wants them.
- A review by another AI called Viscount's daylight three minutes too long. The app is right: the village lies at 51.95° N, not 52.33°; altitude is not used, on purpose (D4). Look up the premise before the formula.
- Prices and licences were recommended before they were looked up (memory for the computer): look first.
