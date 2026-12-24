# HANDOFF.md — Orchestrator Continuity Log
Maintained by the Orchestrator per AI_ONBOARDING.md §6. A new instance reads this third, after AI_ONBOARDING.md and ARCHITECTURE.md, then ACTION_PLAN.md. **Capped at 15 KB.** Earlier logs, in full: `docs/archive/HANDOFF_2026-11-04.md`, `HANDOFF_2026-11-12_log.md` and `HANDOFF_2026-12-14.md` (this file as it stood before the change to Claude subagents).

## 1. Current State  *(overwrite every update)*
| Field | Value |
|---|---|
| Updated | 2026-12-24 11:00. |
| App version | **0.10.1 (VC33)**, uploaded and shipped by Adam on the evening of 2026-12-23: R5.8 (N-62, the weather of now on the main card) and the new support address. The new texts of the information pages come with the next version, 0.11.0. |
| Repo | `main` on GitHub is the truth; every finished gate is pushed at once, and CI builds, tests and checks the formatting of each push. The branches `wip/*` are merged or outdated: Adam may delete them all. Adam's folder needs a `git pull`. |
| Tests | 1,498, 0 failures. |
| Done this session | All of R3, R2 and R4, and R5 (what the final audit of 2026-12-23 found). Reviews: `docs/milestones/R2-review.md`, `R3-review.md`, `R4-review.md`. Audit: `docs/audits/AUDIT_2026-12-23.md`. |
| In work | Milestone R6 (ACTION_PLAN): the gates R6.1 to R6.6 are with their Coders; prompts in `docs/milestones/R6.*-prompt.md`. The new website is live since 21:21, published by the workflow Pages; every old address was opened and works. |
| Awaiting Adam | (1) Play Console: the Data safety form; the answers are in the claude.ai Project, `orchestration/PLAY_DATA_SAFETY.md`, with one open question. Privacy policy link and support address were changed by him on 2026-12-23. (2) How to go on with Open-Meteo, whose free service is for non-commercial use. |
| Next action | Version 0.11.0, one release (Adam, 2026-12-24): first N-57 to N-61 and N-63, then warnings for the United States, then the new main page. Public texts (manual, changelog, privacy policy, roadmap) stay off `main` until the release, because `main` is the live website. |
| Workspace setup (cloud) | As on 2026-12-15 (clone; SDK platform 37.0 r02 and build-tools 36.0.0 from dl.google.com, SHA-1 checked, each with a `package.xml` written from Google's repository entry; `METEOGATE_API_KEY=placeholder`; Robolectric jar and Maven Central through Google's mirror; `/home/claude/gw` = `flock` + `./gradlew`; gate copies by `git clone`; changes back by a patch and `git apply --3way`). With 8 GB: one build at a time, `--max-workers=1`, and end old Kotlin compiler daemons when "daemon disappeared" comes up. The time zone data of the workspace's JDK can be older than CI's (R5.7: Alberta), so after each push look at CI (`gh run list`), not only at the local suite. Never copy `.gradle/` into a gate copy: its configuration cache builds the original folder. |
| Live checks | ECCC: as R1.6 (survey CAP files with independent code). MeteoGate: `docs/tools/meteogate-live-check/`. Open-Meteo: recorded answers in `docs/sources/open-meteo-2026-12-16/`; the workspace's address is often refused (429). Astronomy: `docs/sources/r2-reference/oracle/` against USNO, NASA and JPL. |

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

