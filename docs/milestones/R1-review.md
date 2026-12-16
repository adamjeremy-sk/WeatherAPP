# R1 milestone review (AGREED with Adam, 2026-12-15)
Written by the Orchestrator after the last R1 gate and the 0.9.0 release (AI_ONBOARDING §2.7). Adam agreed to close R1 on 2026-12-15 and asked for R3 and R2 next.

## What was promised and what was done
- R1.1 ECCC memo per location (C-H1): done, dd0b0f8. Second reader PASS.
- R1.2 backup rules (C-H2, C-M2): done. The whole preferences folder and the WebView storage are now left out of Android backups, with a guard test. Second reader PASS WITH NOTES, notes fixed in 7c80a0d.
- R1.3 Statcounter (C-H3, D1): removed from all ten website pages, with a guard test. The privacy policy was corrected and dated 2026-12-15. Second reader PASS WITH NOTES, notes fixed in 7c80a0d.
- R1.4 blank MeteoGate key and the bundle gate (C-M1, C-M8): done.
- R1.6 and R1.7 were not in the November plan. They came from looking at the live Environment Canada server: tornado, thunderstorm and tsunami messages filed under `LAND`, Alberta under `CWWG`, the territories, the day change at midnight UTC, unparsed files remembered as "no match", downloads that could hang the sync, and messages that are in effect for some areas and ended for others. Both done. Second readers FAIL and PASS WITH NOTES, then PASS after the fix in 6ee8ba6.
- Tests: 243 before R1, 365 after, 0 failures.
- Released: 0.9.0 (VC31), Beta on Google Play, 2026-12-15. Adam's phone check passed (alerts for a place that has one, Clear All Cache, the info pages, the widgets). Adam reviewed the Play Data Safety answers.

## What was learned
Process
- Looking at the live server found more serious defects than reading the code did. The November audit missed the `LAND` folder and Alberta because nobody had looked at what ECCC actually files. A gate that depends on an outside service now starts with a read-only look at it (AI_ONBOARDING §2.8, "Check the live source").
- The second readers earned their place. One measured a backup leftover with Android's own backup code. Another failed R1.6 because the Orchestrator's office table was wrong for Gatineau and Îles-de-la-Madeleine: its survey had counted only 7-digit location codes. A survey prompt says how it counts, and the second reader repeats it with its own parser.
- Claude subagents wrote correct code from contracts, red runs failed for the stated reason, and they reported their own slips. Their shell's starting folder changes between commands, so every command needs an explicit `cd`.
- "Prompt doubts" are worth reading in full but are not always right: one claimed that a partial sync wipes cached alerts, which `reconcile` prevents.

Technical
- The typed `AlertFetchResult.Failure` held: no gate needed to weaken it, and R1.6 relied on it for partial failures.
- `reconcile` (chains by references, latest wins, Cancel drops the chain) absorbed the "ended" messages of R1.7 without a change of its own.
- Guards as unit tests (backup rules, website privacy) caught real mistakes during the gates that wrote them.

## Decisions taken in this review (Adam, 2026-12-15)
1. R1 is closed. Next: all of R3, then all of R2, with no review stop between them. The R3 and R2 review files are written at the end for Adam to read.
2. Order inside R3: the alert and privacy gates R3.2, R3.13 and R3.14 first, then the rest by user impact.
3. The optional privacy policy additions listed in the handoff are declined.
4. While Adam is away, website pages (root `*.html`) are not changed. The wording each gate would need goes to `docs/milestones/website-pending.md` for Adam to approve at the next release.
5. The Orchestrator may approve the saved-data plans of R3.7 and R3.12 (AGENTS.md rule 10), on the condition that old values stay stored as a fallback and a second reader checks the migration.
6. The Orchestrator decides the small design choices inside gates (which hourly widget trigger to keep, French wording, the look of the dialogs that replace bottom sheets) and lists every choice for Adam to check.
7. R3.3 starts with a look at the live Open-Meteo responses for CMA-GFS, ECMWF and GEFS in place of a phone check; Adam's device check follows the release.

## Next milestones: R3, then R2
- R3 gates, in this order: R3.2, R3.13, R3.14 (HIGH), R3.1, R3.4, R3.8, R3.10, R3.3, R3.6, R3.9, R3.7 (HIGH, saved data), R3.12 (HIGH, saved data and privacy statements).
- R2 gates R2.1 to R2.7, all HIGH and UNLOCK (D11). R2.3 waits for an openly licensed source of Meeus Ch. 49; without one it stays open, never filled from memory.
- Risks: R3.12 changes what the privacy policy says about the info pages, so that wording waits for Adam (decision 4). R2 changes numbers users see (sunrise, moon phases), so cached almanac events must be rebuilt.
- AGENTS.md: no change needed after R1.
