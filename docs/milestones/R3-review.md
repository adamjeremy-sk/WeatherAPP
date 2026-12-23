# R3 milestone review — correctness and robustness (written for Adam to read; decided by the Orchestrator, 2026-12-22)
Adam left the review and its choices to the Orchestrator on 2026-12-22 (HANDOFF §2). The choices are in the first table of `for-adam.md`.

## What was promised and what was done
- **European warnings work.** In 0.9.0 they never arrived: the question to MeteoGate was wrong, most warnings carry no shape that the app could match, and the release build would have failed every request (N-21, N-22, N-24; R3.16, R3.17). On 2026-12-22 the app and an independent calculation agreed at 92 of 92 places in ten countries; with the final code on 2026-12-23 at 61 of 62 in six (the other one was right in the app and missing in the calculation).
- **Warnings end when they should and stay when they should**: offline, after a restart of the phone, after clearing the cache, when a tab goes and comes back (R3.2, R3.13, R3.15, R3.18).
- **Missing values are "——", never 0** (R3.3).
- **Privacy**: no place, coordinate, link or key in the device log; the key goes to one host only (R3.14); the information screens need no network and no WebView (R3.12).
- **Saved places keep full precision** (R3.7). **Widgets** update once an hour instead of twice, and one that fails no longer stops the others (R3.1).
- **French**: day labels, sun phases (R3.6a, R3.6c), notifications, their channels in Android's settings, banner, lists, widgets and the alert log (R3.6b). The banner now also says when a warning was issued and when it ends.
- One reader for all timestamps of warnings, and the expiry names its time zone (R3.4).

## What was learned
- Looking at the live service first (R3.3, R3.16) found more than the audit of the code.
- R3.16 needed six readings. The defects that remained after the first were rare combinations (a failed page, a cancelled neighbour, a lost file). A random simulation found the last ones, and it is a test now. For code with many states, write the simulation first.
- Unattended work needs small gates: a gate of 5,000 lines took two evenings, the small ones one hour each.

## What is left, on purpose
- Limits that are accepted in R3.16, each named in `MeteoGateSimulationTest`.
- The mobile data that a full list of Germany costs (decision 2 in `for-adam.md`).