**2026-12-14 (Adam)**
- **No Gemini.** Claude subagents write the code from the Orchestrator's prompts; the Orchestrator audits, builds and tests. Sonnet 5.5 for ordinary gates, Opus 5.5 for alert, privacy, astronomy and saved-data gates. AGENTS.md change (k): rules 2, 13, 15 and the HARNESS section.
- **The Orchestrator commits and pushes** each checked gate without waiting, signed `adamjeremy-sk` with the GitHub noreply address. Replaces "only Adam commits and pushes".
- The second reader for HIGH gates is a separate subagent, not a fresh chat.
- Scope: all four milestones, R4 included; the formatter is the very last job. On 2026-12-14 only R1 was to be done.
- D1 changed: Statcounter is removed everywhere, website included. D3: almanac definition (true altitude -0.8333°). D4: elevation ignored, no open-horizon setting planned. D5: formatter yes, last. D8: published Ch. 49 formula only. D10: widgets on the "system" theme follow the phone's light or dark setting. D11: subagents may edit the protected astronomy code in all R2 gates and R3.6(e), each with its UNLOCK line.
- Adam has no copy of Meeus: Ch. 49 coefficients and Example 49.a need an openly licensed source, checked against published phase times.
- Versions follow SemVer (Adam, 2026-12-15): the R1 release is 0.9.0 (VC31), published as Beta on Google Play the same day.

**2026-12-15 (Adam, R1 review; full text in `docs/milestones/R1-review.md`)**
- R1 closed. Next all of R3 (R3.2, R3.13, R3.14 first), then all of R2, no review stop between them. The optional privacy policy additions are declined.
- While Adam is away no root `*.html` page changes; wording goes to `docs/milestones/website-pending.md`. The Orchestrator may approve the saved-data plans of R3.7 and R3.12 if old values stay as a fallback and a second reader checks them, and decides small design choices inside gates, listing each one.
- R3.3 looks at the live Open-Meteo responses instead of waiting for a phone check.
- 20:50 to 20:53 (Adam): R2 waits for another day; all of R3 is done first, with the usual gates and second readers (usage is spread over the weeks, thoroughness kept). 21:02: session stopped; resume next Thursday.

**2026-12-21 (Adam)**
- R3, R2 and R4 are all done now, in that order (his usage week allows it); no stop before R2. Replaces the decision of 2026-12-15 20:50.

**2026-12-22 (Adam)**
- 20:23: he leaves the milestone reviews and the choices in them to the Orchestrator; no stop at R3, R2 or before R4. Every such choice goes into `docs/milestones/for-adam.md`: the options, the choice, why, and the cost of changing it. Exception: a choice that would take about 1,000 changed lines or more to undo waits for him.

**2026-12-23 (Adam)**
- 10:15: "Yes fix everything you found": all findings of the final audit are fixed before the next release; `solar/SolarLightingEngine.kt` may change for M8 and L3 (UNLOCK, gate R5.4), and the solunar scale is spread (L4).
- 10:16: the MeteoGate key is free for anyone and nothing special: an old copy of it in the public git history is no concern. It still stays out of new commits and logs.
- 12:44: the changelog draft of 0.10.0 and the wording in `website-pending.md` are approved as they stand. The roadmap page has no wording yet: propose it to him. 12:45: he does the phone checks this evening; the release is organized with him after that. The commit is prepared before, on the branch `release/0.10.0` (gate V0.10.0), and goes to `main` only after his checks, because `main` is the live website.
- 20:16 to 20:34: the website goes into `website/`, made from Markdown and redesigned; all documents into `docs/`; the root holds the minimum. No Puppet Monkey Apps picture. Fog index 10 to 12 and the ai-tells check for the site's texts. Support address: adamhainstock@tutamail.com.
- 20:26: 0.10.0 is published on Google Play.
- 19:51: phone checks of 0.10.0 passed ("Pass, let's send it"): the release goes out.

**2026-12-24 (Adam)**
- 10:21: decision 13 is left to the Orchestrator, who chose to fix it (N-60): it concerns BC, Manitoba and the NWT as well as Alberta. Live check 10:30 from Adam's computer: Open-Meteo sends the new offsets for Calgary, Yellowknife and Inuvik (-6), Vancouver (-7) and Winnipeg (-5).
- 10:28: N-57, N-58, N-59, N-60, N-61 and N-63 are to be done. N-59 needs `solar/SolarRiseSetSolver.kt`: his order is the UNLOCK for that gate only.
- 10:35: the main page changes: current weather stays on top; every other page becomes a section below it, a closed row with its key fact that opens in place, one at a time; the button at the top right and the 7-day placement switch go; Organize Menu sets order and hiding, the default page is the section open at the start. Sections use the full width of the 7-day rows, and an opened one scrolls to the top.
- 10:35: warnings of the U.S. National Weather Service: the place's coordinates are sent, as their service finds the zones; notifications for warnings and watches, advisories only in the app; English text also in French. The privacy policy and the Data safety form change with it.
- 10:35: all of this ships together as 0.11.0.

