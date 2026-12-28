# R7 review: the rest of version 0.11.0 (2026-12-27 and 28)
Decided by the Orchestrator, as for R6. What Adam checks on his phone stands in `for-adam.md`.

## Done, against the plan
R7.1 to R7.12: the globe as the front page with "Play the day", the charts with four views, five more languages, the new icon, MeteoAlarm's terms, UV index and visibility for every model, night icons, colours and large letters, new store listing in nine versions, pictures, video and website. Moved by Adam: tablets and foldables (R7.13) to 0.11.1. Tests: 1,866 at the end of R6, 2,403 now.

## What Adam's phone found that tests had not
- The globe stuttered: every picture was drawn on the main thread. Our pictures and tests ran on a computer, where it was fast enough. Now a thread of its own draws, and a test measures the main thread's part.
- After the charts the page was built anew: black for 750 ms, the globe gone. No test went to another screen and back.
- Colours and fine print of the charts: right by the numbers, too much for the eye. "Less is more" is rule 25 now.

## What the readers found
- One failing service made all measured values disappear, also those of the others. An old test had demanded exactly that.
- Texts that were true for most places only ("since 1996", the month's colours). A sentence about data is checked for Canada, the United States and the rest, each for itself.
- A day's high above the mark of its record, which read as if it had been broken.

## Learned: process
- Send the owner a build as soon as something moves on the screen. Two phone tests of minutes were worth more than another reader.
- A sketch he chooses from comes before code: globe, icon, charts and store texts each went right the first time after one.
- The whole test suite no longer fits into 8 GB at once; it runs in two parts (`docs/tools/cloud-workspace/`).
- A push that is not watched on CI to its end is not done: the last run of the 28th was red for one test, which put a fresh forecast three hours into the past just after midnight. A test that shifts time shifts all that belongs to it.
- Recordings for pictures stay in one named folder outside `/tmp`, which a restart empties.

## Open, not for 0.11.0
N-84 to N-87 in the plan; R7.13; Open-Meteo's terms and R8.

## Next
0.11.1 with the layout for tablets and foldables and their pictures, then R8 (0.12.0).
