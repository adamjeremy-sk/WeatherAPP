# ACTION_PLAN — WeatherAPP Libre
Maintained by the Orchestrator. What is open, in order of priority; an item is skipped only by Adam's decision, written in HANDOFF.md §2. **R0 to R7 are closed**, 0.11.0 (VC34) came out on 2026-12-28. Their items, findings and decisions D1 to D11, in full: `docs/archive/ACTION_PLAN_R0-R7.md`; what was learned: `docs/milestones/R<n>-review.md`. A gate or finding id (R3.7, N-60, C-H1, A-L5) that is not here is there.

## How to read this
- **Milestones** (`R8`) hold gates (`R8.1`). Each gate follows AI_ONBOARDING §2: Step 0 audit, steps, evidence files, "Prompt doubts", fix loops inside the gate, then one commit and push. Each milestone ends with a review before the next starts.
- **Kind**: `CODE` (a Coder subagent edits code), `DOCS` (the Orchestrator edits documents), `DECISION` (Adam decides first), `CHECK` (Adam checks on a device), `TEST`, `IDEA`.
- **Risk**: `LOW`; `ORD` ordinary; `HIGH` = HIGH-STAKES (adds a cold second review, AI_ONBOARDING §1); `UNLOCK` = edits a PROTECTED path, so the prompt carries an UNLOCK line.
- **Finding ids** `N-…` are numbered on; the next free one is **N-88**.
- **Done when** = the evidence that closes the gate. A defect gate shows a red run first, then the fix, then a green run. The test count never falls.
- Status: ☐ open · ▶ in progress · ☑ done.

## Version 0.11.1, and small leftovers
| ID | Task | Kind / Risk | Done when | Status |
|---|---|---|---|---|
| R7.13 | **N-83** (Adam, 2026-12-27 17:12) A layout for tablets and unfolded phones, from 600 dp of width: the globe on the left, the sections on the right. Folding and unfolding keeps the place, the open section and the scroll; nothing important lies on the hinge | CODE / ORD | Pictures at 600, 840 and 1280 dp, square and 4:3, in both directions; folded to unfolded and back in a test | ☐ **0.11.1** (Adam, 2026-12-27 21:54), not 0.11.0; its rules stand in `docs/milestones/R7.8-prompt.md` |
| later | **N-84** Unused files of the old main page (`MetricGridAdapter.kt` and its layouts, `day_cell_height_placeholder`) | CODE / LOW | A build without them | ☐ |
| later | **N-85** The lunar calendar's week begins on Sunday for everybody (`AstronomyDisplayManager`); the charts follow the phone's region | CODE / LOW | Test in two regions | ☐ |
| later | **N-86** The name of CMA-GFS takes two lines in the list of models | IDEA | | ☐ |
| later | **N-87** With large letters a day's record mark is left out where its number needs the place; the day's words still have it | IDEA | | ☐ |

## R8 — Version 0.12.0: directly from the sources (Adam, 2026-12-27 16:47)
"0.11.0 will build around open-meteo, and 0.12.0 will build around dropping open-meteo and going directly to the sources." No server of our own. 0.11.0 is out since 2026-12-28; nothing is built before R8.3 has his yes.

| ID | Task | Kind / Risk | Done when | Status |
|---|---|---|---|---|
| R8.1 | **N-80** Research: which service gives what, for where, under which terms; tried live | DOCS | Every piece of the app has a source or a decision | ▶ three rounds: `docs/sources/national-services-2026-12-27/README.md`, with the open questions |
| R8.3 | Plan of 0.12.0 with its gates | DOCS | Adam's yes | ☐ after R8.1 |

## Open with Adam (none blocks)
- Open-Meteo's terms for an app that is sold: its free service is for non-commercial use. R8 would end the question.
- F-Droid: `play-app-update-ktx` stands in the way.
- Ideas without a gate: twilight around noon in the polar night (N-29), extensions (`docs/extensions.md`), and what the public roadmap names: meteor showers, aurora, warnings for Australia.

## Standing rules while this plan runs
- One milestone at a time; a review before the next (AI_ONBOARDING §2.7).
- New findings go into this file with an id and a priority; they are never carried as loose notes (AGENTS.md rule 17).
- The test count never falls. A golden tolerance is never loosened to pass (AGENTS.md rule 24).
- The Coder never touches PROTECTED paths without an UNLOCK line (AGENTS.md rule 23). A UI problem never changes a formula.
- Every ARCHITECTURE.md claim carries [V], [U] or [F]; an [F] has a gate here.
