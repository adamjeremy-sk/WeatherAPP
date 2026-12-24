# HANDOFF.md — Orchestrator Continuity Log
Maintained by the Orchestrator per AI_ONBOARDING.md §6. A new instance reads this third, after AI_ONBOARDING.md and ARCHITECTURE.md, then ACTION_PLAN.md. **Capped at 15 KB.** Earlier logs, in full: `docs/archive/HANDOFF_2026-11-04.md`, `HANDOFF_2026-11-12_log.md`, `HANDOFF_2026-12-14.md` (before the change to Claude subagents) and `HANDOFF_2026-12-24.md` (with the decisions of 2026-12-14 to 23 in full).

## 1. Current State  *(overwrite every update)*
| Field | Value |
|---|---|
| Updated | 2026-12-24 14:45, for a new chat. |
| App version | **0.10.1 (VC33)** on Google Play since the evening of 2026-12-23. Next: **0.11.0 (VC34)**, everything of milestone R6 in one release (Adam, 2026-12-24). |
| Repo | `main` on GitHub is the truth. On it since 0.10.1: R6.1 to R6.5. Two unfinished gates are on branches: `wip/r6.6-us-warnings` and `wip/r6.7-main-page`; they are not for `main` as they are. The older branches `privacy-draft` and `website` are outdated: Adam may delete them. Adam's folder needs a `git pull` (it stood clean at 0795e54). |
| Tests | 1,553 on `main` with R6.1 to R6.5 together (2026-12-24), 0 failures. |
| In work | Nothing runs. **`docs/milestones/R6-handover.md` holds the state, the design and the open points of every unfinished gate: read it before anything else in R6.** |
| Next action | (1) State readback to Adam. (2) Workspace: clone, then `docs/tools/cloud-workspace/setup.sh` (tried in an empty folder), then a baseline run. (3) R6.6 fix 2 with an Opus coder and a second reader. (4) R6.7 parts A to D, second reader for B; pictures to Adam. (5) R6.8, times by the phone's 12/24-hour setting; prompt ready. (6) R6.9, final read, texts for Adam's approval, release. (3) and (4) can go in parallel. |
| Awaiting Adam | Nothing that blocks. Later: approval of the texts of 0.11.0 (`docs/milestones/release-0.11.0-draft.md`) and the phone checks. Open: Open-Meteo, whose free service is for non-commercial use (options at the end of `R6-handover.md`); the Data safety form in the Play Console (`orchestration/PLAY_DATA_SAFETY.md` in the Project). |
| Never on `main` before the release | Manual, changelog, privacy policy, roadmap, website: a push of `website/` or `app/src/main/assets/pages/` publishes the live website. |
| Workspace | 2 cores, 8 GB: one build at a time through `/home/claude/gw` or `gwclean` (which ends old Kotlin daemons first), `--max-workers=1`; the first full build takes about 13 minutes, later full suites 5 to 9. Gate copies by `git clone` into `/home/claude/copies/`; changes back by `git diff --binary` and `git apply --3way --index`. Never copy `.gradle/`. After each push look at CI (`gh run list`): its time zone data is newer than the workspace's. The workspace is lost with the chat, so push unfinished work to a `wip/` branch before a chat ends. |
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

## 2b. Coder Profile  *(edit as evidence accumulates)*
**Claude subagents (Opus 5.5 for all of R1).** Strong: they wrote correct code and thorough tests from contracts; every red run failed for the stated reason; they found defects the prompt had missed (two ways for the alert sync to hang, WebView data in backups, a false sentence in the privacy policy) and reported their own slips. Watch: their shell's default folder changes between commands, so every command needs an explicit `cd` (two read-only commands ran in the wrong copy); "Prompt doubts" are worth reading in full but are not always right (one claimed that a partial sync wipes cached alerts; `reconcile` keeps them). Read the diff and the tests, not only the report.
**Workspace facts.** Full suite about 20 s after the first build; first build about 3 minutes plus downloads. Maven Central answers 429 at times: wait a minute, retry. Robolectric's own download of `android-all-instrumented` failed with 429 every time on 2026-12-15; the jar (SHA-1 checked) came from Google's mirror `maven-central.storage-download.googleapis.com/maven2` into `~/.m2/repository`. The SDK platform zip has no `package.xml`; one is written from Google's repository entry, or Gradle asks for the licence again. Builds go through a `flock` wrapper, one at a time (2 CPU cores). On 2026-12-15 the second readers again found what the Coder and the Orchestrator missed: R3.2 two untested paths and a timeout that the next sync did not move; R3.14 an alert id built from coordinates and a test that failed without an API key. Coders that keep their context make the fix continuations cheap. Gemini's profile: archive, `HANDOFF_2026-12-14.md` §2b.

## 3. Backlog & Known Debt
All findings and backlog items are in **ACTION_PLAN.md**, ordered by priority, each with an ID. There is no separate list here. Parked, not scheduled: docs/extensions.md (theme and forecast-provider manifests, schema v1); F-Droid eligibility vs play-app-update-ktx.

## 4. Session Log  *(newest first, keep 3)*
### 2026-12-24 — R6 started
- Six fixes, warnings for the United States and a new main page, up to seven gates at once on one build slot: the slot was the limit, not the coders. The server process restarted once; the coders went on from their copies.
- Mistakes of the Orchestrator, found by coders, readers or recordings: a contrast rule that made the full moon look like an eclipse; a VTEC code read as "over" that means "about to end"; a tornado emergency that would have been silent. Lesson: look at a picture before a rule about looks goes out, and follow one recorded event from its first message to its last.
- `emergency_without_code.json` held names of missing persons; they were replaced before the commit. Read recordings of alerts for private data before they go into git.
### 2026-12-21 to 23 — R3, R2, R4 and the final audit
- 21st evening to 23rd: about forty gates, several at a time. Usage limits stopped nobody; the server process restarted a few times and every agent went on by itself.
- European alerts (R3.16) took eight fixes and six readings; a random simulation found what readers did not, and it is a permanent test. Lesson: for code with many states, write the simulation first.
- The final audit by a fresh reader (R4.13) found 2 serious and 12 medium faults, most of them older than the programme: the hourly forecast was read as UTC, a tab could show another place's warning. Lesson: test data for an outside service comes from a recorded answer, never from what the author believes; and before a release a fresh reader follows the main paths from start to end.
- Coders that keep their context made fix rounds cheap; second readers with their own simulation found the most.
### 2026-12-14/15 — Milestone R1 with Claude subagents
- Adam dropped Gemini; new setup, twelve questions answered (decisions above). Built the app in the cloud for the first time.
- Looking at the live Environment Canada server showed defects that the November audit had missed: tornado and thunderstorm warnings never read, no alerts for Alberta, alerts lost over midnight UTC, ended alerts shown as active (R1.6, R1.7).
- The second readers earned their place: one measured a backup leftover with Android's own backup code; the other failed R1.6, because the Orchestrator's office table was wrong for Gatineau and Îles-de-la-Madeleine (its survey had read only 7-digit location codes). Lesson: state how a survey counts, and let the second reader repeat it with his own parser.
- Statcounter is off the live website since 2026-12-15 00:03.
