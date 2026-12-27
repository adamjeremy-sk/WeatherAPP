# R6 review: version 0.11.0 (2026-12-24 to 26)
Decided by the Orchestrator (Adam, 2026-12-22: milestone reviews are left to him). What Adam has to choose or check stands in `for-adam.md`.

## Done, against the plan
All nine gates and one more: six fixes (R6.1 to R6.5), warnings for the United States (R6.6), the new main page (R6.7), every time by the phone's 12/24-hour setting (R6.8), the final read (R6.9) and what it found (R6.9a). Tests: 1,553 when R6.6 began, 1,866 at the end. Protected code was changed once, in R6.5, with Adam's word.

## What the readers found that tests had not
- R6.6: a tornado warning that becomes an emergency made no sound, because it is red from the start; and a rise could sound twice after a cleared cache, for Canada and Europe too, in 0.10.1 already.
- R6.7: a screen reader could no longer sort the sections.
- R6.9: with a section open a new warning was off the screen, even after a tap on its own notification. No gate owned it: R6.7 moved the page, the banner belonged to nobody's test.

## Learned: process
- The final read before a release pays every time. It follows the user from the first tap to the end, across the gates.
- An old test can hold a fault in place (the double sound). When a rule changes, ask of each failing test what the user hears or sees.
- Pictures: 88 % and 89 % of the same Moon under each other; a header with one letter per line.
- Coders that keep their context made ten rounds of fixes cheap. Second readers with their own random runs found the most.
- The server restarted about eight times on the 26th. What saved the work: foreground commands, notes and evidence in files, and a `wip/` branch after every step. A mutation was left in the source once by a restart; the checksum of the sources, taken before the mutations, showed it.
- Never shift the clock of Gradle: it deleted its cache. `gwtime` shifts the tests alone.

## Learned: technical
- A test that opens the screen at the real hour is a test of the hour. Six more failed on CI alone, whose zone data knows that Alberta stays at UTC-6: no fixed winter time with America/Edmonton.
- What decides whether an alert sounds is one class now (`ToldAlerts`), for all three services.
- One place writes a time of day (`TimeOfDay.kt`), held by a test.

## Open, not for 0.11.0
N-65 and N-66 (purple switches; texts cut at 200 % on the tabs, tiles and widgets), N-68 (the widget's line for Night Visibility), N-69 (the widget and a changed clock setting), N-70 (a sun at night). Open-Meteo's terms, F-Droid, the Data safety form: Adam.

## Next
No milestone is planned. Proposal: first the five findings above as a small 0.11.1, then the roadmap's meteor showers.
