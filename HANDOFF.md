# HANDOFF.md — Orchestrator Continuity Log
Maintained by the Orchestrator per AI_ONBOARDING.md §6. A new instance reads this third, after AI_ONBOARDING.md and ARCHITECTURE.md, then ACTION_PLAN.md. **Capped at 15 KB.** Earlier logs, in full: `docs/archive/HANDOFF_2026-11-04.md`, `HANDOFF_2026-11-12_log.md` and `HANDOFF_2026-12-14.md` (this file as it stood before the change to Claude subagents).

## 1. Current State  *(overwrite every update)*
| Field | Value |
|---|---|
| Updated | 2026-12-22 23:55. **Running** (Adam, 20:20: this project has his whole usage window; reminders at 23:00 and 04:00 check for stopped agents). |
| App version | **0.9.0 (VC31)**, Beta on Google Play since 2026-12-15. Nothing of R3 or R2 is released yet. |
| Repo | `main` on GitHub is the truth; every finished gate is pushed at once, and CI builds and tests each push. The branches `wip/r2.12`, `wip/r4.1`, `wip/r4.2` are merged as gates and `wip/r3.16` is outdated: all four can be deleted. `wip/r3.16-fix4` is older than the work in progress. ACTION_PLAN, ARCHITECTURE and AI_ONBOARDING are not yet copied to the claude.ai Project (HANDOFF is). |
| Tests | 936 on `main`, 0 failures (718 at the start of this session). |
| Done this session | 2026-12-22: R4.2, R2.12, R4.14, R4.1, R2.11, R2.13, R4.4a, R4.4b, R2.6 (with R2.9). Before: R3.1, R3.3, R3.6a, R3.6c, R3.7, R3.10, R3.12, R3.13, R3.15, R3.18; R2.1 to R2.5; R4.6, R4.9. |
| In work | **R3.16** (European alerts, HIGH): live check passed on 2026-12-22 (92 places in ten countries, second sync 74 of 74; `docs/tools/meteogate-live-check/`). Second reader rounds 3, 4 and 5 found ways to hide a warning, fixed in fixes 5 and 6; fix 7 (one more in `GlobalAlertCache`, and a random simulation as a permanent test) is being written; then a last reading. **R4.4c** (last part of the settings split): coder at work. |
| Awaiting Adam | Nothing blocking. Decisions taken for him: `docs/milestones/for-adam.md` (first table). Phone checks: same file. Website wording: `website-pending.md`. |
| Next action | Finish these, and R2.7 (HIGH), started 00:12; then R3.4, R3.6b, the review texts of R3 and R2; note the commit where R3 and R2 are complete as the release proposal. **No stop there** (Adam, 2026-12-22): go on with R4.5, R4.3, R4.15, R4.8, R4.10, R4.12, R4.11, R4.13. Gates that share files run one after another. HIGH gates get a second reader. |
| Workspace setup (cloud) | As on 2026-12-15 (clone; SDK platform 37.0 r02 and build-tools 36.0.0 from dl.google.com, SHA-1 checked, each with a `package.xml` written from Google's repository entry; `METEOGATE_API_KEY=placeholder`; Robolectric jar from `maven-central.storage-download.googleapis.com` into `~/.m2`; `/home/claude/gw` = `flock` + `./gradlew`; gate copies by `git clone`; changes back by a patch and `git apply --3way`). |
| Live checks | ECCC: as R1.6 (survey CAP files with independent code). MeteoGate: `docs/sources/meteogate-2026-12-21/` (answers without a key). Astronomy: `docs/sources/r2-reference/oracle/` against USNO, NASA and JPL. |

**Open decisions**: none needed before R2. Older: F-Droid eligibility vs play-app-update-ktx.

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

## 2b. Coder Profile  *(edit as evidence accumulates)*
**Claude subagents (Opus 5.5 for all of R1).** Strong: they wrote correct code and thorough tests from contracts; every red run failed for the stated reason; they found defects the prompt had missed (two ways for the alert sync to hang, WebView data in backups, a false sentence in the privacy policy) and reported their own slips. Watch: their shell's default folder changes between commands, so every command needs an explicit `cd` (two read-only commands ran in the wrong copy); "Prompt doubts" are worth reading in full but are not always right (one claimed that a partial sync wipes cached alerts; `reconcile` keeps them). Read the diff and the tests, not only the report.
**Workspace facts.** Full suite about 20 s after the first build; first build about 3 minutes plus downloads. Maven Central answers 429 at times: wait a minute, retry. Robolectric's own download of `android-all-instrumented` failed with 429 every time on 2026-12-15; the jar (SHA-1 checked) came from Google's mirror `maven-central.storage-download.googleapis.com/maven2` into `~/.m2/repository`. The SDK platform zip has no `package.xml`; one is written from Google's repository entry, or Gradle asks for the licence again. Builds go through a `flock` wrapper, one at a time (2 CPU cores). On 2026-12-15 the second readers again found what the Coder and the Orchestrator missed: R3.2 two untested paths and a timeout that the next sync did not move; R3.14 an alert id built from coordinates and a test that failed without an API key. Coders that keep their context make the fix continuations cheap. Gemini's profile: archive, `HANDOFF_2026-12-14.md` §2b.

## 3. Backlog & Known Debt
All findings and backlog items are in **ACTION_PLAN.md**, ordered by priority, each with an ID. There is no separate list here. Parked, not scheduled: docs/extensions.md (theme and forecast-provider manifests, schema v1); F-Droid eligibility vs play-app-update-ktx.

## 4. Session Log  *(newest first, keep 3)*
### 2026-12-15 evening — R1 closed; R3 started
- Adam's phone check of 0.9.0 passed; R1 review agreed; optional privacy wording declined. Adam away; decisions for unattended work recorded in `R1-review.md`.
- Committed R3.8, R3.9, R3.2, R3.14 (416 tests). R3.7 done but unreviewed (WIP branch). Prompts saved for every remaining R3 gate.
- Live checks: Open-Meteo (GEM and ECMWF give no UV or visibility; CMA-GFS stops after 5 days; GEFS works but has no precipitation probability) saved in `docs/sources/open-meteo-2026-12-16/`; R2 reference data (USNO phases, IERS Bulletin A, astronomia's Meeus examples, MIT) in `docs/sources/r2-reference/`. Ch. 49 now has an openly licensed source.
### 2026-12-14/15 — Milestone R1 with Claude subagents
- Adam dropped Gemini; new setup, twelve questions answered (decisions above). Built the app in the cloud for the first time.
- Looking at the live Environment Canada server showed defects that the November audit had missed: tornado and thunderstorm warnings never read, no alerts for Alberta, alerts lost over midnight UTC, ended alerts shown as active (R1.6, R1.7).
- The second readers earned their place: one measured a backup leftover with Android's own backup code; the other failed R1.6, because the Orchestrator's office table was wrong for Gatineau and Îles-de-la-Madeleine (its survey had read only 7-digit location codes). Lesson: state how a survey counts, and let the second reader repeat it with his own parser.
- Statcounter is off the live website since 2026-12-15 00:03.
### 2026-11-12 — R1.1 prompt and Steps 0-2; R0 closed
- R0.1 to R0.3 done (secrets guard, protected-path hashes, size ratchet, review). R1.1 written and taken to Step 2 with Gemini. Full entries: `docs/archive/HANDOFF_2026-12-14.md`.
