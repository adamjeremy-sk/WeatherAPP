# R2 milestone review — astronomy (written for Adam to read; decided by the Orchestrator, 2026-12-22)
Adam left the review and its choices to the Orchestrator on 2026-12-22 (HANDOFF §2). The choices are in the first table of `for-adam.md`.

## What was promised and what was done
The promise was "Meeus-grade" astronomy that is measured, not claimed. Each number below is asserted by a golden test against a published source.

| What the app shows | Before (0.9.0) | Now | Measured against |
|---|---|---|---|
| Moon phase times | up to 47 minutes off | within 1 minute | U.S. Naval Observatory, all 100 phases of 2024 and 2026 |
| Sunrise, sunset | up to 9 minutes off (Calgary) | within 31 s | USNO, 56 events |
| Moonrise, moonset | up to 77 s off | within 29 s | USNO, 53 events |
| Moon position | up to several arc minutes off | within 6″ | NASA/JPL Horizons, 15 dates |
| Lunar eclipse contacts | up to 3.7 minutes off | within 72 s, minute rounding included | NASA |
| Solar noon | highest point of the Sun, up to 116 s from the transit in the far north | the transit, within 29 s | USNO |
| Evenings that end after midnight | sunset before sunrise, daylight "0h 00m", "no true darkness" | right | an independent model, 315,000 times over 2026 |
| Shown minute | cut (18:20:48 was 18:20) | rounded like an almanac (18:21) | |

Also: the Blue Moon badge works, the widget and the lunar calendar use the date and the zone of the place, a sun alarm for a place in another zone rings at the right moment, search results without coordinates are refused.

Gates: R2.1 to R2.7 and R2.9 to R2.13. R2.10 to R2.13 were not in the plan of November; second readers and Coders found them.

## What was learned
- Every second reader found something that the author, the tests and the Orchestrator had missed. The most useful ones built a model of their own instead of reading the code.
- An audit that reads code finds wrong tables; only a comparison with an almanac finds wrong definitions (the horizon, the shadow, the refraction of the Moon).
- A test that uses the real date hides a race until midnight or another day. Widget tests take a clock now.

## What is left, on purpose
- Under the polar night the app shows only "Polar Night", although there is twilight around noon (N-29, an idea).
- With a forecast that names no time zone, the phone's zone is used, and polar rows can overlap.
- A lunar eclipse is shown with times but without "visible here or not".
