# R4 milestone review — hygiene and structure (written for Adam to read; decided by the Orchestrator, 2026-12-23)
Adam left the milestone reviews to the Orchestrator on 2026-12-22 (HANDOFF §2). The choices are in the first table of `for-adam.md`.

## What was promised and what was done
| Promise | Result |
|---|---|
| Forecasts out of the settings file | one file per forecast, at most 50 (R4.1) |
| Big files split | the settings file of 2,300 lines is 14 screens (R4.4); four main files are still over 500 lines and may only shrink |
| First tests for the screens | R4.2; 1,485 tests in all after R5, 243 at the start of the programme |
| No made-up alert in a release | the code and the examples are only in the debug build (R4.5) |
| Every push is built and tested | GitHub Actions, with the release build and the formatter check (R4.6, R4.11) |
| Libraries up to date | R4.8; Material and OkHttp held back on purpose |
| Swallowed errors | no empty catch is left, and a test keeps it so (R4.10) |
| One way to do a thing | one request wrapper, one alert time parser, one colour source (R4.3, R4.12, R3.4) |
| Widgets follow the phone's light and dark | R4.3 |
| A formatter | Spotless with rules that leave alone what would only churn (R4.11) |

## What was learned
- The final audit by a fresh reader found 2 serious and 12 medium faults that three audits, 1,266 tests and about forty gates had not. All but a few are older than the programme. Reasons: the tests fed the code what its author believed the service sends (the hourly times), and nobody had followed a user's day from screen to screen.
- So: a test for an outside service starts from a recorded answer; and before each release a fresh reader follows the main paths from start to end.
- A coder's side finding is worth reading: the search that could wait for ever (N-55) was found that way.

## What is left, on purpose
- R5, what the audit found, is done too (2026-12-23): all findings but one that is no concern (an old copy of a free key in the git history, Adam). Each of its serious gates had a second reader with his own model.
- `AstronomyDisplayManager`, `LocationPreferences`, `WeatherDisplayManager` and `MainActivity` are still long.