## 2b. Coder Profile  *(edit as evidence accumulates)*
**Claude subagents (Opus 5.5 for all of R1).** Strong: they wrote correct code and thorough tests from contracts; every red run failed for the stated reason; they found defects the prompt had missed (two ways for the alert sync to hang, WebView data in backups, a false sentence in the privacy policy) and reported their own slips. Watch: their shell's default folder changes between commands, so every command needs an explicit `cd` (two read-only commands ran in the wrong copy); "Prompt doubts" are worth reading in full but are not always right (one claimed that a partial sync wipes cached alerts; `reconcile` keeps them). Read the diff and the tests, not only the report.
**Workspace facts.** Full suite about 20 s after the first build; first build about 3 minutes plus downloads. Maven Central answers 429 at times: wait a minute, retry. Robolectric's own download of `android-all-instrumented` failed with 429 every time on 2026-12-15; the jar (SHA-1 checked) came from Google's mirror `maven-central.storage-download.googleapis.com/maven2` into `~/.m2/repository`. The SDK platform zip has no `package.xml`; one is written from Google's repository entry, or Gradle asks for the licence again. Builds go through a `flock` wrapper, one at a time (2 CPU cores). On 2026-12-15 the second readers again found what the Coder and the Orchestrator missed: R3.2 two untested paths and a timeout that the next sync did not move; R3.14 an alert id built from coordinates and a test that failed without an API key. Coders that keep their context make the fix continuations cheap. Gemini's profile: archive, `HANDOFF_2026-12-14.md` §2b.

## 3. Backlog & Known Debt
All findings and backlog items are in **ACTION_PLAN.md**, ordered by priority, each with an ID. There is no separate list here. Parked, not scheduled: docs/extensions.md (theme and forecast-provider manifests, schema v1); F-Droid eligibility vs play-app-update-ktx.

## 4. Session Log  *(newest first, keep 3)*
### 2026-12-21 to 23 — R3, R2, R4 and the final audit
- 21st evening to 23rd: about forty gates, several at a time. Usage limits stopped nobody; the server process restarted a few times and every agent went on by itself.
- European alerts (R3.16) took eight fixes and six readings; a random simulation found what readers did not, and it is a permanent test. Lesson: for code with many states, write the simulation first.
- The final audit by a fresh reader (R4.13) found 2 serious and 12 medium faults, most of them older than the programme: the hourly forecast was read as UTC, a tab could show another place's warning. Lesson: test data for an outside service comes from a recorded answer, never from what the author believes; and before a release a fresh reader follows the main paths from start to end.
- Coders that keep their context made fix rounds cheap; second readers with their own simulation found the most.
### 2026-12-15 evening — R1 closed; R3 started
- Adam's phone check of 0.9.0 passed; R1 review agreed. Committed R3.8, R3.9, R3.2, R3.14. Live checks of Open-Meteo and the R2 reference data saved in `docs/sources/`.
### 2026-12-14/15 — Milestone R1 with Claude subagents
- Adam dropped Gemini; new setup, twelve questions answered (decisions above). Built the app in the cloud for the first time.
- Looking at the live Environment Canada server showed defects that the November audit had missed: tornado and thunderstorm warnings never read, no alerts for Alberta, alerts lost over midnight UTC, ended alerts shown as active (R1.6, R1.7).
- The second readers earned their place: one measured a backup leftover with Android's own backup code; the other failed R1.6, because the Orchestrator's office table was wrong for Gatineau and Îles-de-la-Madeleine (its survey had read only 7-digit location codes). Lesson: state how a survey counts, and let the second reader repeat it with his own parser.
- Statcounter is off the live website since 2026-12-15 00:03.
