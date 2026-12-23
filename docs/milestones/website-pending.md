# Website changes waiting for Adam
Adam decided on 2026-12-15 that the root `*.html` pages (the live website) are not changed while he is away. Each gate that would change what a page says adds its wording here. At the next release Adam approves or edits it; then the Orchestrator applies it to the pages, together with the changelog for the new version.

Format: gate, page, then the proposed text (or the change in one line).

## Pending
- **R2.2 and R3.12, licenses.html**: the entry "Moon position tables" with the MIT text, exactly as in `app/src/main/assets/pages/licenses.md`; and "(ΔT)" instead of the raw "($\Delta$T)" in two places.
- **R3.12 and R3.16, privacypolicy.html**: take over the four changed passages of `app/src/main/assets/pages/privacypolicy.md` (compare with `docs/sources/info-pages-md/privacypolicy.md`): the date, "at a glance" (MeteoGate and MeteoAlarm), section 6.1 (the storage host of the warnings), and the passage that the info screens are bundled with the app and make no network request. The website must keep a sentence for people who still run 0.9.0 or older ("Up to version 0.9.0 these screens load from weatherapplibre.ca").
- **Rule from now on (D9)**: when a root page changes, its page in `app/src/main/assets/pages/` changes in the same commit; `InfoPageSyncTest` checks headings and links only, not the body text.
- **R2 and R3.6, roadmap.html**: the lines "Astronomical Accuracy 10/10" and "all strings externalized" are true only once these gates are done. Leave them until the next release, then reword them to what the tests show (wording follows with R2.8).
- **R2.6, licenses.html** (~line 405): add the IERS leap-second list beside the ΔT polynomials, with the text of `app/src/main/assets/pages/licenses.md`.
- **R5.5, usermanual.html** ("Interacting with Forecasts"): the 7-day list has no hourly values. Take over the sentence of `app/src/main/assets/pages/usermanual.md`: "Tap any day in the 7-Day Forecast list to expand it and view detailed daily metrics for that date. The Hourly page shows the next 36 hours."

## Proposed, not yet approved: roadmap.html and roadmap.md (Orchestrator, 2026-12-23)
1. **The eight score tiles** (9.0/10 to 10/10) are our own marks, and nothing measures them. Before this month's fixes the page already gave 10/10 for alerts and astronomy. Proposal: remove the tiles and put this in their place:
   > **What the tests check**
   > - Sunrise, sunset, moonrise and moonset agree with the U.S. Naval Observatory to within a minute at the places and dates we test.
   > - Moon phases agree with the U.S. Naval Observatory, and eclipse times with NASA, to within about a minute.
   > - Weather alerts are read from recorded messages of Environment Canada and MeteoAlarm, and checked against the live services before a release.
   > - Every change is built and tested automatically before it is released.
2. **Introduction**: "is fully deployed and verified" becomes "is in place, with automated tests".
3. **3.2, "horizon dip"**: remove these two words; since R2.5 elevation no longer moves sunrise or sunset, as in an almanac.
4. **"All hardcoded UI strings are externalized to strings.xml"** (twice) becomes "The app's screens, widgets and notifications are available in English and French". The information pages stay in English.
Unchanged: everything else, the plans in section 5 included.
