# HANDOFF.md — Orchestrator Continuity Log
Maintained by the Orchestrator per AI_ONBOARDING.md §6. A new instance reads this third, after AI_ONBOARDING.md and ARCHITECTURE.md, then ACTION_PLAN.md. **Capped at 15 KB.** Earlier logs, in full: `docs/archive/HANDOFF_2026-11-04.md`, `HANDOFF_2026-11-12_log.md` and `HANDOFF_2026-12-14.md` (this file as it stood before the change to Claude subagents).

## 1. Current State  *(overwrite every update)*
| Field | Value |
|---|---|
| Updated | 2026-12-15 21:05. Adam stopped the session; resume next Thursday. |
| App version | **0.9.0 (VC31)**, Beta on Google Play since 2026-12-15. Nothing of R3 is released yet. |
| Repo | `main` at 4accdc4 on GitHub (last code gate R3.14, 2785bca; then docs). Branch `wip/r3.7-saved-places` (439d25c) holds R3.7, reviewed by nobody yet: never merge it before its second reader passes. **Adam's folder is still at f989982**: bring it up to date (fast-forward) at the start of the next session. |
| Tests | 416, 0 failures (365 at the start of R3). |
| Done | R1 closed (`docs/milestones/R1-review.md`). R3 gates committed: R3.8 (7298a07), R3.9 (0bbb970), R3.2 (0b3361c), R3.14 (2785bca); R3.2 and R3.14 passed second readers with notes, all fixed. |
| Awaiting Adam | Nothing blocking. After the next release: phone checks and the choices made for him in `docs/milestones/for-adam.md`; website wording in `docs/milestones/website-pending.md` (empty so far). |
| Next action | (1) Session start as in AI_ONBOARDING §6.1, plus the workspace setup below. (2) Second reader for R3.7 on the WIP branch (cold copy; check every migration path, the downgrade guard, wrong types, `LOCATION_LOCK`), then commit to `main`. (3) Gates with saved prompts in `docs/milestones/`, in this order: R3.10, R3.13a, R3.15, R3.4, R3.1, R3.3, R3.6a, R3.6b, R3.6c, R3.12; then R3.11 (review). **Stop before R2** (Adam). Gates that share files run one after another: alerts R3.13a → R3.15 → R3.4 → R3.6b; widgets and forecast R3.1 → R3.3 → R3.6a; R3.12 after R3.7 and R3.13a; only one gate at a time edits `strings.xml`. HIGH gates get a second reader: R3.7, R3.13a, R3.15, R3.6c, R3.12. |
| Workspace setup (cloud) | Clone; SDK platform 37.0 r02, build-tools 36.0.0, platform-tools from dl.google.com (SHA-1 checked), plus a `package.xml` for the platform written from Google's repository entry; `METEOGATE_API_KEY=placeholder` in `~/.gradle/gradle.properties`; Robolectric's `android-all-instrumented-14-robolectric-10818077-i7` jar from `maven-central.storage-download.googleapis.com` into `~/.m2`; wrapper `/home/claude/gw` (flock). Gate copies by `git clone` of the main clone; changes move back with a patch of the copy (`git diff --binary` over a temporary index) and `git apply --3way`. |
| How to check alerts against the real server | As on 2026-12-15 (R1.6): survey 30 days of CAP files, compute with independent code, compare with `EcccProvider` + `GlobalAlertCache` at a fixed clock. Repeat in summer, when `LAND` files exist. Note: from the cloud workspace, dd.weather.gc.ca and its mirror hpfx.collab.science.gc.ca answered only about half the requests on 2026-12-15 (the proxy's tunnel closed); retry, and keep parallel requests to four. |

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
